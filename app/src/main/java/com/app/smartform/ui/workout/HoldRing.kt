package com.app.smartform.ui.workout

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.app.smartform.camera.FillCenter
import com.app.smartform.gesture.Gesture
import com.app.smartform.gesture.GestureDetector
import com.app.smartform.hand.HandFrame
import com.app.smartform.ui.theme.NeonLime

/** A ring around the hand that fills while a gesture is held, so it's clear how long to hold. */
@Composable
fun HoldRing(frame: HandFrame?, gesture: Gesture, progress: Float, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        // A gesture seen for a moment is usually a misread.
        if (frame == null || gesture == Gesture.None || progress < 0.15f) return@Canvas
        val points = GestureDetector.activeHand(frame)?.landmarks ?: return@Canvas
        // Thumb and index tips for a pinch, wrist and middle knuckle for a palm.
        val (a, b) = if (gesture == Gesture.Pinch) points[4] to points[8] else points[0] to points[9]
        val center = FillCenter(frame.cropRect, frame.isFrontCamera, size)
            .toView((a.x + b.x) / 2f * frame.imageWidth, (a.y + b.y) / 2f * frame.imageHeight)

        val radius = (if (gesture == Gesture.Pinch) 26.dp else 44.dp).toPx()
        val stroke = Stroke(5.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(Color.White, radius, center, alpha = 0.3f, style = stroke)
        drawArc(
            color = NeonLime,
            startAngle = -90f,
            sweepAngle = 360f * progress,
            useCenter = false,
            topLeft = center - Offset(radius, radius),
            size = Size(radius * 2, radius * 2),
            style = stroke
        )
    }
}
