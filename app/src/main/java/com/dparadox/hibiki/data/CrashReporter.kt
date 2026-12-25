// Hibiki — GPL-3.0. Crash report: save the crash, show it next launch.
//
// When the app dies on an uncaught exception, the reason used to die
// with it — the user could only say "it crashed". A global uncaught
// exception handler (installed in HibikiApp.onCreate, before anything
// else runs) writes a report to app-private storage BEFORE chaining
// to the previous handler, so the process still dies exactly as
// before — only now the next launch can show the exact crash reason
// with a one-tap Copy. The report holds: time, app version, device,
// thread, what was playing (PlaybackService updates [playingInfo] on
// every track change, so background-playback crashes are covered
// too), and the full stack trace with causes. No cookies, tokens,
// account names or file paths are ever in it.
package com.dparadox.hibiki.data

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object CrashReporter {
    private const val FILE_NAME = "hibiki_crash_report.txt"

    /**
     * What was playing when the crash happened ("Title — Artist"),
     * or null when nothing was playing / unknown. Written by
     * PlaybackService on every media-item transition; read only by
     * the crash handler, so it is always the last song the player
     * actually moved to.
     */
    @Volatile
    var playingInfo: String? = null

    /**
     * Install the global handler. Saves the previous handler and
     * chains to it after writing, so crash behavior (system crash
     * dialog, process death) is unchanged — the report is purely
     * additive. Never throws: a failure to write must never change
     * how the crash itself is handled.
     */
    fun install(context: Context) {
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { writeReport(appContext, thread, throwable) }
            if (previous != null) {
                previous.uncaughtException(thread, throwable)
            } else {
                // No previous handler (never happens on Android):
                // still kill the process instead of limping on.
                android.os.Process.killProcess(android.os.Process.myPid())
            }
        }
    }

    /** Report saved by the last crash, or null when there is none. */
    fun loadPendingReport(context: Context): String? = runCatching {
        val file = File(context.filesDir, FILE_NAME)
        if (file.isFile) file.readText() else null
    }.getOrNull()

    /** Delete the saved report (Dismiss / Clear). */
    fun clear(context: Context) {
        runCatching { File(context.filesDir, FILE_NAME).delete() }
    }

    /** Copy the full report to the clipboard. True when it copied. */
    fun copyToClipboard(context: Context, report: String): Boolean =
        runCatching {
            val clipboard =
                context.getSystemService(ClipboardManager::class.java) ?: return false
            clipboard.setPrimaryClip(
                ClipData.newPlainText("Hibiki crash report", report)
            )
            true
        }.getOrDefault(false)

    private fun writeReport(context: Context, thread: Thread, throwable: Throwable) {
        val report = buildString {
            appendLine("Hibiki crash report")
            appendLine("Time: ${timestamp()}")
            appendLine("App: ${appVersion(context)}")
            appendLine(
                "Device: ${Build.MANUFACTURER} ${Build.MODEL} / " +
                    "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
            )
            appendLine("Thread: ${thread.name}")
            appendLine("Playing: ${playingInfo ?: "unknown / not playing"}")
            appendLine("---")
            appendLine(stackTraceText(throwable))
        }
        File(context.filesDir, FILE_NAME).writeText(report)
    }

    private fun timestamp(): String {
        val format = SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US)
        format.timeZone = TimeZone.getDefault()
        return format.format(Date())
    }

    private fun appVersion(context: Context): String = runCatching {
        val pm = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(
                context.packageName,
                PackageManager.PackageInfoFlags.of(0)
            )
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, 0)
        }
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
        "${info.versionName} ($code)"
    }.getOrDefault("unknown")

    private fun stackTraceText(throwable: Throwable): String {
        val writer = StringWriter()
        throwable.printStackTrace(PrintWriter(writer))
        return writer.toString().trimEnd()
    }
}
