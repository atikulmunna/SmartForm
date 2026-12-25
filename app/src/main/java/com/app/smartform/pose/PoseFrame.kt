package com.app.smartform.pose

import android.graphics.Rect

data class PosePoint(
    val x: Float,
    val y: Float,
    val inFrameLikelihood: Float,
    /** Depth, in about the same scale as [x]. Smaller is closer to the camera. Only recorded so far. */
    val z: Float = 0f
)

data class PoseFrame(
    val imageWidth: Int,
    val imageHeight: Int,
    val cropRect: Rect,
    val rotationDegrees: Int,
    val isFrontCamera: Boolean,
    val points: Map<Int, PosePoint>
)
