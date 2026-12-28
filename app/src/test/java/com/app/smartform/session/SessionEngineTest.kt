package com.app.smartform.session

import com.app.smartform.exercise.ExerciseMode
import com.app.smartform.exercise.ExerciseMode.CURL
import com.app.smartform.exercise.ExerciseMode.PUSHUP
import com.app.smartform.exercise.ExerciseMode.SQUAT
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
import com.app.smartform.testing.walkingBody
import com.google.mlkit.vision.pose.PoseLandmark.LEFT_HIP
import com.google.mlkit.vision.pose.PoseLandmark.RIGHT_HIP
import com.app.smartform.reps.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.PI
import kotlin.math.sin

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

    @Test
    fun walkingAround_neverCounts() {
        // Each knee bends to about 120 degrees in turn, one step per second.
        fun knee(time: Double) = 172.0 - 52.0 * maxOf(0.0, sin(2 * PI * time))
        val workout = SimulatedWorkout(SQUAT).play(30.0) { t, _ ->
            flatFigure(knee = knee(t / 2), rightKnee = knee(t / 2 + 0.5))
        }
        assertEquals(0, workout.stats.reps)
    }

    @Test
    fun squats_areNeverMistakenForWalking() {
        val missed = mutableListOf<String>()
        for (yaw in listOf(0.0, 20.0, 45.0, 90.0)) for (height in listOf(0.05, 0.5, 1.2)) for (distance in listOf(1.8, 3.2)) {
            for (seconds in listOf(1.2, 2.0, 3.0, 6.0)) {
                val camera = SimCamera(yaw, 5.0, height, distance, noisePx = 2.0)
                val reps = SimulatedWorkout(SQUAT).reps(5, seconds) { d, _ -> camera.view(squatBody(d)) }.stats.reps
                if (reps != 5) missed += "$yaw degrees, phone at ${height}m, ${distance}m away, ${seconds}s: $reps"
            }
        }
        assertTrue(missed.joinToString("\n", prefix = "\n"), missed.isEmpty())
    }

    @Test
    fun walkingToThePhoneAndBack_neverCounts() {
        for (mode in listOf(SQUAT, CURL)) for (yaw in listOf(0.0, 30.0, 60.0)) for (speed in listOf(0.6, 1.0)) {
            val camera = SimCamera(yawDeg = yaw, distanceM = 3.0, noisePx = 2.0)
            val seconds = 2.0 / speed
            val workout = SimulatedWorkout(mode)
            repeat(3) {
                workout.play(seconds) { t, _ -> camera.view(walkingBody(t, distanceM = t * speed)) }
                workout.play(seconds) { t, _ -> camera.view(walkingBody(t, distanceM = 2.0 - t * speed)) }
            }
            assertEquals("$mode, seen from $yaw degrees, $speed m/s", 0, workout.stats.reps)
        }
    }

    @Test
    fun pinchingToStartAndStop_isNotACurl() {
        fun arm(angle: Double) = flatFigure(rightElbow = angle)
        val workout = SimulatedWorkout(CURL)
            .play(1.0, running = false) { _, _ -> arm(170.0) }
            .play(1.5, running = false) { _, _ -> arm(60.0) } // hand up, pinching "start"
            .play(0.5) { _, _ -> arm(60.0) }
        workout.reps(3) { d, _ -> curlTo(45.0, d) }
        workout
            .play(1.5) { _, _ -> arm(60.0) } // hand up, pinching "stop"
            .play(1.0, running = false) { _, _ -> arm(170.0) }
        assertEquals(3, workout.stats.reps)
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
    fun pushupsFromTheFrontOrDiagonal_areCounted() {
        for (yaw in listOf(-45.0, -20.0, 0.0, 20.0, 45.0, 70.0)) for (height in listOf(0.05, 0.3, 0.8)) {
            val camera = SimCamera(yaw, 3.0, height, distanceM = 2.4, noisePx = 1.0)
            val workout = SimulatedWorkout(PUSHUP).reps(10) { d, _ -> camera.view(pushupBody(d)) }
            assertEquals("$yaw degrees, phone at ${height}m", 10, workout.stats.reps)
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
    fun fullSquats_areNotCalledShallow_fromAnyAngle() = knownBug("2.2", "[30.0]") {
        // At 30 degrees one thigh points at the camera, so the 2D knee angle changes too little.
        val misjudged = listOf(0.0, 15.0, 30.0, 45.0, 60.0, 90.0).filter { yaw ->
            val camera = SimCamera(yawDeg = yaw)
            SimulatedWorkout(SQUAT).reps(3) { d, _ -> camera.view(squatBody(d)) }.stats.shallow > 0
        }
        assertEquals(emptyList<Double>(), misjudged)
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
    fun aRejectedDeepRep_doesNotHideAShallowOne() {
        // Reps alternate between deep with bad form, and shallow with good form.
        val workout = SimulatedWorkout(SQUAT).play(1.0) { _, _ -> flatFigure() }
        repeat(6) { i ->
            val bad = i % 2 == 0
            workout.play(3.0) { t, _ ->
                flatFigure(
                    knee = angleAt(repCurve(t / 3.0), 175.0, if (bad) 70.0 else 128.0),
                    shoulderDropPx = if (bad) 40f else 0f
                )
            }
        }
        workout.play(1.0) { _, _ -> flatFigure() }
        assertEquals(3, workout.stats.reps)
        assertEquals(3, workout.stats.shallow)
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

    /** Five reps of each exercise, bending only as far as the given angle. */
    private fun shortReps(mode: ExerciseMode, deepest: Double) = when (mode) {
        SQUAT -> SimulatedWorkout(SQUAT).reps(5) { d, _ -> squatTo(deepest, d) }
        else -> SimulatedWorkout(CURL).reps(5) { d, _ -> curlTo(deepest, d) }
    }.stats

    @Test
    fun shallowReps_areCountedAndFlagged() {
        for ((mode, deepest) in listOf(SQUAT to 125.0, SQUAT to 135.0, CURL to 85.0, CURL to 100.0)) {
            val stats = shortReps(mode, deepest)
            assertEquals("$mode to $deepest, reps counted", 5, stats.reps)
            assertEquals("$mode to $deepest, flagged shallow", 5, stats.shallow)
            assertTrue("$mode to $deepest scored ${stats.avgScore}", stats.avgScore in 50..89)
        }
    }

    @Test
    fun shallowPushups_areCountedAndFlagged() {
        val camera = SimCamera(yawDeg = 90.0, heightM = 0.3, distanceM = 2.2)
        val stats = SimulatedWorkout(PUSHUP).reps(5) { d, _ -> camera.view(pushupBody(0.4 * d)) }.stats
        assertEquals(5, stats.reps)
        assertEquals(5, stats.shallow)
    }

    @Test
    fun repsBelowHalfDepth_areIgnored() {
        assertEquals(0, shortReps(SQUAT, 145.0).reps)
        assertEquals(0, shortReps(CURL, 115.0).reps)
    }

    @Test
    fun deeperReps_scoreHigher() {
        val scores = listOf(135.0, 128.0, 121.0, 110.0).map { shortReps(SQUAT, it).avgScore }
        assertEquals(scores.distinct().sorted(), scores)
    }

    @Test
    fun pushupsStoppingShortOfLockedElbows_areCounted() {
        val camera = SimCamera(yawDeg = 90.0, heightM = 0.3, distanceM = 2.2)
        val workout = SimulatedWorkout(PUSHUP).reps(10) { d, _ -> camera.view(pushupBody(0.05 + 0.95 * d)) }
        assertEquals(10, workout.stats.reps)
    }

    // ---- 1.5 Tempo -------------------------------------------------------------------------

    /** Full-depth reps of any exercise, taking [repSeconds] each. */
    private fun fullReps(mode: ExerciseMode, repSeconds: Double, restSeconds: Double = 0.0): SessionStats {
        val side = SimCamera(yawDeg = 90.0, heightM = 0.3, distanceM = 2.2)
        return SimulatedWorkout(mode).reps(10, repSeconds, restSeconds) { d, _ ->
            when (mode) {
                SQUAT -> squatTo(80.0, d)
                CURL -> curlTo(45.0, d)
                PUSHUP -> side.view(pushupBody(d))
            }
        }.stats
    }

    @Test
    fun rushedReps_areTooFast_howeverLongTheRest() {
        for ((mode, seconds) in listOf(SQUAT to 1.2, PUSHUP to 1.0, CURL to 0.9)) {
            for (rest in listOf(0.5, 2.0, 10.0)) {
                val stats = fullReps(mode, seconds, rest)
                assertEquals("$mode with ${rest}s rest, reps counted", 10, stats.reps)
                assertEquals("$mode with ${rest}s rest, flagged too fast", 10, stats.fast)
            }
        }
    }

    @Test
    fun controlledReps_areNeverTooFast() {
        for ((mode, seconds) in listOf(SQUAT to 2.0, PUSHUP to 1.8, CURL to 1.5)) {
            for (rest in listOf(0.0, 2.0)) {
                val stats = fullReps(mode, seconds, rest)
                assertEquals("$mode with ${rest}s rest, reps counted", 10, stats.reps)
                assertEquals("$mode with ${rest}s rest, flagged too fast", 0, stats.fast)
            }
        }
    }

    @Test
    fun repTime_isTheSame_howeverLongTheRest() {
        for (mode in ExerciseMode.entries) {
            val times = listOf(0.0, 3.0, 20.0).flatMap { rest ->
                fullReps(mode, 3.0, rest).repTimeline.map { it.tempoMs }
            }
            assertEquals(30, times.size)
            assertTrue("$mode rep times were ${times.distinct()}", times.max() - times.min() <= 70)
            assertTrue("$mode rep times were ${times.distinct()}", times.min() in 1_700..3_000)
        }
    }

    @Test
    fun pausingBetweenReps_doesNotAffectRepTime() {
        val workout = SimulatedWorkout(SQUAT)
        repeat(2) {
            workout.reps(2) { d, _ -> squatTo(80.0, d) }
            workout.play(30.0, running = false) { _, _ -> squatTo(80.0, 0.0) }
        }
        val times = workout.stats.repTimeline.map { it.tempoMs }
        assertEquals(4, times.size)
        assertTrue("rep times were $times", times.max() - times.min() <= 70)
    }

    // ---- 1.6 Frame rate --------------------------------------------------------------------

    /** Runs the same workout at several frame rates. */
    private fun <T> atFrameRates(measure: (fps: Int) -> T): Map<Int, T> =
        listOf(30, 15, 10, 8).associateWith(measure)

    @Test
    fun reps_countTheSameAtAnyFrameRate() {
        for (seconds in listOf(1.2, 1.5, 2.0, 3.0)) {
            val squats = atFrameRates { fps ->
                SimulatedWorkout(SQUAT, fps).reps(10, seconds) { d, _ -> squatTo(85.0, d) }.stats.reps
            }
            val curls = atFrameRates { fps ->
                SimulatedWorkout(CURL, fps).reps(10, seconds) { d, _ -> curlTo(45.0, d) }.stats.reps
            }
            assertEquals("${seconds}s squats", squats.mapValues { 10 }, squats)
            assertEquals("${seconds}s curls", curls.mapValues { 10 }, curls)
        }
    }

    @Test
    fun rushedReps_areAllCounted() {
        val stats = SimulatedWorkout(SQUAT).reps(10, repSeconds = 0.9) { d, _ -> squatTo(80.0, d) }.stats
        assertEquals(10, stats.reps)
        assertEquals(10, stats.fast)
    }

    @Test
    fun depthAndTempo_readTheSameAtAnyFrameRate() {
        fun repsAt(fps: Int) = SimulatedWorkout(SQUAT, fps)
            .reps(5, repSeconds = 2.0) { d, _ -> squatTo(120.0, d) }.stats.repTimeline
        val depths = atFrameRates { fps -> repsAt(fps).map { it.depthPct }.average() }
        val times = atFrameRates { fps -> repsAt(fps).map { it.tempoMs }.average() }
        assertTrue("depth by frame rate was $depths", depths.values.max() - depths.values.min() <= 5)
        assertTrue("time by frame rate was $times", times.values.max() - times.values.min() <= 150)
    }

    @Test
    fun jitteryLandmarks_onASlowPhone_countCorrectly() {
        for (seed in 1L..5L) {
            val moving = SimCamera(noisePx = 2.0, seed = seed)
            val still = SimCamera(noisePx = 2.0, seed = seed)
            val squats = SimulatedWorkout(SQUAT, fps = 8).reps(10) { d, _ -> moving.view(squatBody(d)) }
            val standing = SimulatedWorkout(SQUAT, fps = 8).play(60.0) { _, _ -> still.view(squatBody(0.0)) }
            assertEquals("seed $seed, squats", 10, squats.stats.reps)
            assertEquals("seed $seed, standing", 0, standing.stats.reps)
        }
    }

    @Test
    fun oneWildFrame_neverCountsAsARep() {
        for (fps in listOf(8, 30)) {
            val workout = SimulatedWorkout(SQUAT, fps).play(30.0) { _, frame ->
                flatFigure(knee = if (frame % 20 == 10) 60.0 else 175.0)
            }
            assertEquals("$fps fps", 0, workout.stats.reps)
        }
    }

    // ---- 1.7 Alternating curls -------------------------------------------------------------

    private fun arms(left: Double, right: Double) = flatFigure(leftElbow = left, rightElbow = right)

    /** Twenty alternating curls of 2.5s each, with a new one starting every [spacing] seconds. */
    private fun alternatingCurls(spacing: Double, leftTo: Double = 45.0, rightTo: Double = 45.0): SessionStats {
        fun elbow(time: Double, armOffset: Double, deepest: Double): Double {
            val t = time - 1.0 - armOffset
            val cycle = 2 * spacing
            val active = t >= 0 && t < 10 * cycle
            return angleAt(if (active) repCurve((t % cycle) / 2.5) else 0.0, 170.0, deepest)
        }
        return SimulatedWorkout(CURL).play(1 + 20 * spacing + 3) { t, _ ->
            arms(elbow(t, 0.0, leftTo), elbow(t, spacing, rightTo))
        }.stats
    }

    @Test
    fun alternatingCurls_areAllCounted() {
        // At 1.25s one arm goes up exactly as the other comes down.
        for (spacing in listOf(1.25, 1.5, 1.875, 2.5, 4.0)) {
            assertEquals("one curl every ${spacing}s", 20, alternatingCurls(spacing).reps)
        }
    }

    @Test
    fun alternatingCurls_scoreEachArmOnItsOwnDepth() {
        val stats = alternatingCurls(spacing = 1.25, leftTo = 90.0, rightTo = 45.0)
        assertEquals(20, stats.reps)
        assertEquals(10, stats.shallow)
    }

    @Test
    fun twoArmCurls_countOnce_evenIfOneArmLags() {
        for (seconds in listOf(1.2, 2.0, 3.0)) for (lag in listOf(0.0, 0.05, 0.1, 0.2)) {
            val workout = SimulatedWorkout(CURL).play(1 + 10 * seconds + 2) { t, _ ->
                fun elbow(delay: Double): Double {
                    val since = t - 1.0 - delay * seconds
                    val active = since >= 0 && since < 10 * seconds
                    return angleAt(if (active) repCurve((since % seconds) / seconds) else 0.0, 170.0, 45.0)
                }
                arms(elbow(0.0), elbow(lag))
            }
            assertEquals("${seconds}s curls, one arm ${(lag * 100).toInt()}% behind", 10, workout.stats.reps)
        }
    }

    @Test
    fun oneArmCurls_areCounted_whateverTheOtherArmDoes() {
        // Hanging straight, resting on the hip, or bent and holding something.
        for (other in listOf(170.0, 110.0, 80.0)) {
            val left = SimulatedWorkout(CURL).reps(10) { d, _ -> arms(angleAt(d, 170.0, 45.0), other) }
            val right = SimulatedWorkout(CURL).reps(10) { d, _ -> arms(other, angleAt(d, 170.0, 45.0)) }
            assertEquals("left arm, other at $other", 10, left.stats.reps)
            assertEquals("right arm, other at $other", 10, right.stats.reps)
        }
    }

    @Test
    fun jitteryTwoArmCurls_countOnce() {
        for (seed in 1L..10L) for (fps in listOf(10, 30)) {
            val random = Random(seed)
            fun jitter() = random.nextGaussian() * 5
            val workout = SimulatedWorkout(CURL, fps).reps(10, repSeconds = 2.0) { d, _ ->
                val angle = angleAt(d, 165.0, 45.0)
                arms(angle + jitter(), angle + jitter())
            }
            assertEquals("seed $seed, $fps fps", 10, workout.stats.reps)
        }
    }

    // ---- 1.15 Tips ----

    @Test
    fun tip_showsAfterARep_thenClears() {
        val workout = SimulatedWorkout(SQUAT).reps(1, repSeconds = 0.9) { d, _ -> squatTo(80.0, d) }
        assertEquals(Verdict.TOO_FAST, workout.lastFrame?.justFinished?.verdict)
        workout.play(4.0) { _, _ -> squatTo(80.0, 0.0) }
        assertEquals(null, workout.lastFrame?.justFinished)
        assertEquals("the rep itself is still recorded", 1, workout.stats.fast)
    }

    @Test
    fun tip_isAlwaysAboutTheLatestRep() {
        val workout = SimulatedWorkout(SQUAT)
        workout.reps(1, repSeconds = 0.9) { d, _ -> squatTo(80.0, d) }
        workout.reps(1, repSeconds = 2.5) { d, _ -> squatTo(80.0, d) }
        assertEquals(Verdict.PERFECT, workout.lastFrame?.justFinished?.verdict)
    }
}
