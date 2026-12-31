package com.dparadox.hibiki.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Backup metadata shown before an import overwrites anything. */
data class BackupInfo(
    val includesLogin: Boolean,
    val encrypted: Boolean,
    val appVersion: String,
    val createdAtMs: Long,
    val formatVersion: Int
)

class BackupException(message: String) : Exception(message)

/** A validated, decrypted backup ready to restore. */
class ParsedBackup internal constructor(
    val info: BackupInfo,
    internal val root: JSONObject
)

/**
 * Settings backup export / import (0.5.77), two types:
 *
 * 1. With login details: settings, stats, history, playlists
 *    AND the YouTube Music session cookies. The whole file is
 *    encrypted with a user password (AES-256-GCM, key from
 *    PBKDF2-HmacSHA256, 210k iterations, random salt + IV).
 *    Cookies never appear in plain text in the file or in logs.
 *    Whoever has the file + password has account access, so
 *    the UI warns about that before exporting.
 * 2. Without login: the same data minus the session. Plain
 *    JSON, and the auth store is never read for it. Restoring
 *    it signs the current session out, so a fresh sign-in is
 *    required afterwards.
 *
 * Import validates the file first (magic, format version,
 * whitelisted stores/keys, size caps), the UI confirms the
 * overwrite, and restore rolls back to the pre-import state
 * if any store fails to write.
 */
object HibikiBackup {

    private const val MAGIC = "HIBIKI_BACKUP"
    private const val FORMAT_VERSION = 1
    private const val AUTH_PREFS = "hibiki_online_auth"
    private const val PBKDF2_ITERATIONS = 210_000
    private const val MAX_BACKUP_BYTES = 64 * 1024 * 1024
    private const val MAX_LYRICS_FILES = 2_000
    private const val MAX_LYRICS_BYTES = 32 * 1024 * 1024

    /** Stores carried by both backup types. */
    private val DATA_PREFS = listOf(
        "hibiki_prefs",          // settings, playlists, favourites,
                                 // recents, EQ, companion, theme
        "hibiki_stats",          // listening stats / history
        "hibiki_online_likes",
        "hibiki_like_counts",   // persisted like/dislike counts
        "hibiki_online_subs",
        "hibiki_online_tracks",  // online track metadata registry
        "hibiki_downloads"       // download metadata (files stay
                                 // in Download/Hibiki on the device)
    )

    /**
     * Keys never exported: the live queue can hold signed,
     * expiring stream URLs, and sleep timers are momentary.
     */
    private fun excludedKey(key: String): Boolean =
        key.startsWith("queue_") || key.startsWith("sleep_")

    // ------------------------------------------------------------ export

    fun export(
        context: Context,
        includeLogin: Boolean,
        password: String?
    ): ByteArray {
        if (includeLogin) {
            require(!password.isNullOrEmpty()) {
                "A password is required for a backup with login details."
            }
        }
        val root = JSONObject()
        root.put("magic", MAGIC)
        root.put("formatVersion", FORMAT_VERSION)
        root.put("appVersion", appVersion(context))
        root.put("createdAtMs", System.currentTimeMillis())
        root.put("includesLogin", includeLogin)

        val prefsJson = JSONObject()
        val stores = if (includeLogin) {
            DATA_PREFS + AUTH_PREFS
        } else {
            DATA_PREFS
        }
        for (name in stores) {
            prefsJson.put(name, prefsToJson(context, name))
        }
        root.put("prefs", prefsJson)
        root.put("lyrics", lyricsToJson(context))

        val plain = root.toString().toByteArray(Charsets.UTF_8)
        if (!includeLogin) return plain
        return encryptEnvelope(root, plain, password!!)
    }

    private fun appVersion(context: Context): String = try {
        context.packageManager
            .getPackageInfo(context.packageName, 0).versionName ?: ""
    } catch (e: Exception) {
        ""
    }

    private fun prefsToJson(context: Context, name: String): JSONObject {
        val prefs = context.getSharedPreferences(
            name, Context.MODE_PRIVATE
        )
        val out = JSONObject()
        for ((key, value) in prefs.all) {
            if (excludedKey(key)) continue
            val entry = JSONObject()
            when (value) {
                is String -> {
                    entry.put("t", "s"); entry.put("v", value)
                }
                is Int -> {
                    entry.put("t", "i"); entry.put("v", value)
                }
                is Long -> {
                    entry.put("t", "l"); entry.put("v", value)
                }
                is Float -> {
                    entry.put("t", "f")
                    entry.put("v", value.toDouble())
                }
                is Boolean -> {
                    entry.put("t", "b"); entry.put("v", value)
                }
                is Set<*> -> {
                    entry.put("t", "ss")
                    entry.put(
                        "v",
                        JSONArray(value.map { it.toString() })
                    )
                }
                else -> continue
            }
            out.put(key, entry)
        }
        return out
    }

    private fun lyricsToJson(context: Context): JSONObject {
        val out = JSONObject()
        val dir = File(context.filesDir, "lyrics")
        val files = dir.listFiles()?.filter { it.isFile }
            ?: return out
        var total = 0L
        for (file in files.take(MAX_LYRICS_FILES)) {
            total += file.length()
            if (total > MAX_LYRICS_BYTES) break
            val bytes = try {
                file.readBytes()
            } catch (e: Exception) {
                continue
            }
            out.put(
                file.name,
                Base64.encodeToString(bytes, Base64.NO_WRAP)
            )
        }
        return out
    }

    private fun encryptEnvelope(
        root: JSONObject,
        plain: ByteArray,
        password: String
    ): ByteArray {
        val random = SecureRandom()
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val key = deriveKey(password, salt, PBKDF2_ITERATIONS)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(key, "AES"),
            GCMParameterSpec(128, iv)
        )
        cipher.updateAAD(aad())
        val ciphertext = cipher.doFinal(plain)
        val envelope = JSONObject()
        envelope.put("magic", MAGIC)
        envelope.put("formatVersion", FORMAT_VERSION)
        envelope.put("appVersion", root.optString("appVersion"))
        envelope.put("createdAtMs", root.optLong("createdAtMs"))
        envelope.put("includesLogin", true)
        envelope.put("encrypted", true)
        envelope.put("kdf", "PBKDF2WithHmacSHA256")
        envelope.put("iterations", PBKDF2_ITERATIONS)
        envelope.put(
            "salt", Base64.encodeToString(salt, Base64.NO_WRAP)
        )
        envelope.put(
            "iv", Base64.encodeToString(iv, Base64.NO_WRAP)
        )
        envelope.put(
            "ciphertext",
            Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        )
        return envelope.toString().toByteArray(Charsets.UTF_8)
    }

    private fun aad(): ByteArray =
        "$MAGIC:$FORMAT_VERSION".toByteArray(Charsets.UTF_8)

    private fun deriveKey(
        password: String,
        salt: ByteArray,
        iterations: Int
    ): ByteArray {
        val spec = PBEKeySpec(
            password.toCharArray(), salt, iterations, 256
        )
        return SecretKeyFactory
            .getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(spec).encoded
    }

    // ------------------------------------------------------------ import

    /** Read only the header: what kind of backup is this? */
    fun inspect(bytes: ByteArray): BackupInfo {
        val root = parseEnvelope(bytes)
        return infoOf(root)
    }

    /**
     * Validate (and decrypt when needed) a backup file.
     * Throws [BackupException] with a user-readable reason.
     * Nothing is written here.
     */
    fun parse(bytes: ByteArray, password: String?): ParsedBackup {
        val envelope = parseEnvelope(bytes)
        val info = infoOf(envelope)
        val root = if (info.encrypted) {
            if (password.isNullOrEmpty()) {
                throw BackupException(
                    "This backup is encrypted. Enter its password."
                )
            }
            decryptEnvelope(envelope, password)
        } else {
            envelope
        }
        validate(root, info)
        return ParsedBackup(info, root)
    }

    private fun parseEnvelope(bytes: ByteArray): JSONObject {
        if (bytes.isEmpty() || bytes.size > MAX_BACKUP_BYTES) {
            throw BackupException("That file is not a Hibiki backup.")
        }
        val text = try {
            String(bytes, Charsets.UTF_8)
        } catch (e: Exception) {
            throw BackupException("That file is not a Hibiki backup.")
        }
        val root = try {
            JSONObject(text.removePrefix("\uFEFF").trim())
        } catch (e: Exception) {
            throw BackupException("That file is not a Hibiki backup.")
        }
        if (root.optString("magic") != MAGIC) {
            throw BackupException("That file is not a Hibiki backup.")
        }
        val format = root.optInt("formatVersion", -1)
        if (format > FORMAT_VERSION) {
            throw BackupException(
                "This backup was made by a newer Hibiki " +
                    "(format $format). Update Hibiki first."
            )
        }
        if (format < 1) {
            throw BackupException("That backup file is damaged.")
        }
        return root
    }

    private fun infoOf(root: JSONObject): BackupInfo = BackupInfo(
        includesLogin = root.optBoolean("includesLogin", false),
        encrypted = root.optBoolean("encrypted", false),
        appVersion = root.optString("appVersion", ""),
        createdAtMs = root.optLong("createdAtMs", 0L),
        formatVersion = root.optInt("formatVersion", 0)
    )

    private fun decryptEnvelope(
        envelope: JSONObject,
        password: String
    ): JSONObject {
        val salt = decodeBase64(envelope.optString("salt"))
        val iv = decodeBase64(envelope.optString("iv"))
        val ciphertext = decodeBase64(
            envelope.optString("ciphertext")
        )
        val iterations = envelope.optInt(
            "iterations", PBKDF2_ITERATIONS
        )
        if (salt.isEmpty() || iv.isEmpty() ||
            ciphertext.isEmpty() || iterations !in 50_000..2_000_000
        ) {
            throw BackupException("That backup file is damaged.")
        }
        val plain = try {
            val key = deriveKey(password, salt, iterations)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(key, "AES"),
                GCMParameterSpec(128, iv)
            )
            cipher.updateAAD(aad())
            cipher.doFinal(ciphertext)
        } catch (e: Exception) {
            // Wrong password and tampered file look the same
            // under GCM; say so without leaking anything.
            throw BackupException(
                "Wrong password, or the backup file is damaged."
            )
        }
        val root = try {
            JSONObject(String(plain, Charsets.UTF_8))
        } catch (e: Exception) {
            throw BackupException("That backup file is damaged.")
        }
        if (root.optString("magic") != MAGIC ||
            !root.optBoolean("includesLogin", false)
        ) {
            throw BackupException("That backup file is damaged.")
        }
        return root
    }

    private fun decodeBase64(value: String): ByteArray = try {
        if (value.isBlank()) {
            ByteArray(0)
        } else {
            Base64.decode(value, Base64.NO_WRAP)
        }
    } catch (e: Exception) {
        ByteArray(0)
    }

    private fun validate(root: JSONObject, info: BackupInfo) {
        val prefs = root.optJSONObject("prefs")
            ?: throw BackupException("That backup file is damaged.")
        val allowed = if (info.includesLogin) {
            (DATA_PREFS + AUTH_PREFS).toSet()
        } else {
            DATA_PREFS.toSet()
        }
        // A no-login backup must never smuggle a session in,
        // and a login backup must arrive encrypted.
        if (info.includesLogin && !info.encrypted) {
            throw BackupException(
                "A backup with login details must be encrypted."
            )
        }
        if (!info.includesLogin && prefs.has(AUTH_PREFS)) {
            throw BackupException("That backup file is damaged.")
        }
        val names = prefs.keys()
        while (names.hasNext()) {
            val name = names.next()
            if (name !in allowed) {
                throw BackupException(
                    "That backup file is damaged."
                )
            }
            val store = prefs.optJSONObject(name)
                ?: throw BackupException(
                    "That backup file is damaged."
                )
            val keys = store.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val entry = store.optJSONObject(key)
                    ?: throw BackupException(
                        "That backup file is damaged."
                    )
                val type = entry.optString("t")
                if (type !in setOf("s", "i", "l", "f", "b", "ss") ||
                    !entry.has("v") || entry.isNull("v") ||
                    (type == "ss" && entry.optJSONArray("v") == null) ||
                    (type == "s" && entry.opt("v") !is String) ||
                    (type == "b" && entry.opt("v") !is Boolean) ||
                    (type in setOf("i", "l", "f") &&
                        entry.opt("v") !is Number)
                ) {
                    throw BackupException(
                        "That backup file is damaged."
                    )
                }
            }
        }
        val lyrics = root.optJSONObject("lyrics")
        if (lyrics != null) {
            if (lyrics.length() > MAX_LYRICS_FILES) {
                throw BackupException(
                    "That backup file is damaged."
                )
            }
            val names2 = lyrics.keys()
            var total = 0L
            while (names2.hasNext()) {
                val name = names2.next()
                if (name.isBlank() || name.contains("/") ||
                    name.contains("\\") || name.contains("..")
                ) {
                    throw BackupException(
                        "That backup file is damaged."
                    )
                }
                // Strict base64: a corrupt entry must fail
                // validation here, not restore as an empty file.
                val decoded = try {
                    Base64.decode(
                        lyrics.optString(name), Base64.NO_WRAP
                    )
                } catch (e: Exception) {
                    throw BackupException(
                        "That backup file is damaged."
                    )
                }
                total += decoded.size
                if (total > MAX_LYRICS_BYTES) {
                    throw BackupException(
                        "That backup file is damaged."
                    )
                }
            }
        }
    }

    /**
     * Restore a validated backup. Current stores are snapshotted
     * first; if any write fails, everything rolls back.
     * A no-login restore clears the current session (fresh
     * sign-in required), a login restore installs the backed-up
     * session.
     */
    fun restore(context: Context, backup: ParsedBackup) {
        val appContext = context.applicationContext
        val prefsJson = backup.root.getJSONObject("prefs")
        val stores = DATA_PREFS + AUTH_PREFS

        // Snapshot for rollback.
        val snapshot = HashMap<String, Map<String, Any?>>()
        for (name in stores) {
            snapshot[name] = HashMap(
                appContext.getSharedPreferences(
                    name, Context.MODE_PRIVATE
                ).all
            )
        }

        try {
            for (name in DATA_PREFS) {
                val storeJson = prefsJson.optJSONObject(name)
                    ?: JSONObject()
                if (!writeStore(appContext, name, storeJson)) {
                    throw BackupException(
                        "Restore failed while writing $name."
                    )
                }
            }
            if (backup.info.includesLogin) {
                val authJson = prefsJson.optJSONObject(AUTH_PREFS)
                    ?: JSONObject()
                if (!writeStore(appContext, AUTH_PREFS, authJson)) {
                    throw BackupException(
                        "Restore failed while writing the login."
                    )
                }
            } else {
                // No-login backup: fresh sign-in required.
                if (!appContext.getSharedPreferences(
                        AUTH_PREFS, Context.MODE_PRIVATE
                    ).edit().clear().commit()
                ) {
                    throw BackupException(
                        "Restore failed while clearing the login."
                    )
                }
            }
            restoreLyrics(appContext, backup.root)
        } catch (e: Exception) {
            // Roll every store back to the pre-import state.
            for (name in stores) {
                writeRawStore(appContext, name, snapshot[name])
            }
            reloadStores(appContext)
            if (e is BackupException) throw e
            throw BackupException(
                "Restore failed. Your previous data was kept."
            )
        }
        reloadStores(appContext)
        AppLog.info(
            "Backup",
            "Restored backup (login included: " +
                "${backup.info.includesLogin})"
        )
    }

    private fun writeStore(
        context: Context,
        name: String,
        storeJson: JSONObject
    ): Boolean {
        val editor = context.getSharedPreferences(
            name, Context.MODE_PRIVATE
        ).edit().clear()
        val keys = storeJson.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            if (excludedKey(key)) continue
            val entry = storeJson.optJSONObject(key) ?: continue
            when (entry.optString("t")) {
                "s" -> editor.putString(key, entry.optString("v"))
                "i" -> editor.putInt(key, entry.optInt("v"))
                "l" -> editor.putLong(key, entry.optLong("v"))
                "f" -> editor.putFloat(
                    key, entry.optDouble("v").toFloat()
                )
                "b" -> editor.putBoolean(key, entry.optBoolean("v"))
                "ss" -> {
                    val array = entry.optJSONArray("v")
                    val set = HashSet<String>()
                    if (array != null) {
                        for (i in 0 until array.length()) {
                            set.add(array.optString(i))
                        }
                    }
                    editor.putStringSet(key, set)
                }
            }
        }
        return editor.commit()
    }

    private fun writeRawStore(
        context: Context,
        name: String,
        values: Map<String, Any?>?
    ) {
        val editor = context.getSharedPreferences(
            name, Context.MODE_PRIVATE
        ).edit().clear()
        if (values != null) {
            for ((key, value) in values) {
                when (value) {
                    is String -> editor.putString(key, value)
                    is Int -> editor.putInt(key, value)
                    is Long -> editor.putLong(key, value)
                    is Float -> editor.putFloat(key, value)
                    is Boolean -> editor.putBoolean(key, value)
                    is Set<*> -> editor.putStringSet(
                        key, value.map { it.toString() }.toSet()
                    )
                }
            }
        }
        editor.commit()
    }

    /**
     * Replace saved lyrics via a staging folder: the old folder
     * is only removed once the new one is fully written.
     */
    private fun restoreLyrics(context: Context, root: JSONObject) {
        val lyrics = root.optJSONObject("lyrics") ?: return
        val staging = File(context.filesDir, "lyrics_import_tmp")
        val old = File(context.filesDir, "lyrics_old_tmp")
        val target = File(context.filesDir, "lyrics")
        staging.deleteRecursively()
        old.deleteRecursively()
        if (!staging.mkdirs()) {
            throw BackupException("Restore failed while writing lyrics.")
        }
        try {
            val names = lyrics.keys()
            while (names.hasNext()) {
                val name = names.next()
                val bytes = decodeBase64(lyrics.optString(name))
                File(staging, name).writeBytes(bytes)
            }
        } catch (e: Exception) {
            staging.deleteRecursively()
            throw BackupException("Restore failed while writing lyrics.")
        }
        if (target.exists() && !target.renameTo(old)) {
            staging.deleteRecursively()
            throw BackupException("Restore failed while writing lyrics.")
        }
        if (!staging.renameTo(target)) {
            // Put the old lyrics back.
            if (old.exists()) old.renameTo(target)
            staging.deleteRecursively()
            throw BackupException("Restore failed while writing lyrics.")
        }
        old.deleteRecursively()
        LyricsRepository.invalidateLocalCache()
    }

    /** Re-read every in-memory store from the restored prefs. */
    private fun reloadStores(context: Context) {
        OnlineAuthStore.init(context)
        OnlineLikesStore.init(context)
        LikeCountsStore.init(context)
        OnlineSubscriptionsStore.init(context)
        OnlineTrackRegistry.init(context)
        OnlineHomeCache.invalidate()
        OnlineLibraryCache.invalidate()
        DownloadsStore.init(context)
        StatsStore.reload(context)
        CompanionStore.reload(context)
        WaifuThemeStore.reload(context)
        VisualizerSettingsStore.reload(context)
        ThemeSettingsStore.reload(context)
        LibrarySettingsStore.reload(context)
        PlaylistStore.reload(context)
        // Restored EQ must go live at once (0.5.78): without
        // this the old in-memory EQ kept playing and the next
        // EQ edit overwrote the restored preset.
        com.dparadox.hibiki.audio.EqualizerManager.reload(context)
    }
}
