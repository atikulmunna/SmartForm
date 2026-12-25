package com.app.smartform.record

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.GZIPOutputStream

/** Keeps recorded sets inside the app, in the folder that Android leaves out of backups. */
class RecordingStore(context: Context) {

    private val folder = File(context.noBackupFilesDir, "recordings")

    /** Saves [set] and returns how many recordings there are now. */
    fun save(set: RecordedSet, reps: Int, angle: CameraAngle): Int {
        folder.mkdirs()
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())
        val file = File(folder, set.fileName(reps, angle, stamp))
        GZIPOutputStream(file.outputStream()).bufferedWriter().use { it.write(set.encode(reps, angle)) }
        return folder.list()?.size ?: 0
    }
}
