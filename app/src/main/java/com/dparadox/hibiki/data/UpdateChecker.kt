package com.dparadox.hibiki.data

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.dparadox.hibiki.MainActivity
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * GitHub release update check (like VaultX). This build is the base:
 * every newer release published on the public repo is offered to the
 * user. Manual check from Settings, plus an automatic check every
 * 3 hours (inexact alarm, survives reboot) when the toggle is on.
 * "Update now" opens the release page in the browser; "Remind later"
 * snoozes the notification for 3 hours. No APK is downloaded or
 * installed by the app itself.
 */
object UpdateChecker {
    const val RELEASES_URL = "https://github.com/paradox1905006/Hibiki/releases"
    private const val API_URL =
        "https://api.github.com/repos/paradox1905006/Hibiki/releases/latest"
    // Fallback that does not use the GitHub API at all: this URL
    // redirects to .../releases/tag/<tag>. The unauthenticated API
    // is rate-limited per IP (60/hour) and api.github.com can be
    // blocked/throttled on some networks, which made every check
    // fail with "Could not check" even though the release existed
    // (user report 2026-12-31, old and new build, same network).
    private const val LATEST_REDIRECT_URL =
        "https://github.com/paradox1905006/Hibiki/releases/latest"
    private const val PREFS = "hibiki_updates"
    private const val KEY_AUTO = "auto_check"
    private const val KEY_LAST_CHECK = "last_check_ms"
    private const val KEY_REMIND_AFTER = "remind_after_ms"
    private const val KEY_NOTIFIED_TAG = "notified_tag"
    const val INTERVAL_MS = 3L * 60 * 60 * 1000
    private const val CHANNEL_ID = "hibiki_updates"
    private const val NOTIFICATION_ID = 7701
    const val ACTION_CHECK = "com.dparadox.hibiki.action.UPDATE_CHECK"
    const val ACTION_REMIND_LATER = "com.dparadox.hibiki.action.UPDATE_REMIND_LATER"

    data class UpdateInfo(val tag: String, val url: String)

    sealed class Result {
        data class Available(val info: UpdateInfo) : Result()
        object UpToDate : Result()
        data class Failed(val message: String) : Result()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun autoCheckEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO, true)

    fun setAutoCheckEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO, enabled).apply()
        if (enabled) schedule(context) else cancel(context)
    }

    fun lastCheckMs(context: Context): Long =
        prefs(context).getLong(KEY_LAST_CHECK, 0L)

    fun currentVersion(context: Context): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0)
            .versionName ?: "0"
    } catch (e: Exception) {
        "0"
    }

    /** Compare dotted versions; a leading v and any suffix are ignored. */
    fun isNewer(latest: String, current: String): Boolean {
        fun parts(v: String) = v.trim().removePrefix("v").removePrefix("V")
            .split(".", "-", "_")
            .map { it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        val a = parts(latest)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** Blocking network call; always run off the main thread. */
    fun check(context: Context): Result {
        val api = checkViaApi(context)
        if (api !is Result.Failed) return api
        AppLog.error("Updates", "GitHub API check failed: ${api.message}")
        val redirect = checkViaRedirect(context)
        if (redirect !is Result.Failed) return redirect
        AppLog.error(
            "Updates",
            "Release redirect check failed: ${redirect.message}"
        )
        return Result.Failed(
            "GitHub API: ${api.message}; release page: ${redirect.message}"
        )
    }

    private fun finish(context: Context, tag: String, url: String): Result {
        prefs(context).edit()
            .putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
        val current = currentVersion(context)
        return if (tag.isNotBlank() && isNewer(tag, current)) {
            AppLog.success("Updates", "Update available: $tag (current $current)")
            Result.Available(UpdateInfo(tag, url))
        } else {
            AppLog.info("Updates", "Up to date: latest $tag, current $current")
            Result.UpToDate
        }
    }

    private fun checkViaApi(context: Context): Result {
        return try {
            val connection = URL(API_URL).openConnection() as HttpURLConnection
            connection.connectTimeout = 15000
            connection.readTimeout = 15000
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            connection.setRequestProperty("User-Agent", "Hibiki-Android")
            val code = connection.responseCode
            if (code != 200) {
                connection.disconnect()
                return Result.Failed("GitHub returned $code")
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            connection.disconnect()
            val json = JSONObject(body)
            if (json.optBoolean("draft") || json.optBoolean("prerelease")) {
                prefs(context).edit()
                    .putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
                return Result.UpToDate
            }
            val tag = json.optString("tag_name").trim()
            val url = json.optString("html_url").trim()
                .ifBlank { RELEASES_URL }
            if (tag.isBlank()) return Result.Failed("No release tag in answer")
            finish(context, tag, url)
        } catch (e: Exception) {
            Result.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    /** Parse the tag out of the /releases/latest redirect target. */
    private fun checkViaRedirect(context: Context): Result {
        return try {
            val connection =
                URL(LATEST_REDIRECT_URL).openConnection() as HttpURLConnection
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15000
            connection.readTimeout = 15000
            connection.setRequestProperty("User-Agent", "Hibiki-Android")
            val code = connection.responseCode
            val location = connection.getHeaderField("Location").orEmpty()
            connection.disconnect()
            val tag = location.substringAfter("/releases/tag/", "")
                .substringBefore('?').substringBefore('#')
                .trim().trim('/')
                .let { java.net.URLDecoder.decode(it, "UTF-8") }
            if ((code == 301 || code == 302 || code == 307 || code == 308) &&
                tag.isNotBlank()
            ) {
                finish(context, tag, location)
            } else {
                Result.Failed("GitHub returned $code")
            }
        } catch (e: Exception) {
            Result.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    fun remindLater(context: Context) {
        prefs(context).edit()
            .putLong(KEY_REMIND_AFTER, System.currentTimeMillis() + INTERVAL_MS)
            .apply()
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
            as NotificationManager
        manager.cancel(NOTIFICATION_ID)
    }

    fun openReleases(context: Context, url: String = RELEASES_URL) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            // No browser installed; nothing else sensible to do.
        }
    }

    /**
     * Automatic path: check in the background and notify once per new
     * tag (respecting a Remind later snooze). Safe to call often; it
     * does nothing when auto-check is off or a check ran recently.
     */
    fun checkInBackground(context: Context, force: Boolean = false) {
        if (!autoCheckEnabled(context)) return
        val now = System.currentTimeMillis()
        if (!force && now - lastCheckMs(context) < INTERVAL_MS) return
        Thread {
            val result = check(context)
            if (result is Result.Available) {
                val p = prefs(context)
                val snoozed = now < p.getLong(KEY_REMIND_AFTER, 0L)
                if (!snoozed) {
                    notifyUpdate(context, result.info)
                    p.edit().putString(KEY_NOTIFIED_TAG, result.info.tag).apply()
                }
            }
        }.start()
    }

    fun notifyUpdate(context: Context, info: UpdateInfo) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
            as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID, "App updates",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "New Hibiki version available on GitHub"
                }
            )
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            PendingIntent.FLAG_IMMUTABLE
        val updateIntent = PendingIntent.getActivity(
            context, 1,
            Intent(Intent.ACTION_VIEW, Uri.parse(info.url)),
            flags
        )
        val remindIntent = PendingIntent.getBroadcast(
            context, 2,
            Intent(context, UpdateReceiver::class.java)
                .setAction(ACTION_REMIND_LATER),
            flags
        )
        val openIntent = PendingIntent.getActivity(
            context, 3,
            Intent(context, MainActivity::class.java),
            flags
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("New Hibiki version available")
            .setContentText(
                "${info.tag} is out. You are on ${currentVersion(context)}."
            )
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "Hibiki ${info.tag} is available on GitHub. " +
                        "Tap Update now to open the release page in your browser."
                )
            )
            .setContentIntent(openIntent)
            .addAction(0, "Update now", updateIntent)
            .addAction(0, "Remind later", remindIntent)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            // Notification permission not granted; Settings check still works.
        }
    }

    private fun alarmPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, UpdateReceiver::class.java)
            .setAction(ACTION_CHECK)
        return PendingIntent.getBroadcast(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Inexact repeating alarm every 3 hours; no exact-alarm permission. */
    fun schedule(context: Context) {
        if (!autoCheckEnabled(context)) return
        val alarm = context.getSystemService(Context.ALARM_SERVICE)
            as AlarmManager
        alarm.setInexactRepeating(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            SystemClock.elapsedRealtime() + INTERVAL_MS,
            INTERVAL_MS,
            alarmPendingIntent(context)
        )
    }

    fun cancel(context: Context) {
        val alarm = context.getSystemService(Context.ALARM_SERVICE)
            as AlarmManager
        alarm.cancel(alarmPendingIntent(context))
    }
}

/** Alarm, boot and Remind-later entry points for [UpdateChecker]. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            UpdateChecker.ACTION_REMIND_LATER ->
                UpdateChecker.remindLater(context)
            Intent.ACTION_BOOT_COMPLETED -> {
                UpdateChecker.schedule(context)
                UpdateChecker.checkInBackground(context)
            }
            else -> UpdateChecker.checkInBackground(context, force = true)
        }
    }
}
