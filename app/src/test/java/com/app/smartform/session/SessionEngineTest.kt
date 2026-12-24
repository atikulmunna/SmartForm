package com.app.smartform.session

import com.app.smartform.reps.ExerciseMode.CURL
import com.app.smartform.reps.ExerciseMode.PUSHUP
import com.app.smartform.reps.ExerciseMode.SQUAT
import com.app.smartform.testing.SimCamera
import com.app.smartform.testing.SimulatedWorkout
import com.app.smartform.testing.Vec
import com.app.smartform.testing.angleAt
import com.app.smartform.testing.flatFigure
import com.app.smartform.testing.knownBug
import com.app.smartform.testing.pushupBody
import com.app.smartform.testing.repCurve
import com.app.smartform.testing.shift
import com.app.smartform.testing.squatBody
import com.google.mlkit.vision.pose.PoseLandmark.LEFT_HIP
import com.google.mlkit.vision.pose.PoseLandmark.RIGHT_HIP
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/** Posture check, rep counting, and scoring working together, as they do in the app. */
class SessionEngineTest {

    private fun squatTo(deepest: Double, depth: Double) =
        flatFigure(knee = angleAt(depth, 175.0, deepest))

    private fun curlTo(deepest: Double, depth: Double) =
        angleAt(depth, 170.0, deepest).let { flatFigure(leftElbow = it, rightElbow = it) }

    // ---- Works today and must keep working -------------------------------------------------

    @Test
    fun frontSquats_areCounted() {
        val camera = SimCamera()
        val workout = SimulatedWorkout(SQUAT).reps(10) { d, _ -> camera.view(squatBody(d)) }
        assertEquals(10, workout.stats.reps)
    }

    @Test
    fun deepControlledSquats_scoreWell() {
        val stats = SimulatedWorkout(SQUAT).reps(5) { d, _ -> squatTo(80.0, d) }.stats
        assertEquals(5, stats.reps)
        assertEquals(5, stats.good)
        assertTrue("average score was ${stats.avgScore}", stats.avgScore >= 90)
    }

    @Test
    fun standingStill_neverCounts() {
        for (yaw in listOf(0.0, 45.0, 90.0)) {
            val camera = SimCamera(yawDeg = yaw, noisePx = 2.0)
            val workout = SimulatedWorkout(SQUAT).play(60.0) { _, _ -> camera.view(squatBody(0.0)) }
            assertEquals("viewed from $yaw degrees", 0, workout.stats.reps)
        }
    }

    @Test
    fun pausedSession_neverCounts() {
        val workout = SimulatedWorkout(SQUAT).reps(5, running = false) { d, _ -> squatTo(80.0, d) }
        assertEquals(0, workout.stats.reps)
    }

    @Test
    fun badPostureThroughout_neverCounts() {
        val workout = SimulatedWorkout(SQUAT).reps(5) { d, _ ->
            flatFigure(knee = angleAt(d, 175.0, 80.0), shoulderDropPx = 40f)
        }
        assertEquals(0, workout.stats.reps)
    }

    // ---- 1.2 Side views and tilted phones --------------------------------------------------

    @Test
    fun sideOnPushups_areCounted() {
        for (yaw in listOf(90.0, -90.0)) for (height in listOf(0.05, 0.3, 0.8)) for (roll in listOf(-8.0, 0.0, 8.0)) {
            val camera = SimCamera(yaw, roll, height, distanceM = 2.2)
            val workout = SimulatedWorkout(PUSHUP).reps(10) { d, _ -> camera.view(pushupBody(d)) }
            assertEquals("side $yaw, phone at ${height}m, tilted $roll", 10, workout.stats.reps)
        }
    }

    @Test
    fun sideOnPushups_withSaggingHips_areCounted() {
        val camera = SimCamera(yawDeg = 90.0, heightM = 0.3, distanceM = 2.2)
        val workout = SimulatedWorkout(PUSHUP).reps(10) { d, _ ->
            camera.view(pushupBody(d).shift(Vec(0.0, -0.05, 0.0), LEFT_HIP, RIGHT_HIP))
        }
        assertEquals(10, workout.stats.reps)
    }

    @Test
    fun squatsFromTheSideOrDiagonal_areCounted() {
        for (yaw in listOf(-90.0, -45.0, 15.0, 45.0, 60.0, 90.0)) {
            val camera = SimCamera(yawDeg = yaw)
            val workout = SimulatedWorkout(SQUAT).reps(10) { d, _ -> camera.view(squatBody(d)) }
            assertEquals("viewed from $yaw degrees", 10, workout.stats.reps)
        }
    }

    @Test
    fun squatsWithTiltedPhone_areCounted() {
        for (roll in listOf(-15.0, -5.0, 5.0, 15.0)) {
            val camera = SimCamera(rollDeg = roll)
            val workout = SimulatedWorkout(SQUAT).reps(10) { d, _ -> camera.view(squatBody(d)) }
            assertEquals("phone tilted $roll degrees", 10, workout.stats.reps)
        }
    }

    // ---- 2.2 Flat 2D angles ----------------------------------------------------------------

    @Test
    fun squatsFrom30DegreesOffCentre_areCounted() = knownBug("2.2", "expected:<10> but was:<0>") {
        // Form is OK here. One thigh points at the camera, so the 2D knee angle barely changes.
        val camera = SimCamera(yawDeg = 30.0)
        val workout = SimulatedWorkout(SQUAT).reps(10) { d, _ -> camera.view(squatBody(d)) }
        assertEquals(10, workout.stats.reps)
    }

    // ---- 1.3 Form flickers -----------------------------------------------------------------

    /** Counts 10 squats while [badForm] decides, per frame, whether posture is bad. */
    private fun squatsWithBadForm(badForm: (depth: Double, frame: Int) -> Boolean): SessionStats =
        SimulatedWorkout(SQUAT, fps = 20).reps(10) { d, frame ->
            flatFigure(knee = angleAt(d, 175.0, 80.0), shoulderDropPx = if (badForm(d, frame)) 40f else 0f)
        }.stats

    @Test
    fun oneBadFramePerRep_neverLosesReps() {
        val framesPerRep = 60
        val fewest = (0 until framesPerRep).minOf { badFrame ->
            squatsWithBadForm { _, frame -> frame % framesPerRep == badFrame }.reps
        }
        assertEquals(10, fewest)
    }

    @Test
    fun scatteredBadFrames_neverLoseReps() {
        for (seed in 1L..20L) {
            val random = Random(seed)
            assertEquals("seed $seed", 10, squatsWithBadForm { _, _ -> random.nextDouble() < 0.3 }.reps)
        }
    }

    @Test
    fun badFormAtTheBottom_doesNotLowerDepth() {
        // Form drops out around the deepest part of every rep, which must still be measured.
        val stats = SimulatedWorkout(SQUAT, fps = 20).reps(10) { d, _ ->
            flatFigure(knee = angleAt(d, 175.0, 100.0), shoulderDropPx = if (d > 0.75) 40f else 0f)
        }.stats
        assertEquals(10, stats.reps)
        assertEquals(List(10) { 100 }, stats.repTimeline.map { it.depthPct })
    }

    @Test
    fun mostlyBadReps_areNotCounted() {
        assertEquals(0, squatsWithBadForm { depth, _ -> depth > 0.2 }.reps)
        // Good form while resting must not make up for bad form during the rep.
        val rested = SimulatedWorkout(SQUAT, fps = 20).reps(5, restSeconds = 10.0) { d, _ ->
            flatFigure(knee = angleAt(d, 175.0, 80.0), shoulderDropPx = if (d > 0.1) 40f else 0f)
        }
        assertEquals(0, rested.stats.reps)
    }

    @Test
    fun badFormWhileResting_doesNotCostTheNextRep() {
        for (mode in listOf(SQUAT, CURL)) {
            val workout = SimulatedWorkout(mode, fps = 20).reps(5, restSeconds = 5.0) { d, _ ->
                val drop = if (d == 0.0) 40f else 0f
                if (mode == SQUAT) flatFigure(knee = angleAt(d, 175.0, 80.0), shoulderDropPx = drop)
                else angleAt(d, 170.0, 45.0).let { flatFigure(leftElbow = it, rightElbow = it, shoulderDropPx = drop) }
            }
            assertEquals("$mode", 5, workout.stats.reps)
        }
    }

    @Test
    fun badReps_areSkipped_betweenGoodOnes() {
        val framesPerRep = 60
        // The first second is rest, so rep n starts at frame 20 + 60n. Every other rep is bad.
        val stats = squatsWithBadForm { depth, frame -> depth > 0.1 && ((frame - 20) / framesPerRep) % 2 == 0 }
        assertEquals(5, stats.reps)
    }

    @Test
    fun jitteryLandmarks_neverLoseReps() {
        for (seed in 1L..10L) {
            val camera = SimCamera(noisePx = 2.0, seed = seed)
            val workout = SimulatedWorkout(SQUAT, fps = 20).reps(10) { d, _ -> camera.view(squatBody(d)) }
            assertEquals("seed $seed", 10, workout.stats.reps)
        }
    }

    // ---- 1.4 Depth score -------------------------------------------------------------------

    @Test
    fun shallowSquats_areCountedAndFlagged() = knownBug("1.4", "reps counted expected:<5> but was:<0>") {
        val stats = SimulatedWorkout(SQUAT).reps(5) { d, _ -> squatTo(125.0, d) }.stats
        assertEquals("reps counted", 5, stats.reps)
        assertEquals("reps flagged shallow", 5, stats.shallow)
    }

    @Test
    fun depthScore_variesWithRealDepth() = knownBug("1.4", "depth readings were [100]") {
        val readings = listOf(80.0, 105.0, 120.0, 130.0).flatMap { deepest ->
            SimulatedWorkout(SQUAT).reps(3) { d, _ -> squatTo(deepest, d) }.stats.repTimeline.map { it.depthPct }
        }.distinct()
        assertTrue("depth readings were $readings", readings.size >= 3)
    }

    // ---- 1.5 Tempo -------------------------------------------------------------------------

    @Test
    fun rushedReps_areTooFast_howeverLongTheRest() = knownBug("1.5", "reps flagged too fast expected:<10> but was:<0>") {
        val stats = SimulatedWorkout(SQUAT)
            .reps(10, repSeconds = 0.9, restSeconds = 2.0) { d, _ -> squatTo(80.0, d) }.stats
        assertEquals("reps counted", 10, stats.reps)
        assertEquals("reps flagged too fast", 10, stats.fast)
    }

    @Test
    fun restBetweenReps_isNotPartOfTempo() = knownBug("1.5", "slowest tempo was 8000ms") {
        val slowest = SimulatedWorkout(SQUAT)
            .reps(5, repSeconds = 3.0, restSeconds = 5.0) { d, _ -> squatTo(80.0, d) }
            .stats.repTimeline.maxOf { it.tempoMs }
        assertTrue("slowest tempo was ${slowest}ms", slowest in 1..3_500)
    }

    // ---- 1.6 Frame rate --------------------------------------------------------------------

    @Test
    fun squats_countTheSameAtAnyFrameRate() =
        knownBug("1.6", "expected:<{30=10, 15=10, 10=10, 8=10}> but was:<{30=10, 15=10, 10=10, 8=") {
            val counted = listOf(30, 15, 10, 8).associateWith { fps ->
                SimulatedWorkout(SQUAT, fps).reps(10, repSeconds = 2.0) { d, _ -> squatTo(85.0, d) }.stats.reps
            }
            assertEquals(counted.mapValues { 10 }, counted)
        }

    @Test
    fun curls_countTheSameAtAnyFrameRate() =
        knownBug("1.6", "expected:<{30=10, 15=10, 10=10, 8=10}> but was:<{30=10, 15=10, 10=") {
            val counted = listOf(30, 15, 10, 8).associateWith { fps ->
                SimulatedWorkout(CURL, fps).reps(10, repSeconds = 2.0) { d, _ -> curlTo(45.0, d) }.stats.reps
            }
            assertEquals(counted.mapValues { 10 }, counted)
        }

    // ---- 1.7 Alternating curls -------------------------------------------------------------

    @Test
    fun twoArmCurls_countOncePerRep() {
        val workout = SimulatedWorkout(CURL).reps(10) { d, _ -> curlTo(45.0, d) }
        assertEquals(10, workout.stats.reps)
    }

    @Test
    fun overlappingAlternatingCurls_areAllCounted() = knownBug("1.7", "expected:<20> but was:<1>") {
        // Each arm takes 2.5s per curl, and the other arm starts before the first is back down.
        val curl = 2.5
        val start = 1.875
        fun elbow(time: Double, armOffset: Double): Double {
            val t = time - 1.0 - armOffset
            val cycle = 2 * start
            val active = t >= 0 && t < 10 * cycle
            return angleAt(if (active) repCurve((t % cycle) / curl) else 0.0, 170.0, 45.0)
        }
        val workout = SimulatedWorkout(CURL).play(1 + 20 * start + 3) { t, _ ->
            flatFigure(leftElbow = elbow(t, 0.0), rightElbow = elbow(t, start))
        }
        assertEquals(20, workout.stats.reps)
    }
}
