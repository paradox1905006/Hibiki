package com.dparadox.hibiki.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * JioSaavn last-resort fallback (0.5.74).
 *
 * Used ONLY after every YouTube Music client has failed to
 * resolve/fetch a song. Searches JioSaavn's own web-player
 * endpoint (no account, no API key — the same unofficial
 * endpoint its website calls) for the same song and returns
 * a direct CDN stream URL. Matching is deliberately strict:
 * a weak match is rejected rather than playing the wrong
 * song. Any failure here returns null and the caller keeps
 * its existing error/skip flow untouched.
 *
 * The stream URL in each result is DES-ECB encrypted
 * (`more_info.encrypted_media_url`); the key is the constant
 * embedded in JioSaavn's web bundle, long documented by the
 * open-source community. Decrypted URLs point at the 96 kbps
 * file; the bitrate suffix is upgraded to the best quality
 * the song actually has (320 when flagged, else verified by
 * a HEAD request, else the original file).
 */
object JioSaavnFallback {

    data class Match(
        val url: String,
        val title: String,
        val artist: String,
        val durationMs: Long,
        /** 0..100, for the log; only strong matches return. */
        val score: Int,
        /** JioSaavn flags a 320 kbps file for this song. */
        val has320: Boolean = false
    )

    private const val API = "https://www.jiosaavn.com/api.php"
    // api.php serves a trimmed web-player response to browser
    // user agents; an app-like UA gets the full song rows.
    private const val USER_AGENT = "okhttp/4.9.0"
    private const val DES_KEY = "38346591"

    /**
     * Find the same song on JioSaavn, or null when there is no
     * confident match / the service is unreachable. Never
     * throws (cancellation still propagates).
     */
    suspend fun find(
        title: String,
        artist: String,
        durationMs: Long
    ): Match? = withContext(Dispatchers.IO) {
        try {
            val cleanTitle = cleanForSearch(title)
            if (cleanTitle.isBlank()) return@withContext null
            val cleanArtist = cleanForSearch(artist)
            // Title + artist first (most precise); title alone
            // second, because YouTube artist names are often
            // channel names JioSaavn does not carry.
            // 0.5.75 romaji/English variants: Japanese titles
            // often arrive as "kanji - Romaji" or with the
            // English name after a dash; JioSaavn indexes the
            // romaji/English form, not the kanji.
            val titleVariants = buildList {
                add(cleanTitle)
                cleanTitle.split(" - ", " – ", " | ")
                    .map { it.trim() }
                    .filter { it.length >= 3 }
                    .forEach { add(it) }
                val ascii = cleanTitle
                    .replace(Regex("[^\\x00-\\x7F]"), " ")
                    .replace(Regex("\\s+"), " ").trim()
                if (ascii.length >= 3) add(ascii)
            }.distinct()
            val queries = buildList {
                for (variant in titleVariants) {
                    add(
                        listOf(variant, cleanArtist)
                            .filter { it.isNotBlank() }
                            .joinToString(" ")
                    )
                    add(variant)
                }
            }.distinct()
            var best: Match? = null
            for (query in queries) {
                val candidates = search(query)
                for (candidate in candidates) {
                    val scored = score(
                        candidate, title, artist, durationMs
                    ) ?: continue
                    if (best == null || scored.score > best.score) {
                        best = scored
                    }
                }
                // A strong match from the precise query needs
                // no second search.
                if ((best?.score ?: 0) >= STRONG_SCORE) break
            }
            val match = best ?: return@withContext null
            val url = bestQualityUrl(match) ?: return@withContext null
            match.copy(url = url)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.error(
                "JioSaavn",
                "Fallback search failed: ${e.javaClass.simpleName}"
            )
            null
        }
    }

    private data class Candidate(
        val title: String,
        val artist: String,
        val durationMs: Long,
        val encryptedUrl: String,
        val has320: Boolean
    )

    private fun search(query: String): List<Candidate> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "$API?__call=search.getResults&_format=json" +
            "&_marker=0&api_version=4&ctx=web6dot0" +
            "&q=$encoded&p=1&n=10"
        val body = httpGet(url) ?: return emptyList()
        val results = JSONObject(body).optJSONArray("results")
            ?: return emptyList()
        val out = ArrayList<Candidate>()
        for (i in 0 until results.length()) {
            val row = results.optJSONObject(i) ?: continue
            val more = row.optJSONObject("more_info") ?: continue
            val encrypted = more.optString("encrypted_media_url")
            if (encrypted.isBlank()) continue
            val durationSec = more.optString("duration")
                .toLongOrNull()
                ?: row.optString("duration").toLongOrNull()
                ?: 0L
            out.add(
                Candidate(
                    title = decodeEntities(row.optString("title")),
                    artist = decodeEntities(
                        more.optString("primary_artists")
                            .ifBlank { row.optString("subtitle") }
                    ),
                    durationMs = durationSec * 1_000L,
                    encryptedUrl = encrypted,
                    has320 = more.optString("320kbps") == "true" ||
                        more.optBoolean("320kbps", false)
                )
            )
        }
        return out
    }

    /**
     * Score one candidate against the YouTube track. Returns
     * null for anything that is not confidently the same
     * song: title must match closely, and a known duration
     * far from the original (a different version/edit) is
     * rejected outright.
     */
    private fun score(
        candidate: Candidate,
        title: String,
        artist: String,
        durationMs: Long
    ): Match? {
        // 0.5.75: a karaoke/cover/guide-vocal upload is NOT
        // the same song (log: a karaoke match scored 86 and
        // played). Reject unless the original itself is one.
        val variantMarkers = listOf(
            "karaoke", "cover", "instrumental", "guide vocal",
            "ガイド", "カラオケ", "tribute", "remix", "sped up",
            "slowed", "nightcore", "8d audio"
        )
        val candidateText = normalize(
            candidate.title + " " + candidate.artist
        )
        val originalText = normalize(title + " " + artist)
        if (variantMarkers.any {
                it in candidateText && it !in originalText
            }
        ) return null
        val wantedTitle = normalize(cleanForSearch(title))
        val gotTitle = normalize(cleanForSearch(candidate.title))
        val titleScore = maxOf(
            similarity(wantedTitle, gotTitle),
            // Romaji/English half of a bilingual title.
            cleanForSearch(title)
                .split(" - ", " – ", " | ")
                .maxOfOrNull {
                    similarity(normalize(it.trim()), gotTitle)
                } ?: 0.0
        )
        if (titleScore < MIN_TITLE_SIMILARITY) return null
        var points = titleScore * 60.0
        // Artist: any shared name token counts; a total miss
        // only loses points (channel-name artists differ),
        // it does not reject on its own.
        val wanted = tokens(normalize(cleanForSearch(artist)))
        val got = tokens(normalize(candidate.artist))
        if (wanted.isNotEmpty() && got.isNotEmpty()) {
            val shared = wanted.count { it in got }
            points += 25.0 * shared / wanted.size
        } else {
            points += 12.0
        }
        // Duration: close is strong evidence; far is a
        // different version and is rejected.
        if (durationMs > 0L && candidate.durationMs > 0L) {
            val diffSec = kotlin.math.abs(
                durationMs - candidate.durationMs
            ) / 1_000L
            if (diffSec > MAX_DURATION_DIFF_SEC) return null
            points += when {
                diffSec <= 3L -> 15.0
                diffSec <= 8L -> 11.0
                diffSec <= 15L -> 7.0
                else -> 3.0
            }
        } else {
            points += 6.0
        }
        val total = points.toInt()
        if (total < MIN_SCORE) return null
        return Match(
            url = candidate.encryptedUrl,
            title = candidate.title,
            artist = candidate.artist,
            durationMs = candidate.durationMs,
            score = total,
            has320 = candidate.has320
        )
    }

    /** Decrypt and upgrade to the best available quality. */
    private fun bestQualityUrl(match: Match): String? {
        val decrypted = decrypt(match.url) ?: return null
        if (!decrypted.startsWith("http")) return null
        if (match.has320) {
            return upgradeBitrate(decrypted, 320)
        }
        // Not flagged 320: verify before upgrading so a
        // missing file never becomes a playback 404.
        for (kbps in listOf(320, 160)) {
            val upgraded = upgradeBitrate(decrypted, kbps)
            if (upgraded != decrypted && headOk(upgraded)) {
                return upgraded
            }
        }
        return decrypted
    }

    private fun upgradeBitrate(url: String, kbps: Int): String =
        url.replace(Regex("_(12|48|96|160|320)\\.mp4"), "_$kbps.mp4")

    private fun decrypt(encrypted: String): String? = try {
        val cipher = Cipher.getInstance("DES/ECB/PKCS5Padding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(DES_KEY.toByteArray(Charsets.UTF_8), "DES")
        )
        val raw = Base64.getDecoder().decode(encrypted.trim())
        String(cipher.doFinal(raw), Charsets.UTF_8).trim()
    } catch (e: Exception) {
        null
    }

    private fun httpGet(url: String): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection()
                as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
            }
            if (connection.responseCode !in 200..299) return null
            connection.inputStream.bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
        } catch (e: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun headOk(url: String): Boolean {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection()
                as HttpURLConnection).apply {
                requestMethod = "HEAD"
                connectTimeout = 5_000
                readTimeout = 5_000
                setRequestProperty("User-Agent", USER_AGENT)
            }
            connection.responseCode in 200..299
        } catch (e: Exception) {
            false
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * Strip the noise YouTube titles carry ("(Official
     * Video)", "[Lyrics]", "feat. ...", "- Topic") so both
     * the search query and the comparison see the song name.
     */
    private fun cleanForSearch(raw: String): String {
        var text = decodeEntities(raw)
        text = text.replace(
            Regex(
                "(?i)[\\(\\[][^)\\]]*(official|video|audio|lyrics?|" +
                    "visualizer|mv|hd|4k|remaster(ed)?)[^)\\]]*[\\)\\]]"
            ),
            " "
        )
        text = text.replace(Regex("(?i)\\s*-\\s*topic\\s*$"), "")
        text = text.replace(
            Regex("(?i)\\b(feat\\.?|ft\\.?|featuring)\\b.*$"), ""
        )
        return text.replace(Regex("\\s+"), " ").trim()
    }

    private fun decodeEntities(raw: String): String {
        var text = raw
            .replace("&quot;", "\"")
            .replace("&#039;", "'")
            .replace("&apos;", "'")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
        text = Regex("&#(\\d+);").replace(text) { match ->
            match.groupValues[1].toIntOrNull()
                ?.let { Character.toString(it) } ?: match.value
        }
        return text.trim()
    }

    /** Lowercase, punctuation-free form for comparison. */
    private fun normalize(raw: String): String =
        raw.lowercase()
            .replace(Regex("[^\\p{L}\\p{N} ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun tokens(normalized: String): Set<String> =
        normalized.split(" ").filter { it.length > 1 }.toSet()

    /**
     * 0..1 title similarity: exact/containment first, then
     * token Dice so word order and small extras still match.
     */
    private fun similarity(a: String, b: String): Double {
        if (a.isBlank() || b.isBlank()) return 0.0
        if (a == b) return 1.0
        if (a.contains(b) || b.contains(a)) return 0.92
        val tokensA = tokens(a)
        val tokensB = tokens(b)
        if (tokensA.isEmpty() || tokensB.isEmpty()) return 0.0
        val shared = tokensA.count { it in tokensB }
        return 2.0 * shared / (tokensA.size + tokensB.size)
    }

    private const val MIN_TITLE_SIMILARITY = 0.72
    private const val MIN_SCORE = 70
    private const val STRONG_SCORE = 88
    private const val MAX_DURATION_DIFF_SEC = 25L
}
