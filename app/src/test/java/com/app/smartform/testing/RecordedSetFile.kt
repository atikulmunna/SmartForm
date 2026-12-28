package com.app.smartform.testing

import android.graphics.Rect
import com.app.smartform.pose.PoseFrame
import com.app.smartform.pose.PosePoint
import com.app.smartform.record.CameraAngle
import com.app.smartform.record.RecordedSet
import com.app.smartform.reps.CalibrationProfile
import com.app.smartform.exercise.ExerciseMode
import com.app.smartform.reps.RepThresholds
import com.app.smartform.session.SessionEngine
import com.app.smartform.session.SessionStats
import java.io.File
import java.util.zip.GZIPInputStream

/** A set recorded by the app, read back. [reps] is what the person really did. */
class RecordedSetFile(
    val mode: ExerciseMode,
    val angle: CameraAngle,
    val reps: Int,
    val counted: Int,
    val thresholds: RepThresholds,
    val moments: List<Moment>
) {
    class Moment(val timeMs: Long, val running: Boolean, val frame: PoseFrame)

    /**
     * Plays the set through the real [SessionEngine], at the speed it was recorded.
     *
     * @param every keeps only one in this many frames, like a slower phone, starting at [first].
     */
    fun replay(every: Int = 1, first: Int = 0): SessionStats {
        var clockMs = 0L
        val engine = SessionEngine { clockMs }
        val profile = CalibrationProfile().with(mode, thresholds)
        for (m in moments.drop(first).chunked(every) { it.first() }) {
            clockMs = START_MS + m.timeMs
            engine.onFrame(m.frame, mode, m.running, profile)
        }
        return engine.stats()
    }

    companion object {
        private const val START_MS = 1_000L

        fun parse(text: String): RecordedSetFile {
            val lines = text.trim().lines()
            require(lines.first() == "smartform set 1") { "Not a recorded set: ${lines.first()}" }
            val header = lines.subList(1, 8).associate { it.substringBefore(' ') to it.substringAfter(' ') }
            fun value(name: String) = header[name] ?: error("The recording has no \"$name\"")

            val (width, height) = value("picture").split(' ').map(String::toInt)
            val range = value("range").split(' ').map(String::toDouble) // older files start with the bent end
            val joints = value("joints").split(' ').map(String::toInt)
            val moments = lines.drop(8).map { line ->
                val parts = line.split(' ')
                val points = joints.zip(parts.drop(2)).filter { it.second != "-" }.associate { (joint, numbers) ->
                    val (x, y, z, likelihood) = numbers.split(',').map(String::toFloat)
                    joint to PosePoint(
                        x / RecordedSet.POSITION_SCALE,
                        y / RecordedSet.POSITION_SCALE,
                        likelihood / RecordedSet.LIKELIHOOD_SCALE,
                        z / RecordedSet.POSITION_SCALE
                    )
                }
                Moment(
                    parts[0].toLong(),
                    parts[1] == "1",
                    PoseFrame(width, height, Rect(0, 0, width, height), 0, true, points)
                )
            }
            return RecordedSetFile(
                ExerciseMode.valueOf(value("exercise")),
                CameraAngle.valueOf(value("angle")),
                value("reps").toInt(),
                value("counted").toInt(),
                RepThresholds(straight = range.max(), bent = range.min()),
                moments
            )
        }

        /** Every recording in src/test/resources/recordings, by file name. */
        fun all(): Map<String, RecordedSetFile> {
            val folder = File("src/test/resources/recordings")
            check(folder.isDirectory) { "No folder ${folder.absolutePath}" }
            return folder.listFiles { f -> f.name.endsWith(RecordedSet.EXTENSION) }.orEmpty().sorted().associate { f ->
                f.name to parse(GZIPInputStream(f.inputStream()).bufferedReader().use { it.readText() })
            }
        }
    }
}
