package com.app.smartform.hand

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import kotlin.math.abs

class UprightPictureTest {

    private val picture = UprightPicture()

    /** Red, green and blue of one pixel. */
    private fun rgb(x: Int, y: Int): List<Int> {
        val at = (y * picture.width + x) * 4
        assertEquals("opaque", 255, picture.buffer.get(at + 3).toInt() and 0xFF)
        return (0..2).map { picture.buffer.get(at + it).toInt() and 0xFF }
    }

    /** A plane as phones deliver them: rows padded, and colour values possibly in every second byte. */
    private fun plane(width: Int, height: Int, pixelStride: Int, padding: Int, value: (x: Int, y: Int) -> Int): Plane {
        val rowStride = width * pixelStride + padding
        // The last row has no padding and stops at the last value.
        val buffer = ByteBuffer.allocateDirect(rowStride * (height - 1) + (width - 1) * pixelStride + 1)
        for (y in 0 until height) for (x in 0 until width) buffer.put(y * rowStride + x * pixelStride, value(x, y).toByte())
        return Plane(buffer, rowStride, pixelStride)
    }

    private fun copy(width: Int, height: Int, rotation: Int, pixelStride: Int = 2, padding: Int = 0, light: (Int, Int) -> Int) {
        val grey = plane(width / 2, height / 2, pixelStride, padding) { _, _ -> 128 }
        picture.copy(plane(width, height, 1, padding, light), grey, grey, width, height, rotation)
    }

    @Test
    fun everyRotation_putsEachPixelInItsPlace() {
        // Each pixel has its own brightness: 10 * row + column.
        val width = 6
        val height = 4
        for (pixelStride in listOf(1, 2)) for (padding in listOf(0, 10)) for (rotation in listOf(0, 90, 180, 270)) {
            copy(width, height, rotation, pixelStride, padding) { x, y -> 10 * y + x }
            val sideways = rotation % 180 != 0
            assertEquals(if (sideways) height else width, picture.width)
            assertEquals(if (sideways) width else height, picture.height)
            for (y in 0 until height) for (x in 0 until width) {
                val (upX, upY) = when (rotation) {
                    90 -> height - 1 - y to x
                    180 -> width - 1 - x to height - 1 - y
                    270 -> y to width - 1 - x
                    else -> x to y
                }
                assertEquals("$rotation degrees, pixel $x,$y", List(3) { 10 * y + x }, rgb(upX, upY))
            }
        }
    }

    @Test
    fun colours_comeOutRight() {
        val colours = mapOf(
            Triple(255, 128, 128) to listOf(255, 255, 255),
            Triple(0, 128, 128) to listOf(0, 0, 0),
            Triple(76, 85, 255) to listOf(255, 0, 0),
            Triple(150, 44, 21) to listOf(0, 255, 0),
            Triple(29, 255, 107) to listOf(0, 0, 255)
        )
        for ((yuv, expected) in colours) {
            picture.copy(
                plane(4, 4, 1, 0) { _, _ -> yuv.first },
                plane(2, 2, 2, 0) { _, _ -> yuv.second },
                plane(2, 2, 2, 0) { _, _ -> yuv.third },
                4, 4, 270
            )
            rgb(1, 2).zip(expected).forEach { (got, want) -> assertTrue("$yuv gave ${rgb(1, 2)}", abs(got - want) <= 2) }
        }
    }

    @Test
    fun copying_leavesTheFrameUntouched_andReusesItsMemory() {
        val y = plane(6, 4, 1, 0) { _, _ -> 50 }
        val grey = plane(3, 2, 2, 0) { _, _ -> 128 }
        picture.copy(y, grey, grey, 6, 4, 270)
        val memory = picture.buffer
        picture.copy(y, grey, grey, 6, 4, 270)
        assertSame(memory, picture.buffer)
        assertEquals("the body model reads the same buffer", 0, y.buffer.position())
        assertEquals("ready to be read from the start", 0, memory.position())
    }
}
