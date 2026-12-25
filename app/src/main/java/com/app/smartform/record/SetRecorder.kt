package com.app.smartform.record

import com.app.smartform.pose.PoseFrame
import com.app.smartform.reps.ExerciseMode
import com.app.smartform.reps.RepThresholds
import com.google.mlkit.vision.pose.PoseLandmark
import java.util.Locale
import kotlin.math.roundToInt

/** Where the camera stood, seen from the person. */
enum class CameraAngle { FRONT, ANGLED, SIDE }

/**
 * A set as the joint positions of every frame, to replay in unit tests. It holds no picture, and
 * none of the points on the face or fingers.
 *
 * @param counted how many reps the app counted.
 */
class RecordedSet(
    private val mode: ExerciseMode,
    private val thresholds: RepThresholds,
    private val counted: Int,
    private val width: Int,
    private val height: Int,
    private val moments: List<Moment>
) {
    /** One frame. [joints] has four numbers for each of [JOINTS]: x, y, z and likelihood. */
    class Moment(val timeMs: Long, val running: Boolean, val joints: IntArray)

    fun fileName(reps: Int, angle: CameraAngle, stamp: String): String =
        "${mode.name}-${angle.name}-$reps-$stamp".lowercase(Locale.ROOT) + EXTENSION

    /**
     * The recording as text: what it is, then one line per frame.
     *
     * @param reps how many reps the person really did.
     */
    fun encode(reps: Int, angle: CameraAngle): String = buildString {
        appendLine("smartform set 1")
        appendLine("exercise ${mode.name}")
        appendLine("angle ${angle.name}")
        appendLine("reps $reps")
        appendLine("counted $counted")
        appendLine("range ${thresholds.downThresh} ${thresholds.upThresh}")
        appendLine("picture $width $height")
        appendLine("joints ${JOINTS.joinToString(" ")}")
        for (m in moments) {
            append(m.timeMs - moments.first().timeMs).append(if (m.running) " 1" else " 0")
            for (i in m.joints.indices step 4) {
                append(' ')
                if (m.joints[i] == MISSING) append('-')
                else append(m.joints[i]).append(',').append(m.joints[i + 1]).append(',')
                    .append(m.joints[i + 2]).append(',').append(m.joints[i + 3])
            }
            appendLine()
        }
    }

    companion object {
        const val EXTENSION = ".txt.gz"

        /** Shoulders, elbows and wrists, then hips, knees, ankles, heels and toes. */
        val JOINTS = (PoseLandmark.LEFT_SHOULDER..PoseLandmark.RIGHT_WRIST) +
            (PoseLandmark.LEFT_HIP..PoseLandmark.RIGHT_FOOT_INDEX)

        /** Positions are kept in tenths of a pixel, likelihoods in thousandths. */
        const val POSITION_SCALE = 10f
        const val LIKELIHOOD_SCALE = 1000f

        const val MISSING = Int.MIN_VALUE
    }
}

/**
 * Collects the frames of a set while it happens: from shortly before it starts, so that raising a
 * hand to pinch is in it too, until shortly after it ends.
 */
class SetRecorder {

    private val moments = ArrayDeque<RecordedSet.Moment>()
    private var width = 0
    private var height = 0
    private var firstRunMs: Long? = null
    private var lastRunMs = 0L

    fun add(frame: PoseFrame, timeMs: Long, running: Boolean) {
        width = frame.imageWidth
        height = frame.imageHeight
        moments += RecordedSet.Moment(timeMs, running, joints(frame))
        if (running) {
            if (firstRunMs == null) firstRunMs = timeMs
            lastRunMs = timeMs
        } else if (firstRunMs == null) {
            while (timeMs - moments.first().timeMs > LEAD_IN_MS) moments.removeFirst()
        }
    }

    fun reset() {
        moments.clear()
        firstRunMs = null
    }

    /** Hands over the set and starts from scratch, or returns null if there hasn't been one yet. */
    fun take(mode: ExerciseMode, thresholds: RepThresholds, counted: Int): RecordedSet? {
        val startMs = firstRunMs ?: return null
        if (lastRunMs - startMs < SHORTEST_SET_MS) return null
        val kept = moments.takeWhile { it.timeMs <= lastRunMs + LEAD_OUT_MS }
        reset()
        return RecordedSet(mode, thresholds, counted, width, height, kept)
    }

    private fun joints(frame: PoseFrame): IntArray {
        val out = IntArray(RecordedSet.JOINTS.size * 4) { RecordedSet.MISSING }
        RecordedSet.JOINTS.forEachIndexed { i, joint ->
            val p = frame.points[joint] ?: return@forEachIndexed
            out[i * 4] = (p.x * RecordedSet.POSITION_SCALE).roundToInt()
            out[i * 4 + 1] = (p.y * RecordedSet.POSITION_SCALE).roundToInt()
            out[i * 4 + 2] = (p.z * RecordedSet.POSITION_SCALE).roundToInt()
            out[i * 4 + 3] = (p.inFrameLikelihood * RecordedSet.LIKELIHOOD_SCALE).roundToInt()
        }
        return out
    }

    private companion object {
        const val LEAD_IN_MS = 3_000L

        /** Leaves out the walk back to the phone. */
        const val LEAD_OUT_MS = 1_000L

        /** Anything shorter is a start by mistake. */
        const val SHORTEST_SET_MS = 3_000L
    }
}
