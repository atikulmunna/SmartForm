package com.app.smartform.guide

import com.app.smartform.guide.Guide.Companion.PALM
import com.app.smartform.guide.Guide.Companion.PINCH
import com.app.smartform.exercise.ExerciseMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class GuideTest {

    private val CURL = ExerciseMode.CURL.guide
    private val SQUAT = ExerciseMode.SQUAT.guide
    private val PUSHUP = ExerciseMode.PUSHUP.guide

    @Test
    fun `the first time teaches both gestures and then the exercise`() {
        assertEquals(listOf(PINCH, PALM, CURL), Guide.due(ExerciseMode.CURL, emptySet(), withHands = true))
    }

    @Test
    fun `closing the gestures still leaves the exercise to be shown`() {
        val first = Guide.due(ExerciseMode.CURL, emptySet(), withHands = true)
        val closedOnPinch = Guide.seenWhenClosed(first, index = 0).toSet()
        assertEquals(setOf(PINCH, PALM), closedOnPinch)
        assertEquals(listOf(CURL), Guide.due(ExerciseMode.CURL, closedOnPinch, withHands = true))

        val closedOnCurl = closedOnPinch + Guide.seenWhenClosed(listOf(CURL), index = 0)
        assertEquals(emptyList<Guide>(), Guide.due(ExerciseMode.CURL, closedOnCurl, withHands = true))
        assertEquals("read to the end", first, Guide.seenWhenClosed(first, index = 2))
    }

    @Test
    fun `another exercise shows only its own guide, once`() {
        val seen = setOf(PINCH, PALM, CURL)
        assertEquals(emptyList<Guide>(), Guide.due(ExerciseMode.CURL, seen, withHands = true))
        assertEquals(listOf(SQUAT), Guide.due(ExerciseMode.SQUAT, seen, withHands = true))
        assertEquals(listOf(PUSHUP), Guide.due(ExerciseMode.PUSHUP, seen + SQUAT, withHands = true))
    }

    @Test
    fun `gestures are left out while the phone can't see hands`() {
        assertEquals(listOf(SQUAT), Guide.due(ExerciseMode.SQUAT, emptySet(), withHands = false))
        assertEquals(listOf(SQUAT), Guide.help(ExerciseMode.SQUAT, withHands = false))
    }

    @Test
    fun `help starts with the chosen exercise`() {
        assertEquals(listOf(PUSHUP, PINCH, PALM), Guide.help(ExerciseMode.PUSHUP, withHands = true))
    }

    @Test
    fun `a movement goes out, waits, comes back and rests`() {
        val m = GuideMotion(frames = 11, outMs = 1000, holdMs = 200, backMs = 500, restMs = 300)
        assertEquals(0, m.frameAt(0))
        assertEquals(5, m.frameAt(500))
        assertEquals(10, m.frameAt(1000))
        assertEquals(10, m.frameAt(1199))
        assertEquals(5, m.frameAt(1450))
        assertEquals(0, m.frameAt(1700))
        assertEquals(0, m.frameAt(1999))
        assertEquals("the loop starts again", 5, m.frameAt(2500))
    }

    @Test
    fun `the ring fills only while the gesture is held`() {
        val m = GuideMotion(frames = 11, outMs = 500, holdMs = 1500, backMs = 300, restMs = 700, ringMs = 1000)
        assertEquals(0f, m.ringAt(400), 0f)
        assertEquals(0.5f, m.ringAt(1000), 0.001f)
        assertEquals(1f, m.ringAt(1600), 0f)
        assertEquals(1f, m.ringAt(1999), 0f)
        assertEquals("gone as soon as the hand opens", 0f, m.ringAt(2000), 0f)
        assertEquals(0, m.timesDone(1499))
        assertEquals(1, m.timesDone(1500))
        assertEquals("doesn't change between loops", 1, m.timesDone(3000))
        assertEquals(2, m.timesDone(4500))
    }

    @Test
    fun `guides are found again by the key they are saved with`() {
        // The keys that 1.1.0 saved.
        assertEquals(listOf("pinch", "palm", "curl", "squat", "pushup"), Guide.all.map { it.key })
        for (guide in Guide.all) assertEquals(guide, Guide.withKey(guide.key))
        assertEquals(null, Guide.withKey("something from a newer version"))
    }

    @Test
    fun `every guide has all its pictures and none are left over`() {
        for (guide in Guide.all) {
            val folder = listOf("src/main/assets/guide", "app/src/main/assets/guide").map { File(it, guide.key) }.first { it.exists() }
            val expected = List(guide.motion.frames) { "%02d.webp".format(it) }
            assertEquals(guide.key, expected, folder.list().orEmpty().filter { !it.startsWith(".") }.sorted())
        }
    }

    @Test
    fun `no picture is skipped on a 60 Hz screen, so movements look smooth`() {
        for (guide in Guide.all) {
            val steps = (0L..guide.motion.loopMs step 16).map { guide.motion.frameAt(it) }.zipWithNext { a, b -> kotlin.math.abs(a - b) }
            assertTrue("${guide.key} jumps ${steps.max()}", steps.max() <= 1)
        }
    }
}
