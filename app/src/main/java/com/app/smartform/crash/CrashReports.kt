package com.app.smartform.crash

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import com.app.smartform.BuildConfig
import java.io.File
import java.io.IOException

/**
 * Remembers why the app stopped working, so the person can pass it on if they like. Reports stay
 * on the phone: the app itself never sends one.
 */
class CrashReports(private val context: Context) {

    private val file = File(context.noBackupFilesDir, "crash.txt")
    private val checkedFile = File(context.noBackupFilesDir, "crash-checked")

    /** Call once, as early as possible. */
    fun install() {
        Thread.setDefaultUncaughtExceptionHandler(
            CrashWriter(file, about(), next = Thread.getDefaultUncaughtExceptionHandler())
        )
    }

    /** The report about the last time, or null if nothing went wrong. Reads files, so not on the main thread. */
    fun pending(): String? = try {
        val systemReport = systemReport()
        if (file.exists()) file.readText() else systemReport
    } catch (e: IOException) {
        null
    }

    fun clear() {
        file.delete()
    }

    /**
     * Crashes inside the camera and tracking libraries, and freezes, never reach [CrashWriter].
     * Android 11 and newer keep a note about them. Each one is only reported once.
     */
    private fun systemReport(): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val manager = context.getSystemService(ActivityManager::class.java)
        val last = manager.getHistoricalProcessExitReasons(null, 0, 1).firstOrNull() ?: return null
        val checked = if (checkedFile.exists()) checkedFile.readText().toLongOrNull() else null
        checkedFile.writeText(last.timestamp.toString())
        if (checked == null || last.timestamp <= checked) return null // the first start has nothing to compare with

        val what = when (last.reason) {
            ApplicationExitInfo.REASON_CRASH_NATIVE -> "Crash in a library"
            ApplicationExitInfo.REASON_ANR -> "The app stopped responding"
            else -> return null
        }
        val trace = if (last.reason == ApplicationExitInfo.REASON_ANR) {
            last.traceInputStream?.use { it.bufferedReader().readText() }
        } else null
        return reportText(about(), listOfNotNull(what, last.description, trace).joinToString("\n"))
            .also { file.writeText(it) }
    }

    private fun about() = "SmartForm ${BuildConfig.VERSION_NAME}, Android ${Build.VERSION.RELEASE}, " +
        "${Build.MANUFACTURER} ${Build.MODEL}"
}

/** Writes a report when the app crashes, then lets Android carry on as usual. */
class CrashWriter(
    private val file: File,
    private val about: String,
    private val next: Thread.UncaughtExceptionHandler?
) : Thread.UncaughtExceptionHandler {

    override fun uncaughtException(thread: Thread, error: Throwable) {
        try {
            file.writeText(reportText(about, "Crash in thread ${thread.name}\n${error.stackTraceToString()}"))
        } catch (_: Throwable) {
            // Out of memory or storage. The crash itself matters more.
        }
        next?.uncaughtException(thread, error)
    }
}

/** Short enough for every app that a report may be shared to. */
internal fun reportText(about: String, what: String): String {
    val shown = if (what.length <= MAX_LENGTH) what else what.take(MAX_LENGTH) + "\n(shortened)"
    return "$about\n\n${shown.trim()}\n"
}

private const val MAX_LENGTH = 12_000
