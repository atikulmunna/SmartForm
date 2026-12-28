package com.app.smartform.hand

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** One plane of a camera frame: brightness, or one of the two colours at half the size. */
class Plane(val buffer: ByteBuffer, val rowStride: Int, val pixelStride: Int)

/**
 * A copy of a camera frame, turned upright and converted from YUV to RGBA. Every frame reuses
 * the same memory, since it would otherwise take over a megabyte each time.
 */
class UprightPicture {
    var width = 0; private set
    var height = 0; private set

    /** The pixels, row by row, four bytes each: red, green, blue, and opaque. */
    var buffer: ByteBuffer = ByteBuffer.allocateDirect(0); private set

    private var pixels = IntArray(0)
    private var yRow = ByteArray(0)
    private var uRow = ByteArray(0)
    private var vRow = ByteArray(0)

    /** @param rotation how far to turn the frame clockwise, in degrees, until it is upright. */
    fun copy(y: Plane, u: Plane, v: Plane, frameWidth: Int, frameHeight: Int, rotation: Int) {
        val sideways = rotation == 90 || rotation == 270
        width = if (sideways) frameHeight else frameWidth
        height = if (sideways) frameWidth else frameHeight
        if (pixels.size != width * height) {
            pixels = IntArray(width * height)
            buffer = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.LITTLE_ENDIAN)
            yRow = ByteArray(frameWidth * y.pixelStride)
            uRow = ByteArray(frameWidth * u.pixelStride)
            vRow = ByteArray(frameWidth * v.pixelStride)
        }

        for (row in 0 until frameHeight) {
            y.readRow(row, frameWidth, yRow)
            if (row % 2 == 0) {
                u.readRow(row / 2, (frameWidth + 1) / 2, uRow)
                v.readRow(row / 2, (frameWidth + 1) / 2, vRow)
            }
            // Where this row starts in the upright picture, and which way it runs.
            var at: Int
            val step: Int
            when (rotation) {
                90 -> { at = frameHeight - 1 - row; step = width }
                180 -> { at = (frameHeight - row) * width - 1; step = -1 }
                270 -> { at = (frameWidth - 1) * width + row; step = -width }
                else -> { at = row * width; step = 1 }
            }
            for (column in 0 until frameWidth) {
                val light = (yRow[column * y.pixelStride].toInt() and 0xFF) shl 16
                val blue = (uRow[column / 2 * u.pixelStride].toInt() and 0xFF) - 128
                val red = (vRow[column / 2 * v.pixelStride].toInt() and 0xFF) - 128
                val r = toByte(light + 91_881 * red)
                val g = toByte(light - 22_554 * blue - 46_802 * red)
                val b = toByte(light + 116_130 * blue)
                pixels[at] = OPAQUE or (b shl 16) or (g shl 8) or r
                at += step
            }
        }
        buffer.asIntBuffer().put(pixels)
    }

    private fun Plane.readRow(row: Int, values: Int, into: ByteArray) {
        // A view of its own: the body model reads the same frame.
        val view = buffer.duplicate()
        view.position(row * rowStride)
        view.get(into, 0, (values - 1) * pixelStride + 1)
    }

    /** From 16 bits after the point to a whole number from 0 to 255. */
    private fun toByte(value: Int): Int = ((value + 32_768) shr 16).coerceIn(0, 255)

    private companion object {
        const val OPAQUE = 0xFF shl 24
    }
}
