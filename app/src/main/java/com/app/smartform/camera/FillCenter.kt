package com.app.smartform.camera

import android.graphics.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlin.math.max

/**
 * Places a point of the camera image on screen the way PreviewView's FILL_CENTER does: the
 * image covers the whole view and is cropped evenly. The front camera's preview is mirrored.
 */
class FillCenter(private val crop: Rect, private val mirrored: Boolean, private val view: Size) {
    private val width = crop.width().toFloat().coerceAtLeast(1f)
    private val height = crop.height().toFloat().coerceAtLeast(1f)
    private val scale = max(view.width / width, view.height / height)

    fun toView(x: Float, y: Float): Offset {
        val fromLeft = if (mirrored) width - (x - crop.left) else x - crop.left
        return Offset(
            fromLeft * scale + (view.width - width * scale) / 2f,
            (y - crop.top) * scale + (view.height - height * scale) / 2f
        )
    }
}
