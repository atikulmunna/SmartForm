package com.app.smartform.testing

import com.app.smartform.pose.PoseFrame
import com.app.smartform.record.SetRecorder
import com.app.smartform.reps.CalibrationProfile
import com.app.smartform.exercise.ExerciseMode
import com.app.smartform.session.EngineFrame
import com.app.smartform.session.SessionEngine
import com.app.smartform.session.SessionStats
import kotlin.math.PI
import kotlin.math.cos

/** Smooth 0 -> 1 -> 0 over one rep, as [t] goes from 0 to 1. */
fun repCurve(t: Double): Double = if (t <= 0.0 || t >= 1.0) 0.0 else (1 - cos(2 * PI * t)) / 2

/** Plays frames through the real [SessionEngine] on a fake clock, and into [recorder] if there is one. */
class SimulatedWorkout(
    private val mode: ExerciseMode,
    private val fps: Int = 30,
    private val recorder: SetRecorder? = null
) {

    private var clockMs = 1_000L
    private val engine = SessionEngine { clockMs }
    private var frameIndex = 0

    /** What the app would show after the last frame played. */
    var lastFrame: EngineFrame? = null
        private set

    /** Plays [seconds] of movement. [pose] gets the time in seconds and the overall frame number. */
    fun play(
        seconds: Double,
        running: Boolean = true,
        pose: (time: Double, frame: Int) -> PoseFrame
    ): SimulatedWorkout {
        val startMs = clockMs
        val frames = (seconds * fps).toInt()
        for (i in 0 until frames) {
            clockMs = startMs + i * 1000L / fps
            val frame = pose(i.toDouble() / fps, frameIndex++)
            recorder?.add(frame, clockMs, running)
            lastFrame = engine.onFrame(frame, mode, running, CalibrationProfile())
        }
        clockMs = startMs + frames * 1000L / fps
        return this
    }

    /**
     * One second still, then [count] reps, then one second still. [pose] gets the rep depth,
     * from 0 (start position) to 1 (deepest), and the overall frame number.
     */
    fun reps(
        count: Int,
        repSeconds: Double = 3.0,
        restSeconds: Double = 0.0,
        running: Boolean = true,
        pose: (depth: Double, frame: Int) -> PoseFrame
    ): SimulatedWorkout {
        val cycle = repSeconds + restSeconds
        play(1.0, running) { _, f -> pose(0.0, f) }
        play(count * cycle, running) { t, f -> pose(repCurve((t % cycle) / repSeconds), f) }
        return play(1.0, running) { _, f -> pose(0.0, f) }
    }

    val stats: SessionStats get() = engine.stats()
}

/** Joint angle at [depth] between a start and a deepest angle. */
fun angleAt(depth: Double, start: Double, deepest: Double): Double = start + (deepest - start) * depth
