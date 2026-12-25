// Hibiki — GPL-3.0. YouTube player signature timestamp (sts).
//
// WHY THIS FILE EXISTS — live-verified 2026-12-24: the WEB_REMIX
// player endpoint returns playabilityStatus UNPLAYABLE ("The page
// needs to be reloaded") with ZERO formats when the request has
// no signatureTimestamp. The old streamUrl() sent none, got no
// formats at all, returned null, and the app blamed "ciphered"
// streams — but the formats were never ciphered, they were never
// sent. With the current signatureTimestamp from base.js the SAME
// request returns playability OK with direct audio URLs (itag
// 140, and 251 when present). Verified live, signed-out,
// 2026-12-24.
//
// CORRECTION (0.5.33, live-verified the same day): that fix was
// PARTIAL, and the remaining part is now solved WITHOUT a
// decipher: the ANDROID player client returns direct audio
// URLs for the same videoIds WEB_REMIX serves only ciphered
// (see InnertubeClient.streamUrlDetailed, live-probed
// 2026-12-24 — ER DRIFT, Avash episode, direct track all
// returned direct URLs, and a Range GET answered 206
// audio/mp4). Only if BOTH clients answer ciphered-only does
// a track still fail with CIPHERED_ONLY.
//
// Where sts comes from: the music.youtube.com home page embeds
// the player jsUrl ("/s/player/<hash>/player_es6.vflset/en_US/
// base.js"); that file contains "signatureTimestamp:<number>".
// sts changes only when YouTube ships a new base.js, so it is
// cached (24 h) in app-private prefs, with a last-known fallback
// (20802, current 2026-12-24) so playback still works if the
// fetch fails. No token, no account, no PO token involved.
package com.dparadox.hibiki.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

object OnlineStsStore {
    private const val PREFS = "hibiki_online_sts"
    private const val KEY_STS = "signature_timestamp"
    private const val KEY_STS_AT = "signature_timestamp_at_ms"
    private const val CACHE_TTL_MS = 24L * 60 * 60 * 1000

    /** Last-known-good sts (2026-12-24, live-verified). Fallback only. */
    const val FALLBACK_STS = 20802

    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

    @Volatile
    private var cachedSts: Int = 0

    @Volatile
    private var cachedAtMs: Long = 0L

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        cachedSts = prefs.getInt(KEY_STS, 0)
        cachedAtMs = prefs.getLong(KEY_STS_AT, 0L)
    }

    /** Cached sts, or the fallback when nothing was ever fetched. */
    fun currentOrFallback(): Int = if (cachedSts > 0) cachedSts else FALLBACK_STS

    /**
     * Fresh-enough sts for a player call: cached when younger
     * than the TTL, otherwise fetched from base.js in the
     * background. Never throws; on any failure returns the
     * cached value, or the fallback when there is none.
     */
    suspend fun signatureTimestamp(context: Context): Int =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            if (cachedSts > 0 && now - cachedAtMs < CACHE_TTL_MS) {
                return@withContext cachedSts
            }
            val fresh = fetchFresh()
            if (fresh != null && fresh > 0) {
                cachedSts = fresh
                cachedAtMs = now
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putInt(KEY_STS, fresh)
                    .putLong(KEY_STS_AT, now)
                    .apply()
                return@withContext fresh
            }
            currentOrFallback()
        }

    /**
     * Force a fresh sts fetch, ignoring the cache. Used by the
     * player when a track comes back NOT_PLAYABLE ("The page
     * needs to be reloaded"): the cached sts may be from a
     * superseded base.js, so the track is retried once with a
     * freshly fetched value before giving up. Never throws.
     */
    suspend fun refresh(context: Context): Int =
        withContext(Dispatchers.IO) {
            val fresh = fetchFresh()
            if (fresh != null && fresh > 0) {
                cachedSts = fresh
                cachedAtMs = System.currentTimeMillis()
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putInt(KEY_STS, fresh)
                    .putLong(KEY_STS_AT, cachedAtMs)
                    .apply()
                return@withContext fresh
            }
            currentOrFallback()
        }

    /** One fetch round: home page -> jsUrl -> base.js -> sts. Null on any failure. */
    private fun fetchFresh(): Int? {
        return try {
            val home = httpGet("https://music.youtube.com/") ?: return null
            val jsUrl = Regex("\"jsUrl\":\"([^\"]+base\\.js[^\"]*)\"")
                .find(home)?.groupValues?.getOrNull(1) ?: return null
            val baseUrl = if (jsUrl.startsWith("http")) jsUrl
            else "https://music.youtube.com$jsUrl"
            val baseJs = httpGet(baseUrl) ?: return null
            Regex("signatureTimestamp:(\\d+)").find(baseJs)
                ?.groupValues?.getOrNull(1)?.toIntOrNull()
        } catch (e: Exception) {
            null
        }
    }

    private fun httpGet(url: String): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 15_000
                setRequestProperty("User-Agent", USER_AGENT)
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
            connection.inputStream.bufferedReader(Charsets.UTF_8).readText()
        } catch (e: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }
}
