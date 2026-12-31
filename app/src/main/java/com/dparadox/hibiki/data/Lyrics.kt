package com.dparadox.hibiki.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.Normalizer

/** One lyric line; [timeMs] is null for plain (unsynced) lyrics. */
data class LyricLine(
    val timeMs: Long?,
    val text: String
)

enum class LyricsSource(val label: String) {
    SIDECAR(".lrc file"),
    SAVED("Saved on device"),
    EMBEDDED("Embedded in file"),
    LRCLIB("LRCLIB"),
    BETTER_LYRICS("BetterLyrics"),
    LYRICS_PLUS("LyricsPlus"),
    PAXSENIX("Paxsenix"),
    LYRICS_OVH("Lyrics.ovh"),
    ONLINE("Online"),
    /** Fetched from the song's own source: YouTube Music. */
    YOUTUBE_MUSIC("YouTube Music")
}

data class LyricsResult(
    val lines: List<LyricLine>,
    val source: LyricsSource,
    /** True only for a fresh fetch that could not be saved on-device. */
    val saveFailed: Boolean = false
) {
    val isSynced: Boolean
        get() = lines.any { it.timeMs != null }

    val plainText: String
        get() = lines.joinToString("\n") { it.text }
}

/**
 * Lyrics lookup, best-effort and dependency-free.
 *
 * Local sources (no network): sidecar .lrc next to the audio file,
 * lyrics previously fetched and saved in app storage, and lyrics
 * embedded in the file itself (ID3 USLT/SYLT, FLAC/Ogg Vorbis
 * LYRICS comment, MP4 copyright-lyr atom). Synced lyrics from any
 * of these beat plain lyrics from any other; within the same kind
 * the order above decides (sidecar, then saved, then embedded).
 *
 * Online: LRCLIB (free, no key). A successful fetch is saved under
 * filesDir/lyrics keyed by song id + uri hash, so it loads offline
 * afterwards and stays attached to that song.
 */
object LyricsRepository {

    private const val MAX_PICKED_BYTES = 2 * 1024 * 1024
    private const val MAX_SCAN_BYTES = 12 * 1024 * 1024
    private const val MAX_TAG_BYTES = 8 * 1024 * 1024

    // ------------------------------------------------------------ local

    private val localCache = mutableMapOf<String, LyricsResult?>()

    /**
     * Drop every cached local-lyrics result. Called on manual
     * library refresh so an externally added/edited/removed .lrc
     * sidecar (or embedded-tag change) is picked up instead of the
     * stale in-memory copy surviving for the whole process.
     */
    fun invalidateLocalCache() {
        synchronized(localCache) { localCache.clear() }
    }

    /**
     * Save a fresh fetch without downgrading: plain fetched lyrics
     * must never overwrite/delete saved synced lyrics (a re-fetch
     * that only finds plain this time keeps the synced copy and
     * returns it). Synced fetches always save normally.
     */
    private fun saveFetchedLyrics(
        context: Context,
        song: Song,
        rawText: String,
        parsed: LyricsResult
    ): LyricsResult {
        if (!parsed.isSynced) {
            val existing = loadSaved(context, song)
            if (existing != null && existing.isSynced) {
                return existing
            }
        }
        val saved = saveLyrics(
            context, song, rawText, synced = parsed.isSynced
        )
        return parsed.copy(saveFailed = !saved)
    }

    suspend fun loadLocal(context: Context, song: Song): LyricsResult? =
        withContext(Dispatchers.IO) {
            val cacheKey = "${song.id}|${song.uri}"
            synchronized(localCache) {
                if (localCache.containsKey(cacheKey)) {
                    return@withContext localCache[cacheKey]
                }
            }
            // Synced beats plain across all local sources, so a plain
            // sidecar must not hide synced saved/embedded lyrics (and
            // vice versa). Providers run lazily in priority order:
            // the first synced result wins immediately, otherwise the
            // first plain result is kept as the fallback.
            var firstPlain: LyricsResult? = null
            val providers: List<() -> LyricsResult?> = listOf(
                { loadSidecar(context, song) },
                { loadSaved(context, song) },
                { loadEmbedded(context, song) }
            )
            for (provider in providers) {
                val candidate = runCatching { provider() }.getOrNull() ?: continue
                if (candidate.isSynced) {
                    synchronized(localCache) { localCache[cacheKey] = candidate }
                    return@withContext candidate
                }
                if (firstPlain == null) firstPlain = candidate
            }
            synchronized(localCache) { localCache[cacheKey] = firstPlain }
            firstPlain
        }

    /** Parse LRC text ([mm:ss.xx] lines, multi-timestamp, [offset:]) or plain text. */
    fun parseLyricsText(text: String, source: LyricsSource): LyricsResult? {
        val cleaned = text.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n').trim()
        if (cleaned.isBlank()) return null
        val stamp = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
        val offsetRegex = Regex("""(?i)\[offset:\s*([+-]?\d+)\s*]""")
        val metaRegex = Regex(
            """(?i)^\[(ti|ar|al|au|by|length|re|ve|offset):.*]\s*$"""
        )
        var offsetMs = 0L
        offsetRegex.find(cleaned)?.groupValues?.getOrNull(1)
            ?.toLongOrNull()?.let { offsetMs = it }

        val synced = mutableListOf<LyricLine>()
        val plain = mutableListOf<LyricLine>()
        for (rawLine in cleaned.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty()) {
                plain.add(LyricLine(null, ""))
                continue
            }
            if (metaRegex.matches(line)) continue
            val stamps = stamp.findAll(line).toList()
            if (stamps.isEmpty()) {
                plain.add(LyricLine(null, line))
            } else {
                val lyricText = line.replace(stamp, "")
                    .replace(Regex("<\\d{1,3}:\\d{2}(?:[.:]\\d{1,3})?>"), "")
                    .trim()
                for (match in stamps) {
                    val minutes = match.groupValues[1].toLongOrNull() ?: 0L
                    val seconds = match.groupValues[2].toLongOrNull() ?: 0L
                    val fraction = match.groupValues.getOrNull(3).orEmpty()
                    val fractionMs = when (fraction.length) {
                        0 -> 0L
                        1 -> fraction.toLongOrNull()?.times(100L) ?: 0L
                        2 -> fraction.toLongOrNull()?.times(10L) ?: 0L
                        else -> fraction.take(3).toLongOrNull() ?: 0L
                    }
                    val timeMs = (minutes * 60_000L + seconds * 1_000L +
                        fractionMs + offsetMs).coerceAtLeast(0L)
                    synced.add(LyricLine(timeMs, lyricText))
                }
            }
        }
        val lines = if (synced.isNotEmpty()) {
            synced.sortedBy { it.timeMs ?: 0L }
        } else {
            plain.dropWhile { it.text.isBlank() }
                .dropLastWhile { it.text.isBlank() }
        }
        if (lines.none { it.text.isNotBlank() }) return null
        return LyricsResult(lines, source)
    }


    /** Decode .lrc bytes: UTF-16/UTF-8 BOM aware, legacy fallback. */
    private fun decodeLyricsBytes(bytes: ByteArray): String {
        if (bytes.size >= 2) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            if (b0 == 0xFF && b1 == 0xFE) return String(bytes, charset("UTF-16LE")).removePrefix("\uFEFF")
            if (b0 == 0xFE && b1 == 0xFF) return String(bytes, charset("UTF-16BE")).removePrefix("\uFEFF")
        }
        val utf8 = String(bytes, Charsets.UTF_8)
        return if (utf8.count { it == '\uFFFD' } > 4) String(bytes, charset("ISO-8859-1")) else utf8
    }

    // ------------------------------------------------------------ saved

    private fun savedKey(song: Song): String {
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(song.uri.toString().toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(16)
        return "${song.id}_$hash"
    }

    private fun lyricsDir(context: Context): File =
        File(context.filesDir, "lyrics")

    private fun loadSaved(context: Context, song: Song): LyricsResult? {
        val dir = lyricsDir(context)
        for (ext in listOf("lrc", "txt")) {
            val file = File(dir, "${savedKey(song)}.$ext")
            if (file.isFile) {
                val text = runCatching { file.readText(Charsets.UTF_8) }
                    .getOrNull() ?: continue
                parseLyricsText(text, LyricsSource.SAVED)?.let { return it }
            }
        }
        return null
    }

    /** True when fetched lyrics are saved on-device for [song]. */
    suspend fun hasSaved(context: Context, song: Song): Boolean =
        withContext(Dispatchers.IO) {
            val dir = lyricsDir(context)
            val key = savedKey(song)
            listOf("lrc", "txt").any { ext ->
                File(dir, "$key.$ext").isFile
            }
        }

    /**
     * Delete saved lyrics for [song]. Returns true when no saved
     * file remains (including when there was none to begin with).
     */
    suspend fun removeSaved(context: Context, song: Song): Boolean =
        withContext(Dispatchers.IO) {
            val dir = lyricsDir(context)
            val key = savedKey(song)
            var allGone = true
            for (ext in listOf("lrc", "txt")) {
                val file = File(dir, "$key.$ext")
                if (file.exists() && !file.delete()) allGone = false
            }
            synchronized(localCache) {
                localCache.remove("${song.id}|${song.uri}")
            }
            allGone
        }

    /**
     * Copy a user-picked .lrc/.txt file into the saved lyrics for
     * [song] (the "Pick .lrc file" flow). Returns the parsed
     * lyrics with source SAVED, or null when the file cannot be
     * read, is too large, or holds no readable lyrics; in that
     * case nothing is saved. [LyricsResult.saveFailed] is set
     * when the lyrics parsed but could not be written on-device.
     */
    suspend fun importPickedLyrics(
        context: Context,
        song: Song,
        uri: Uri
    ): LyricsResult? = withContext(Dispatchers.IO) {
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(MAX_PICKED_BYTES + 1)
                var total = 0
                while (total < buffer.size) {
                    val read = input.read(buffer, total, buffer.size - total)
                    if (read < 0) break
                    total += read
                }
                if (total > MAX_PICKED_BYTES) null
                else buffer.copyOf(total)
            }
        }.getOrNull() ?: return@withContext null
        val text = decodeLyricsBytes(bytes)
        val parsed = parseLyricsText(text, LyricsSource.SAVED)
            ?: return@withContext null
        val saved = saveLyrics(context, song, text, synced = parsed.isSynced)
        parsed.copy(saveFailed = !saved)
    }

    /**
     * Save fetched lyrics atomically: write a temp file in the same
     * directory, flush it to disk, then rename over the target, so a
     * crash or full disk mid-write never leaves a truncated file
     * behind (and any previously saved lyrics stay intact until the
     * new ones are complete). Returns false if saving failed; the
     * caller still shows the fetched lyrics either way.
     */
    private fun saveLyrics(
        context: Context,
        song: Song,
        rawText: String,
        synced: Boolean
    ): Boolean {
        var tempFile: File? = null
        return try {
            val dir = lyricsDir(context)
            if (!dir.exists() && !dir.mkdirs()) return false
            if (!dir.isDirectory) return false
            val keepExt = if (synced) "lrc" else "txt"
            val dropExt = if (synced) "txt" else "lrc"
            val key = savedKey(song)
            val target = File(dir, "$key.$keepExt")
            val temp = File.createTempFile("lyrics-", ".tmp", dir)
            tempFile = temp
            FileOutputStream(temp).use { output ->
                output.write(rawText.toByteArray(Charsets.UTF_8))
                output.flush()
                output.fd.sync()
            }
            if (!temp.renameTo(target)) {
                // Some filesystems refuse to rename over an existing
                // file; only then fall back to delete + rename.
                if (target.exists() && !target.delete()) return false
                if (!temp.renameTo(target)) return false
            }
            tempFile = null // renamed into place, nothing to clean up
            // Drop the other-kind file only after the new one is in
            // place, so a failed save keeps the old lyrics.
            val stale = File(dir, "$key.$dropExt")
            if (stale.exists()) stale.delete()
            synchronized(localCache) {
                localCache.remove("${song.id}|${song.uri}")
            }
            // New lyrics are already in place; a stale other-kind
            // file that refuses deletion does not make this a
            // failed save (synced still wins on load).
            true
        } catch (e: Exception) {
            false
        } finally {
            tempFile?.delete()
        }
    }

    // ------------------------------------------------------------ sidecar

    private fun loadSidecar(context: Context, song: Song): LyricsResult? {
        // 1) Real file path (file:// uri or MediaStore DATA column).
        resolveFilePath(context, song)?.let { path ->
            val audioFile = File(path)
            val parent = audioFile.parentFile
            if (parent != null) {
                val base = audioFile.name.substringBeforeLast('.')
                val candidates = listOf(
                    File(parent, "$base.lrc"),
                    File(parent, "$base.LRC"),
                    File(parent, "${audioFile.name}.lrc")
                )
                for (candidate in candidates) {
                    if (candidate.isFile) {
                        readTextFile(candidate)?.let { text ->
                            parseLyricsText(text, LyricsSource.SIDECAR)
                                ?.let { return it }
                        }
                    }
                }
            }
        }
        // 2) SAF document uri: sibling document in the same folder.
        loadSidecarDocument(context, song.uri)?.let { return it }
        return null
    }

    private fun readTextFile(file: File): String? = runCatching {
        if (file.length() > 2_000_000L) return@runCatching null
        decodeLyricsBytes(file.readBytes())
    }.getOrNull()

    private fun resolveFilePath(context: Context, song: Song): String? {
        val uri = song.uri
        if (uri.scheme == "file") return uri.path
        if (uri.scheme != "content") return null
        // MediaStore DATA is deprecated but still the reliable way to
        // find the sibling .lrc on most devices; failure is fine.
        runCatching {
            @Suppress("DEPRECATION")
            val projection = arrayOf(MediaStore.Audio.Media.DATA)
            context.contentResolver.query(uri, projection, null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val col = cursor.getColumnIndex(
                            MediaStore.Audio.Media.DATA
                        )
                        if (col >= 0) {
                            cursor.getString(col)
                                ?.takeIf { it.isNotBlank() }
                                ?.let { return it }
                        }
                    }
                }
        }
        return null
    }

    private fun loadSidecarDocument(
        context: Context,
        uri: Uri
    ): LyricsResult? {
        if (!runCatching { DocumentsContract.isDocumentUri(context, uri) }
                .getOrDefault(false)
        ) {
            return null
        }
        return runCatching {
            val documentId = DocumentsContract.getDocumentId(uri)
            val parentId = documentId.substringBeforeLast('/', "")
            if (parentId.isBlank()) return@runCatching null
            val fileName = documentId.substringAfterLast('/')
            val base = fileName.substringBeforeLast('.')
            val authority = uri.authority ?: return@runCatching null
            val isTree = runCatching { DocumentsContract.isTreeUri(uri) }
                .getOrDefault(false)
            for (name in listOf("$base.lrc", "$base.LRC", "$fileName.lrc")) {
                val childId = "$parentId/$name"
                val childUri = if (isTree) {
                    DocumentsContract.buildDocumentUriUsingTree(uri, childId)
                } else {
                    DocumentsContract.buildDocumentUri(authority, childId)
                }
                val text = runCatching {
                    context.contentResolver.openInputStream(childUri)
                        ?.use { stream ->
                            decodeLyricsBytes(stream.readNBytesCompat(2_000_000))
                        }
                }.getOrNull() ?: continue
                parseLyricsText(text, LyricsSource.SIDECAR)
                    ?.let { return@runCatching it }
            }
            null
        }.getOrNull()
    }

    // ------------------------------------------------------------ embedded

    private fun loadEmbedded(context: Context, song: Song): LyricsResult? {
        val bytes = readForScan(context, song.uri) ?: return null
        if (bytes.size < 4) return null
        return when {
            startsWith(bytes, "ID3") -> parseId3(bytes)
            startsWith(bytes, "fLaC") -> parseFlac(bytes)
            else -> parseOggComments(bytes)
                ?: parseMp4LyricsAtom(bytes)
                ?: scanLyricsComment(bytes)
        }
    }

    /**
     * Read up to [MAX_SCAN_BYTES]. For a large file whose metadata sits
     * at the end (MP4 moov), read head + tail instead of only the head.
     */
    private fun readForScan(context: Context, uri: Uri): ByteArray? {
        runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                val size = pfd.statSize
                if (size > MAX_SCAN_BYTES) {
                    val headSize = 4 * 1024 * 1024
                    val tailSize = MAX_SCAN_BYTES - headSize
                    val input = FileInputStream(pfd.fileDescriptor)
                    val channel = input.channel
                    val head = ByteArray(headSize)
                    channel.position(0)
                    readFully(input, head)
                    val tail = ByteArray(tailSize)
                    channel.position(size - tailSize)
                    readFully(input, tail)
                    return head + byteArrayOf(0) + tail
                }
            }
        }
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(MAX_SCAN_BYTES)
                var total = 0
                while (total < buffer.size) {
                    val read = input.read(buffer, total, buffer.size - total)
                    if (read < 0) break
                    total += read
                }
                if (total == 0) null else buffer.copyOf(total)
            }
        }.getOrNull()
    }

    private fun readFully(input: FileInputStream, target: ByteArray) {
        var total = 0
        while (total < target.size) {
            val read = input.read(target, total, target.size - total)
            if (read < 0) break
            total += read
        }
    }

    private fun startsWith(bytes: ByteArray, prefix: String): Boolean {
        if (bytes.size < prefix.length) return false
        return prefix.indices.all { bytes[it] == prefix[it].code.toByte() }
    }

    // ---- ID3v2 (MP3): USLT / SYLT / TXXX-LYRICS, incl. v2.2 ULT / SLT

    private fun parseId3(bytes: ByteArray): LyricsResult? {
        if (bytes.size < 10) return null
        val major = bytes[3].toInt() and 0xFF
        val tagSize = syncSafeInt(bytes, 6)
        val tagEnd = minOf(bytes.size, 10 + tagSize, MAX_TAG_BYTES)
        var pos = 10
        // Extended header (v2.3/v2.4 flag 0x40): skip it.
        if (major >= 3 && (bytes[5].toInt() and 0x40) != 0 && pos + 4 <= tagEnd) {
            val extSize = if (major == 4) syncSafeInt(bytes, pos)
            else bigEndianInt(bytes, pos)
            pos += if (major == 4) extSize else extSize + 4
        }
        var plain: LyricsResult? = null
        while (pos < tagEnd) {
            val idLength = if (major == 2) 3 else 4
            val headerLength = if (major == 2) 6 else 10
            if (pos + headerLength > tagEnd) break
            val frameId = String(bytes, pos, idLength, Charsets.ISO_8859_1)
            if (frameId.any { it.code == 0 }) break // padding
            val frameSize = when (major) {
                2 -> ((bytes[pos + 3].toInt() and 0xFF) shl 16) or
                    ((bytes[pos + 4].toInt() and 0xFF) shl 8) or
                    (bytes[pos + 5].toInt() and 0xFF)
                4 -> syncSafeInt(bytes, pos + 4)
                else -> bigEndianInt(bytes, pos + 4)
            }
            val frameStart = pos + headerLength
            if (frameSize <= 0 || frameSize > MAX_TAG_BYTES) break
            val frameEnd = minOf(tagEnd, frameStart + frameSize)
            when (frameId) {
                "SYLT", "SLT" -> parseSylt(bytes, frameStart, frameEnd)
                    ?.let { return it }
                "USLT", "ULT" -> if (plain == null) {
                    plain = parseUslt(bytes, frameStart, frameEnd)
                }
                "TXXX" -> if (plain == null) {
                    plain = parseTxxxLyrics(bytes, frameStart, frameEnd)
                }
            }
            pos = frameStart + frameSize
        }
        return plain
    }

    private fun syncSafeInt(bytes: ByteArray, offset: Int): Int {
        if (offset + 4 > bytes.size) return 0
        return ((bytes[offset].toInt() and 0x7F) shl 21) or
            ((bytes[offset + 1].toInt() and 0x7F) shl 14) or
            ((bytes[offset + 2].toInt() and 0x7F) shl 7) or
            (bytes[offset + 3].toInt() and 0x7F)
    }

    private fun bigEndianInt(bytes: ByteArray, offset: Int): Int {
        if (offset + 4 > bytes.size) return 0
        return ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
    }

    private fun id3Charset(encoding: Int) = when (encoding) {
        1 -> Charsets.UTF_16
        2 -> Charsets.UTF_16BE
        3 -> Charsets.UTF_8
        else -> Charsets.ISO_8859_1
    }

    /** Offset just past a null-terminated ID3 string starting at [start]. */
    private fun skipId3String(
        bytes: ByteArray,
        start: Int,
        end: Int,
        encoding: Int
    ): Int {
        var i = start
        if (encoding == 1 || encoding == 2) {
            while (i + 1 < end) {
                if (bytes[i] == 0.toByte() && bytes[i + 1] == 0.toByte()) {
                    return i + 2
                }
                i += 2
            }
            return end
        }
        while (i < end && bytes[i] != 0.toByte()) i++
        return minOf(end, i + 1)
    }

    private fun decodeId3Text(
        bytes: ByteArray,
        start: Int,
        end: Int,
        encoding: Int
    ): String {
        if (start >= end) return ""
        return String(bytes, start, end - start, id3Charset(encoding))
            .trim('\u0000', ' ', '\n', '\r', '\t')
    }

    private fun parseUslt(
        bytes: ByteArray,
        start: Int,
        end: Int
    ): LyricsResult? {
        if (end - start < 5) return null
        val encoding = bytes[start].toInt() and 0xFF
        // encoding(1) + language(3) + descriptor(null-terminated) + text
        val textStart = skipId3String(bytes, start + 4, end, encoding)
        val text = decodeId3Text(bytes, textStart, end, encoding)
        return parseLyricsText(text, LyricsSource.EMBEDDED)
    }

    private fun parseSylt(
        bytes: ByteArray,
        start: Int,
        end: Int
    ): LyricsResult? {
        // encoding(1) + language(3) + timestamp format(1) + type(1)
        // + descriptor + repeated (text null-terminated + 4-byte time)
        if (end - start < 7) return null
        val encoding = bytes[start].toInt() and 0xFF
        val timestampFormat = bytes[start + 4].toInt() and 0xFF
        if (timestampFormat != 1) return null // 1 = milliseconds
        var pos = skipId3String(bytes, start + 6, end, encoding)
        val lines = mutableListOf<LyricLine>()
        while (pos < end) {
            val textEnd = skipId3String(bytes, pos, end, encoding)
            val terminator = if (encoding == 1 || encoding == 2) 2 else 1
            val text = decodeId3Text(
                bytes, pos, maxOf(pos, textEnd - terminator), encoding
            )
            if (textEnd + 4 > end) break
            val timeMs = bigEndianInt(bytes, textEnd).toLong()
            if (text.isNotBlank()) lines.add(LyricLine(timeMs, text))
            pos = textEnd + 4
        }
        if (lines.isEmpty()) return null
        return LyricsResult(
            lines.sortedBy { it.timeMs ?: 0L },
            LyricsSource.EMBEDDED
        )
    }

    private fun parseTxxxLyrics(
        bytes: ByteArray,
        start: Int,
        end: Int
    ): LyricsResult? {
        if (end - start < 2) return null
        val encoding = bytes[start].toInt() and 0xFF
        val valueStart = skipId3String(bytes, start + 1, end, encoding)
        val description = decodeId3Text(
            bytes, start + 1,
            maxOf(start + 1, valueStart - if (encoding == 1 || encoding == 2) 2 else 1),
            encoding
        )
        if (!description.contains("lyric", ignoreCase = true)) return null
        val text = decodeId3Text(bytes, valueStart, end, encoding)
        return parseLyricsText(text, LyricsSource.EMBEDDED)
    }

    // ---- FLAC / Ogg Vorbis comments: LYRICS=...

    private fun parseFlac(bytes: ByteArray): LyricsResult? {
        var pos = 4
        while (pos + 4 <= bytes.size) {
            val header = bytes[pos].toInt() and 0xFF
            val isLast = (header and 0x80) != 0
            val blockType = header and 0x7F
            val blockLength = ((bytes[pos + 1].toInt() and 0xFF) shl 16) or
                ((bytes[pos + 2].toInt() and 0xFF) shl 8) or
                (bytes[pos + 3].toInt() and 0xFF)
            val blockStart = pos + 4
            if (blockType == 4) { // Vorbis comment
                return parseVorbisComment(bytes, blockStart)
            }
            if (isLast) break
            pos = blockStart + blockLength
        }
        return null
    }

    private fun parseOggComments(bytes: ByteArray): LyricsResult? {
        for (marker in listOf("\u0003vorbis", "OpusTags")) {
            val index = indexOfAscii(bytes, marker)
            if (index >= 0) {
                parseVorbisComment(bytes, index + marker.length)
                    ?.let { return it }
            }
        }
        return null
    }

    /** Vorbis comment body: vendor, then length-prefixed KEY=value entries. */
    private fun parseVorbisComment(
        bytes: ByteArray,
        start: Int
    ): LyricsResult? {
        var pos = start
        fun readLittleEndianInt(): Int? {
            if (pos + 4 > bytes.size) return null
            val value = (bytes[pos].toInt() and 0xFF) or
                ((bytes[pos + 1].toInt() and 0xFF) shl 8) or
                ((bytes[pos + 2].toInt() and 0xFF) shl 16) or
                ((bytes[pos + 3].toInt() and 0xFF) shl 24)
            pos += 4
            return value
        }
        val vendorLength = readLittleEndianInt() ?: return null
        if (vendorLength < 0 || pos.toLong() + vendorLength > bytes.size) return null
        pos += vendorLength
        val count = readLittleEndianInt() ?: return null
        if (count < 0 || count > 512) return null
        repeat(count) {
            val length = readLittleEndianInt() ?: return null
            if (length < 0 || pos.toLong() + length > bytes.size) return null
            val entry = String(bytes, pos, length, Charsets.UTF_8)
            pos += length
            val key = entry.substringBefore('=', "").trim().uppercase()
            if (key == "LYRICS" || key == "UNSYNCEDLYRICS" ||
                key == "UNSYNCED LYRICS"
            ) {
                val value = entry.substringAfter('=', "")
                parseLyricsText(value, LyricsSource.EMBEDDED)
                    ?.let { return it }
            }
        }
        return null
    }

    // ---- MP4/M4A: (c)lyr atom containing a data atom

    private fun parseMp4LyricsAtom(bytes: ByteArray): LyricsResult? {
        // 0xA9 'l' 'y' 'r'
        var searchFrom = 0
        while (searchFrom < bytes.size - 4) {
            var index = -1
            for (i in searchFrom until bytes.size - 3) {
                if ((bytes[i].toInt() and 0xFF) == 0xA9 &&
                    bytes[i + 1] == 'l'.code.toByte() &&
                    bytes[i + 2] == 'y'.code.toByte() &&
                    bytes[i + 3] == 'r'.code.toByte()
                ) {
                    index = i
                    break
                }
            }
            if (index < 0) return null
            // Inside: size(4) "data" type(4) locale(4) UTF-8 text
            val dataIndex = indexOfAscii(bytes, "data", index, index + 64)
            if (dataIndex >= 4) {
                val dataSize = bigEndianInt(bytes, dataIndex - 4)
                val textStart = dataIndex + 12
                val textEnd = if (dataSize > 16) {
                    minOf(bytes.size, dataIndex - 4 + dataSize)
                } else {
                    bytes.size
                }
                if (textStart < textEnd) {
                    val text = String(
                        bytes, textStart, textEnd - textStart, Charsets.UTF_8
                    ).trim('\u0000', ' ', '\n', '\r')
                    parseLyricsText(text, LyricsSource.EMBEDDED)
                        ?.let { return it }
                }
            }
            searchFrom = index + 4
        }
        return null
    }

    /** Last-resort scan for a raw LYRICS= comment in the scanned bytes. */
    private fun scanLyricsComment(bytes: ByteArray): LyricsResult? {
        val index = indexOfAscii(bytes, "LYRICS=", ignoreCase = true)
        if (index < 0) return null
        val start = index + "LYRICS=".length
        var end = start
        while (end < bytes.size && end - start < 64 * 1024) {
            val byte = bytes[end].toInt() and 0xFF
            if (byte == 0) break
            end++
        }
        if (end - start < 20) return null
        val text = String(bytes, start, end - start, Charsets.UTF_8)
            .filter { it == '\n' || it == '\r' || it == '\t' || it.code >= 32 }
            .trim()
        if (!text.contains('\n') && text.length < 80) return null
        return parseLyricsText(text, LyricsSource.EMBEDDED)
    }

    private fun indexOfAscii(
        bytes: ByteArray,
        needle: String,
        from: Int = 0,
        until: Int = bytes.size,
        ignoreCase: Boolean = false
    ): Int {
        val limit = minOf(until, bytes.size) - needle.length
        var i = maxOf(0, from)
        while (i <= limit) {
            var matched = true
            for (j in needle.indices) {
                val byteChar = (bytes[i + j].toInt() and 0xFF).toChar()
                val equal = if (ignoreCase) {
                    byteChar.equals(needle[j], ignoreCase = true)
                } else {
                    byteChar == needle[j]
                }
                if (!equal) {
                    matched = false
                    break
                }
            }
            if (matched) return i
            i++
        }
        return -1
    }

    // ------------------------------------------------------------ source-first fetch
    //
    // Online songs come from YouTube Music, so their lyrics are
    // fetched from YouTube Music FIRST (Innertube lyrics tab —
    // see InnertubeClient.fetchYouTubeMusicLyrics; the same flow
    // Metrolist's YouTubeLyricsProvider uses), and LRCLIB is
    // only the fallback when the source itself has no lyrics.
    // Device songs have no videoId, so they go straight to
    // LRCLIB as before. A transport failure on YouTube Music
    // is NOT "no lyrics" — it is reported as a connection
    // problem and LRCLIB is not tried on top of it (it would
    // fail the same way and hide the real cause).

    /**
     * The YouTube videoId for an online song, or null for a
     * device song. Played online tracks are registered by id
     * (OnlineTrackRegistry); library rows carry the watch-page
     * URI instead, so that is the fallback.
     */
    fun videoIdFor(song: Song): String? {
        OnlineTrackRegistry.trackForId(song.id)?.videoId
            ?.takeIf { it.isNotBlank() }?.let { return it }
        val uri = song.uri
        // Watch-page URIs (library display rows, playlist
        // entries, shared links): Music and plain YouTube
        // hosts, plus youtu.be short links. A stream URL
        // (googlevideo) carries no videoId and never matches.
        when (uri.host) {
            "music.youtube.com", "youtube.com",
            "www.youtube.com", "m.youtube.com" -> {
                uri.getQueryParameter("v")
                    ?.takeIf { it.isNotBlank() }
                    ?.let { return it }
            }
            "youtu.be" -> {
                uri.lastPathSegment?.takeIf { it.isNotBlank() }
                    ?.let { return it }
            }
        }
        // Downloaded YouTube Music songs (0.5.97): the file
        // URI carries no videoId and the registry entry can
        // be absent (never played online, evicted past its
        // 500 cap, backup without the registry), which hid
        // the like/dislike row for a song that plainly is
        // from YouTube Music. The download store knows the
        // videoId by the shared OnlineId. Adopted public
        // files carry a synthetic "local-" id - not a real
        // videoId, so they stay unrated rather than rating
        // a made-up id. Device songs never match: their ids
        // live outside the OnlineId range.
        if (OnlineId.isOnlineId(song.id)) {
            DownloadsStore.downloads.value.firstOrNull {
                !it.videoId.startsWith("local-") &&
                    OnlineId.idFor(it.videoId) == song.id
            }?.videoId?.let { return it }
        }
        return null
    }

    /** True when this song is an online (YouTube Music) song. */
    fun isOnlineSong(song: Song): Boolean =
        videoIdFor(song) != null || song.source == "YouTube Music"

    /**
     * Fetch lyrics from YouTube Music for an online song and
     * save them on-device for offline use (same saved store as
     * LRCLIB fetches). Failure carries a user-readable message:
     * "YouTube Music has no lyrics for this song." when the
     * source genuinely has none, a connection message when the
     * request itself failed.
     */
    suspend fun fetchFromYouTubeMusic(
        context: Context,
        song: Song
    ): Result<LyricsResult> = withContext(Dispatchers.IO) {
        runCatching {
            val videoId = videoIdFor(song)
                ?: throw IllegalStateException(
                    "This song is not from YouTube Music."
                )
            val auth = OnlineAuthStore.current()
            val fetched = InnertubeClient.fetchYouTubeMusicLyrics(videoId, auth)
            when (fetched.problem) {
                InnertubeClient.YouTubeLyricsProblem.NO_LYRICS ->
                    throw IllegalStateException(
                        "YouTube Music has no lyrics for this song."
                    )
                InnertubeClient.YouTubeLyricsProblem.TRANSPORT ->
                    throw IllegalStateException(fetched.detail)
                InnertubeClient.YouTubeLyricsProblem.NONE -> {
                    val parsed = parseLyricsText(
                        fetched.text, LyricsSource.YOUTUBE_MUSIC
                    ) ?: throw IllegalStateException(
                        "YouTube Music has no lyrics for this song."
                    )
                    ensureActive()
                    saveFetchedLyrics(context, song, fetched.text, parsed)
                }
            }
        }.fold(
            onSuccess = { Result.success(it) },
            onFailure = { error ->
                when (error) {
                    is kotlinx.coroutines.CancellationException -> throw error
                    is IllegalStateException -> Result.failure(error)
                    else -> Result.failure(
                        IllegalStateException(
                            "Could not reach YouTube Music. Check " +
                                "your internet connection and try again."
                        )
                    )
                }
            }
        )
    }

    /**
     * Fetch lyrics from the song's own source first. Online
     * songs: YouTube Music, then LRCLIB only when YouTube
     * Music has no lyrics for the song. Device songs: LRCLIB
     * directly. When neither source has lyrics, the failure
     * says so honestly instead of a bare "not found".
     */
    suspend fun fetchFromSource(
        context: Context,
        song: Song
    ): Result<LyricsResult> {
        var plainFallback: LyricsResult? = null
        val videoId = videoIdFor(song)
        if (videoId != null) {
            val fromYouTube = fetchFromYouTubeMusic(context, song)
            if (fromYouTube.isSuccess) {
                AppLog.success("Lyrics", "Fetched for ${song.title}")
                val yt = fromYouTube.getOrNull()
                if (yt?.isSynced == true) return fromYouTube
                // Plain YouTube Music text is kept, but synced
                // lines from the provider chain below win over it.
                plainFallback = yt
            } else {
                val youTubeError = fromYouTube.exceptionOrNull()
                if (youTubeError is
                    kotlinx.coroutines.CancellationException
                ) {
                    throw youTubeError
                }
            }
        }
        // Internal auto-fallback chain (0.5.77), no provider UI:
        // LRCLIB -> BetterLyrics -> LyricsPlus -> Paxsenix ->
        // Lyrics.ovh. First synced result wins; plain text is
        // only a fallback. Every provider fails silently into
        // the next, and results are saved on-device (cache).
        val chain: List<suspend () -> LyricsResult?> = listOf(
            { fetchFromLrclib(context, song).getOrNull() },
            { fetchFromBetterLyrics(context, song) },
            { fetchFromLyricsPlus(context, song) },
            { fetchFromPaxsenix(context, song) },
            { fetchFromLyricsOvh(context, song) }
        )
        for (provider in chain) {
            val result = try {
                provider()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            } ?: continue
            if (result.isSynced) {
                AppLog.success(
                    "Lyrics",
                    "Fetched from ${result.source.label} " +
                        "for ${song.title}"
                )
                // Only the chosen result is cached (0.5.78):
                // saving every plain provider answer on the way
                // poisoned the saved store with a worse source
                // than the one finally shown.
                val chosen = if (result.source ==
                    LyricsSource.LRCLIB ||
                    result.source == LyricsSource.YOUTUBE_MUSIC
                ) {
                    result
                } else {
                    saveProviderResult(context, song, result)
                }
                return Result.success(chosen)
            }
            if (plainFallback == null) plainFallback = result
        }
        if (plainFallback != null) {
            val chosen = if (plainFallback.source ==
                LyricsSource.LRCLIB ||
                plainFallback.source == LyricsSource.YOUTUBE_MUSIC
            ) {
                plainFallback
            } else {
                saveProviderResult(context, song, plainFallback)
            }
            return Result.success(chosen)
        }
        AppLog.error("Lyrics", "No lyrics found for ${song.title}")
        return Result.failure(
            IllegalStateException(
                "No lyrics found online for this song."
            )
        )
    }

    // ------------------------------------------------------------ LRCLIB

    /**
     * Fetch from LRCLIB and save attached to [song] for offline use.
     * Needs the INTERNET permission. Failure carries a user-readable
     * message (not found / no connection / instrumental).
     */
    suspend fun fetchFromLrclib(
        context: Context,
        song: Song
    ): Result<LyricsResult> = withContext(Dispatchers.IO) {
        runCatching {
            val artist = song.artist.takeUnless {
                it.isBlank() || it.equals("Unknown artist", ignoreCase = true)
            }
            val album = song.album.takeIf { it.isNotBlank() }
            val durationSeconds = (song.durationMs / 1000L).takeIf { it > 0 }

            // Exact lookup first: /api/get needs title + artist. Any
            // failure here (network, HTTP error, bad JSON, empty or
            // instrumental result) falls through to search instead of
            // giving up; a plain-only exact hit is kept as a fallback
            // while search gets a chance to find synced lyrics.
            var exact: JSONObject? = null
            var exactInstrumental = false
            if (artist != null) {
                val params = mutableListOf(
                    "track_name" to song.title,
                    "artist_name" to artist
                )
                if (album != null) params.add("album_name" to album)
                if (durationSeconds != null) {
                    params.add("duration" to durationSeconds.toString())
                }
                exact = runCatching {
                    val (code, body) = httpGet(
                        "https://lrclib.net/api/get?" + encodeParams(params)
                    )
                    if (code != 200) {
                        null
                    } else {
                        JSONObject(body).takeIf { candidate ->
                            if (candidate.optBoolean("instrumental", false)) {
                                exactInstrumental = true
                                false
                            } else {
                                hasUsableLyrics(candidate)
                            }
                        }
                    }
                }.getOrElse { error ->
                    if (error is kotlinx.coroutines.CancellationException) {
                        throw error
                    }
                    null
                }
            }
            var found: JSONObject? =
                exact?.takeIf { hasSyncedLyrics(it) }
            // Fallback: search (handles missing album/duration and
            // titles with "(Official Video)" style suffixes).
            if (found == null) {
                val searched = runCatching {
                    val params = mutableListOf(
                        "track_name" to cleanTitleForSearch(song.title)
                    )
                    if (artist != null) params.add("artist_name" to artist)
                    val (code, body) = httpGet(
                        "https://lrclib.net/api/search?" +
                            encodeParams(params)
                    )
                    if (code != 200) {
                        // Not fatal: the q/track_name variants and
                        // the lyrics.ovh fallback below still get
                        // their chance (404 here is exactly the
                        // not-found case they exist for).
                        null
                    } else {
                        pickSearchResult(JSONArray(body), song, artist)
                    }
                }.getOrElse { error ->
                    if (error is kotlinx.coroutines.CancellationException) {
                        throw error
                    }
                    // Search failing must not lose an exact hit,
                    // and must not block the fallbacks below.
                    null
                }
                found = when {
                    searched != null &&
                        (exact == null || hasSyncedLyrics(searched)) ->
                        searched
                    else -> exact ?: searched
                }
            }

            if (found == null) {
                val variants = listOf(
                    listOf(
                        "q" to listOfNotNull(
                            artist, cleanTitleForSearch(song.title)
                        ).joinToString(" ")
                    ),
                    listOf(
                        "track_name" to cleanTitleForSearch(song.title)
                    )
                )
                for (params in variants) {
                    val hit = runCatching {
                        val (code, body) = httpGet(
                            "https://lrclib.net/api/search?" +
                                encodeParams(params)
                        )
                        if (code == 200) {
                            pickSearchResult(JSONArray(body), song, artist)
                        } else {
                            null
                        }
                    }.getOrElse { error ->
                        if (error is kotlinx.coroutines.CancellationException) throw error
                        null
                    }
                    if (hit != null) {
                        found = hit
                        break
                    }
                }
            }
            val result = found ?: throw IllegalStateException(
                if (exactInstrumental) {
                    "LRCLIB marks this track as instrumental."
                } else {
                    "No lyrics found online for this song."
                }
            )
            if (result.optBoolean("instrumental", false)) {
                throw IllegalStateException(
                    "LRCLIB marks this track as instrumental."
                )
            }
            val synced = result.optString("syncedLyrics", "")
                .takeIf { it.isNotBlank() && it != "null" }
            val plain = result.optString("plainLyrics", "")
                .takeIf { it.isNotBlank() && it != "null" }
            val raw = synced ?: plain
                ?: throw IllegalStateException(
                    "No lyrics found online for this song."
                )
            val parsed = parseLyricsText(raw, LyricsSource.LRCLIB)
                ?: throw IllegalStateException(
                    "LRCLIB returned empty lyrics for this song."
                )
            ensureActive()
            // Show the lyrics even when saving failed; the UI warns
            // that they will not be there offline. A plain result
            // never downgrades saved synced lyrics (see
            // saveFetchedLyrics).
            saveFetchedLyrics(context, song, raw, parsed)
        }.fold(
            onSuccess = { Result.success(it) },
            onFailure = { error ->
                // Keep our readable messages; wrap network failures.
                when (error) {
                    is kotlinx.coroutines.CancellationException -> throw error
                    is IllegalStateException -> Result.failure(error)
                    else -> Result.failure(
                        IllegalStateException(
                            "Could not reach LRCLIB. Check your internet " +
                                "connection and try again."
                        )
                    )
                }
            }
        )
    }


    // ------------------------------------------------- provider chain
    // 0.5.77 internal auto-fallback providers. No selection UI:
    // the user just needs lyrics, wherever they come from. Each
    // returns null on any miss/failure (silent fail-through),
    // verifies the match where the response carries metadata,
    // and saves through the same on-device store as LRCLIB.

    private fun knownArtist(song: Song): String? =
        song.artist.takeUnless {
            it.isBlank() || it.equals("Unknown artist", ignoreCase = true)
        }

    /** Save a provider result as LRC/plain text in the saved store. */
    private fun saveProviderResult(
        context: Context,
        song: Song,
        result: LyricsResult
    ): LyricsResult {
        val raw = if (result.isSynced) {
            result.lines.joinToString("\n") { line ->
                val ms = line.timeMs ?: 0L
                val m = ms / 60_000L
                val s = (ms % 60_000L) / 1_000L
                val cs = (ms % 1_000L) / 10L
                String.format(
                    java.util.Locale.US,
                    "[%02d:%02d.%02d]%s", m, s, cs, line.text
                )
            }
        } else {
            result.plainText
        }
        return saveFetchedLyrics(context, song, raw, result)
    }

    /**
     * BetterLyrics: word-synced TTML, parsed down to line timing
     * (the lyrics view highlights lines). Cache misses can
     * answer 401 when the server enforces keys - that is a miss,
     * never a blocker.
     */
    private suspend fun fetchFromBetterLyrics(
        context: Context,
        song: Song
    ): LyricsResult? = withContext(Dispatchers.IO) {
        val artist = knownArtist(song) ?: return@withContext null
        val params = mutableListOf(
            "s" to cleanTitleForSearch(song.title),
            "a" to artist
        )
        if (song.album.isNotBlank()) params.add("al" to song.album)
        val durationSeconds = song.durationMs / 1000L
        if (durationSeconds > 0) {
            params.add("d" to durationSeconds.toString())
        }
        val (code, body) = httpGet(
            "https://api.betterlyrics.org/getLyrics?" +
                encodeParams(params),
            connectTimeoutMs = 8_000, readTimeoutMs = 10_000
        )
        if (code != 200) return@withContext null
        val parsed = parseTtmlLyrics(
            unwrapLyricsBody(body), LyricsSource.BETTER_LYRICS
        ) ?: return@withContext null
        ensureActive()
        parsed
    }

    /** LyricsPlus aggregator: word/line timing, shape-tolerant. */
    private suspend fun fetchFromLyricsPlus(
        context: Context,
        song: Song
    ): LyricsResult? = withContext(Dispatchers.IO) {
        val artist = knownArtist(song) ?: return@withContext null
        val params = listOf(
            "title" to cleanTitleForSearch(song.title),
            "artist" to artist
        )
        val (code, body) = httpGet(
            "https://lyricsplus.prjktla.my.id/v2/lyrics/get?" +
                encodeParams(params),
            connectTimeoutMs = 8_000, readTimeoutMs = 10_000
        )
        if (code != 200) return@withContext null
        val parsed = parseLyricsPlusBody(body)
            ?: return@withContext null
        ensureActive()
        parsed
    }

    private fun parseLyricsPlusBody(body: String): LyricsResult? {
        val trimmed = body.removePrefix("\uFEFF").trim()
        if (trimmed.startsWith("<")) {
            return parseTtmlLyrics(trimmed, LyricsSource.LYRICS_PLUS)
        }
        val root = runCatching { JSONObject(trimmed) }.getOrNull()
            ?: return parseLyricsText(trimmed, LyricsSource.LYRICS_PLUS)
        // String fields first (LRC / TTML / plain).
        for (key in listOf(
            "syncedLyrics", "ttml", "lyrics", "plainLyrics", "text"
        )) {
            val value = root.optString(key, "")
            if (value.isNotBlank() && value != "null") {
                val parsed = if (value.trimStart().startsWith("<")) {
                    parseTtmlLyrics(value, LyricsSource.LYRICS_PLUS)
                } else {
                    parseLyricsText(value, LyricsSource.LYRICS_PLUS)
                }
                if (parsed != null) return parsed
            }
        }
        // Timed line arrays under a few known key shapes.
        val arrays = listOfNotNull(
            root.optJSONArray("lyrics"),
            root.optJSONArray("lines"),
            root.optJSONObject("data")?.optJSONArray("lyrics"),
            root.optJSONObject("data")?.optJSONArray("lines")
        )
        for (array in arrays) {
            val lines = ArrayList<LyricLine>()
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val text = listOf("text", "line", "lyric")
                    .firstNotNullOfOrNull { key ->
                        item.optString(key, "")
                            .takeIf { it.isNotBlank() }
                    } ?: continue
                val timeMs = listOf(
                    "timeMs", "startMs", "time", "start", "begin"
                ).firstNotNullOfOrNull { key ->
                    if (!item.has(key)) {
                        null
                    } else {
                        val raw = item.optDouble(key, -1.0)
                        when {
                            raw < 0 -> null
                            key.endsWith("Ms") -> raw.toLong()
                            // Seconds (float) vs milliseconds.
                            raw < 10_000.0 -> (raw * 1000.0).toLong()
                            else -> raw.toLong()
                        }
                    }
                }
                lines.add(LyricLine(timeMs, text.trim()))
            }
            if (lines.any { it.text.isNotBlank() }) {
                val synced = lines.any { it.timeMs != null }
                return LyricsResult(
                    if (synced) {
                        lines.filter { it.timeMs != null }
                            .sortedBy { it.timeMs ?: 0L }
                    } else {
                        lines
                    },
                    LyricsSource.LYRICS_PLUS
                )
            }
        }
        return null
    }

    /**
     * Paxsenix (Apple Music lyrics): iTunes Search resolves the
     * song to an Apple track id (strict title/artist/duration
     * match), then the no-auth lyrics endpoint returns TTML/LRC.
     * Known slow on a cold lookup, so short timeouts and
     * skip-on-fail: lyrics must never hang on this provider.
     */
    private suspend fun fetchFromPaxsenix(
        context: Context,
        song: Song
    ): LyricsResult? = withContext(Dispatchers.IO) {
        val artist = knownArtist(song) ?: return@withContext null
        val term = "$artist ${cleanTitleForSearch(song.title)}"
        val searchParams = listOf(
            "term" to term, "entity" to "song", "limit" to "5"
        )
        val (searchCode, searchBody) = httpGet(
            "https://itunes.apple.com/search?" +
                encodeParams(searchParams),
            connectTimeoutMs = 6_000, readTimeoutMs = 8_000
        )
        if (searchCode != 200) return@withContext null
        val results = JSONObject(searchBody)
            .optJSONArray("results") ?: return@withContext null
        val wantedTitle = normalizeForMatch(song.title)
        val wantedArtist = normalizeForMatch(artist)
        var trackId: Long? = null
        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            val titleMatch = normalizedMatch(
                normalizeForMatch(item.optString("trackName", "")),
                wantedTitle
            )
            val artistMatch = normalizedMatch(
                normalizeForMatch(item.optString("artistName", "")),
                wantedArtist
            )
            if (titleMatch == 0 || artistMatch == 0) continue
            val itemDurationMs = item.optLong("trackTimeMillis", 0L)
            if (song.durationMs > 0 && itemDurationMs > 0 &&
                kotlin.math.abs(itemDurationMs - song.durationMs) >
                10_000L
            ) {
                continue
            }
            trackId = item.optLong("trackId", 0L)
                .takeIf { it > 0L }
            if (trackId != null) break
        }
        val id = trackId ?: return@withContext null
        val (code, body) = httpGet(
            "https://lyrics.paxsenix.org/apple-music/lyrics?id=$id",
            connectTimeoutMs = 6_000, readTimeoutMs = 8_000
        )
        if (code != 200) return@withContext null
        val unwrapped = unwrapLyricsBody(body)
        val parsed = if (unwrapped.trimStart().startsWith("<")) {
            parseTtmlLyrics(unwrapped, LyricsSource.PAXSENIX)
        } else {
            parseLyricsText(unwrapped, LyricsSource.PAXSENIX)
        } ?: return@withContext null
        ensureActive()
        parsed
    }

    /** Lyrics.ovh: plain text only, last resort. */
    private suspend fun fetchFromLyricsOvh(
        context: Context,
        song: Song
    ): LyricsResult? = withContext(Dispatchers.IO) {
        val artist = knownArtist(song) ?: return@withContext null
        val path = URLEncoder.encode(artist, "UTF-8")
            .replace("+", "%20") + "/" +
            URLEncoder.encode(
                cleanTitleForSearch(song.title), "UTF-8"
            ).replace("+", "%20")
        val (code, body) = httpGet(
            "https://api.lyrics.ovh/v1/" + path,
            connectTimeoutMs = 8_000, readTimeoutMs = 10_000
        )
        if (code != 200) return@withContext null
        val text = JSONObject(body).optString("lyrics", "")
            .takeIf { it.isNotBlank() } ?: return@withContext null
        val parsed = parseLyricsText(text, LyricsSource.LYRICS_OVH)
            ?: return@withContext null
        ensureActive()
        parsed
    }

    /**
     * Some providers wrap TTML/LRC in a JSON envelope (and/or a
     * BOM). Unwrap to the raw lyrics text.
     */
    private fun unwrapLyricsBody(body: String): String {
        val trimmed = body.removePrefix("\uFEFF").trim()
        if (!trimmed.startsWith("{")) return trimmed
        val root = runCatching { JSONObject(trimmed) }.getOrNull()
            ?: return trimmed
        for (key in listOf(
            "ttml", "lyrics", "syncedLyrics", "data", "text",
            "content"
        )) {
            val value = root.opt(key)
            if (value is String && value.isNotBlank()) return value
            if (value is JSONObject) {
                for (inner in listOf(
                    "ttml", "lyrics", "syncedLyrics", "text"
                )) {
                    val innerValue = value.optString(inner, "")
                    if (innerValue.isNotBlank()) return innerValue
                }
            }
        }
        return trimmed
    }

    /**
     * TTML -> line-timed lyrics. Word/syllable spans inside a
     * line are flattened to the line text; the line begin time
     * drives highlighting.
     */
    private fun parseTtmlLyrics(
        ttml: String,
        source: LyricsSource
    ): LyricsResult? {
        val paragraph = Regex(
            """<p\b([^>]*)>(.*?)</p>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        val beginAttr = Regex(
            """begin\s*=\s*"([^"]+)"""", RegexOption.IGNORE_CASE
        )
        val lines = ArrayList<LyricLine>()
        for (match in paragraph.findAll(ttml)) {
            val begin = beginAttr.find(match.groupValues[1])
                ?.groupValues?.getOrNull(1)
                ?: beginAttr.find(match.groupValues[2])
                    ?.groupValues?.getOrNull(1)
                ?: continue
            val timeMs = parseTtmlTimeMs(begin) ?: continue
            val text = unescapeXml(
                match.groupValues[2]
                    .replace(Regex("""<br\s*/?>"""), " ")
                    .replace(Regex("""<[^>]+>"""), "")
            ).replace(Regex("""\s+"""), " ").trim()
            if (text.isNotBlank()) lines.add(LyricLine(timeMs, text))
        }
        if (lines.isEmpty()) return null
        return LyricsResult(
            lines.sortedBy { it.timeMs ?: 0L }, source
        )
    }

    /** TTML clock: hh:mm:ss.fff, mm:ss.fff, ss.fff, 12.3s, 1m2.5s. */
    private fun parseTtmlTimeMs(value: String): Long? {
        val v = value.trim()
        Regex("""^(?:(\d+)m)?([\d.]+)s$""").matchEntire(v)?.let { m ->
            val minutes = m.groupValues[1].toLongOrNull() ?: 0L
            val seconds = m.groupValues[2].toDoubleOrNull()
                ?: return null
            return minutes * 60_000L + (seconds * 1000.0).toLong()
        }
        val parts = v.split(":")
        if (parts.size !in 1..3) return null
        var totalMs = 0L
        for ((index, part) in parts.withIndex()) {
            val isLast = index == parts.lastIndex
            val number = part.toDoubleOrNull() ?: return null
            totalMs += when {
                isLast -> (number * 1000.0).toLong()
                parts.size - index == 3 ->
                    (number * 3_600_000.0).toLong()
                else -> (number * 60_000.0).toLong()
            }
        }
        return totalMs
    }

    private fun unescapeXml(text: String): String = text
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace(Regex("""&#(\d+);""")) { m ->
            m.groupValues[1].toIntOrNull()
                ?.let { it.toChar().toString() } ?: ""
        }
        .replace("&amp;", "&")

    private fun lyricsField(item: JSONObject, key: String): Boolean =
        item.optString(key, "").let { it.isNotBlank() && it != "null" }

    private fun hasSyncedLyrics(item: JSONObject): Boolean =
        lyricsField(item, "syncedLyrics")

    private fun hasUsableLyrics(item: JSONObject): Boolean =
        hasSyncedLyrics(item) || lyricsField(item, "plainLyrics")

    /**
     * Normalize a title/artist for matching: drop "(Official Video)"
     * style suffixes and featuring credits, strip accents, lowercase,
     * and collapse all punctuation to single spaces. Unicode letters
     * are kept, so non-English titles still match.
     */
    private fun normalizeForMatch(value: String): String =
        Normalizer.normalize(
            cleanTitleForSearch(value), Normalizer.Form.NFD
        )
            .replace(Regex("\\p{Mn}+"), "")
            .lowercase()
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")

    /**
     * 2 = normalized exact match, 1 = one contains the other as whole
     * words (e.g. "the beatles" vs "beatles"), 0 = no match. Very
     * short strings only match exactly, so "go" never matches inside
     * an unrelated longer title.
     */
    private fun normalizedMatch(a: String, b: String): Int = when {
        a.isEmpty() || b.isEmpty() -> 0
        a == b -> 2
        minOf(a.length, b.length) >= 3 &&
            (" $a ".contains(" $b ") || " $b ".contains(" $a ")) -> 1
        else -> 0
    }

    /**
     * Pick a search result only when it is really this song: the
     * normalized title must match exactly or by containment, and
     * when the artist is known the artist must match too, unless
     * the title is exact and the total score is very high (synced
     * lyrics and a near-identical duration). With an unknown
     * artist the title alone is weak evidence, so when both
     * durations are known they must agree within 10 seconds.
     * Anything else returns null rather than saving another
     * song's lyrics.
     */
    private fun pickSearchResult(
        results: JSONArray,
        song: Song,
        artist: String?
    ): JSONObject? {
        var best: JSONObject? = null
        var bestScore = Int.MIN_VALUE
        val durationSeconds = song.durationMs / 1000L
        val wantedTitle = normalizeForMatch(song.title)
        val wantedArtist = artist?.let { normalizeForMatch(it) }
            ?.takeIf { it.isNotEmpty() }
        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            if (item.optBoolean("instrumental", false)) continue
            val hasSynced = hasSyncedLyrics(item)
            if (!hasSynced && !lyricsField(item, "plainLyrics")) continue
            val titleMatch = normalizedMatch(
                normalizeForMatch(item.optString("trackName", "")),
                wantedTitle
            )
            if (titleMatch == 0) continue
            var score = if (hasSynced) 20 else 0
            score += if (titleMatch == 2) 50 else 30
            var artistMatches = false
            if (wantedArtist != null) {
                val artistMatch = normalizedMatch(
                    normalizeForMatch(item.optString("artistName", "")),
                    wantedArtist
                )
                artistMatches = artistMatch > 0
                score += when (artistMatch) {
                    2 -> 40
                    1 -> 25
                    else -> 0
                }
            }
            val itemDuration = item.optLong("duration", 0L)
            if (durationSeconds > 0 && itemDuration > 0) {
                val diff = kotlin.math.abs(itemDuration - durationSeconds)
                // Unknown artist: title match alone must not save a
                // different song with the same title, so a duration
                // disagreement over 10 s rejects the candidate.
                if (wantedArtist == null && diff > 10) continue
                score += when {
                    diff == 0L -> 40
                    diff <= 2 -> 30
                    diff <= 5 -> 20
                    diff <= 10 -> 10
                    diff > 30 -> -30
                    else -> 0
                }
            }
            if (wantedArtist != null && !artistMatches &&
                !(titleMatch == 2 && score >= 90)
            ) {
                continue
            }
            if (score > bestScore) {
                bestScore = score
                best = item
            }
        }
        // A barely-positive score (e.g. contained title but a wildly
        // different duration) is not trustworthy enough to save.
        return if (bestScore > 0) best else null
    }

    private fun cleanTitleForSearch(title: String): String {
        var cleaned = title.replace('_', ' ')
        val dash = cleaned.indexOf(" - ")
        if (dash > 0 && cleaned.length - dash > 6) {
            // "Artist - Title" filenames: drop the prefix. But
            // "Song - Nightcore Version" is a suffix, not an
            // artist: keep the whole title then.
            val suffix = cleaned.substring(dash + 3).lowercase()
            val versionWords = listOf(
                "nightcore", "remix", "cover", "live", "acoustic",
                "instrumental", "sped", "slowed", "reverb",
                "version", "edit", "mix", "remaster"
            )
            if (versionWords.none { suffix.contains(it) }) {
                cleaned = cleaned.substring(dash + 3)
            }
        }
        cleaned = cleaned
            .replace(Regex("""[\(\[][^\)\]]*[\)\]]"""), " ")
            .replace(
                Regex(
                    "(?i)\\b(official|audio|video|lyrics?|mv|hd|4k|" +
                        "full song|visualizer|remaster(ed)?)\\b"
                ), " "
            )
            .replace(Regex("""(?i)\s+(feat\.?|ft\.?)\s+.*$"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '-', '|')
        if (cleaned.isBlank()) cleaned = title.trim()
        return cleaned
    }

    private fun encodeParams(params: List<Pair<String, String>>): String =
        params.joinToString("&") { (key, value) ->
            key + "=" + URLEncoder.encode(value, "UTF-8").replace("+", "%20")
        }

    /** Read at most [max] bytes (InputStream.readNBytes is API 33+). */
    private fun java.io.InputStream.readNBytesCompat(max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var remaining = max
        while (remaining > 0) {
            val read = read(buffer, 0, minOf(buffer.size, remaining))
            if (read < 0) break
            out.write(buffer, 0, read)
            remaining -= read
        }
        return out.toByteArray()
    }

    private fun httpGet(
        url: String,
        connectTimeoutMs: Int = 10_000,
        readTimeoutMs: Int = 15_000
    ): Pair<Int, String> {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = connectTimeoutMs
            connection.readTimeout = readTimeoutMs
            connection.requestMethod = "GET"
            connection.setRequestProperty(
                "User-Agent", "Hibiki Android music player"
            )
            connection.setRequestProperty("Accept", "application/json")
            val code = connection.responseCode
            val stream = if (code in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }
            val body = stream?.use {
                String(it.readNBytesCompat(4_000_000), Charsets.UTF_8)
            } ?: ""
            return code to body
        } finally {
            connection.disconnect()
        }
    }
}
