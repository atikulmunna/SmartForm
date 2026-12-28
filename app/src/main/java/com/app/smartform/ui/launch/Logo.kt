package com.app.smartform.ui.launch

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform

/** The app icon, sharp at any size: the figure on pure black. */
@Composable
fun Logo(modifier: Modifier = Modifier) {
    Canvas(modifier.clip(RoundedCornerShape(percent = 24)).background(Color.Black)) {
        // Android also cuts a third off the edges of an app icon.
        drawLogo(center, size.minDimension * 1.5f, ms = LaunchTiming.OPEN)
    }
}

/** One part of the logo: when it starts to appear, and how long it takes, in milliseconds. */
internal class Part(val start: Float, val length: Float) {
    val end get() = start + length
    fun at(ms: Float) = ((ms - start) / length).coerceIn(0f, 1f)
}

/** The figure grows from the neck to the hands and from the hips to the feet. */
internal object LaunchTiming {
    val neck = Part(0f, 220f)
    val head = Part(50f, 300f)
    val shoulders = Part(60f, 120f)
    val shoulderDots = Part(150f, 220f)
    val arms = Part(180f, 130f)
    val handDots = Part(280f, 220f)
    val pelvis = Part(140f, 130f)
    val hipDots = Part(240f, 220f)
    val legs = Part(270f, 130f)
    val footDots = Part(370f, 220f)
    val name = Part(340f, 420f)

    val drawing = listOf(
        neck, head, shoulders, shoulderDots, arms, handDots, pelvis, hipDots, legs, footDots, name
    )

    /** The logo is complete and has been still for a moment. The black opens onto the camera. */
    const val OPEN = 940f
    const val END = 1300f
}

/**
 * Draws the figure in units of 1200 x 1200, the same as in res/drawable/ic_launcher_foreground.xml,
 * so that every part can grow.
 *
 * @param size width of the whole icon on screen, in pixels.
 * @param ms   time since the launch began.
 * @param open 0 to 1: the figure comes a little closer and fades.
 */
internal fun DrawScope.drawLogo(center: Offset, size: Float, ms: Float, open: Float = 0f) {
    val visible = 1 - (open / 0.5f).coerceAtMost(1f)
    if (visible <= 0f) return
    withTransform({
        translate(center.x - size / 2, center.y - size / 2)
        scale(size / UNITS, size / UNITS, Offset.Zero)
    }) {
        scale(1f + 0.2f * open, MIDDLE) { drawFigure(ms, visible) }
    }
}

private fun DrawScope.drawFigure(ms: Float, alpha: Float) = with(LaunchTiming) {
    val turn = 180f * easeOut(head.at(ms))
    if (turn > 0f) {
        drawArc(
            GRADIENT, 90f - turn, 2 * turn, false,
            HEAD - Offset(50f, 50f), Size(100f, 100f), alpha, Stroke(LINE)
        )
    }
    for (side in SIDES) {
        line(NECK, SHOULDER.on(side), shoulders.at(ms), alpha)
        line(SHOULDER.on(side), HAND.on(side), arms.at(ms), alpha)
        line(PELVIS, HIP.on(side), pelvis.at(ms), alpha)
        line(HIP.on(side), FOOT.on(side), legs.at(ms), alpha)
        dot(SHOULDER.on(side), 31f, shoulderDots.at(ms), alpha)
        dot(HAND.on(side), 31f, handDots.at(ms), alpha)
        dot(HIP.on(side), 31f, hipDots.at(ms), alpha)
        dot(FOOT.on(side), 26f, footDots.at(ms), alpha)
    }
    dot(NECK, 33f, neck.at(ms), alpha)
}

private fun DrawScope.line(from: Offset, to: Offset, p: Float, alpha: Float) {
    if (p > 0f) drawLine(GRADIENT, from, lerp(from, to, easeOut(p)), LINE, StrokeCap.Round, alpha = alpha)
}

private fun DrawScope.dot(at: Offset, radius: Float, p: Float, alpha: Float) {
    if (p > 0f) drawCircle(GRADIENT, radius * overshoot(p), at, alpha)
}

private const val UNITS = 1200f
private const val LINE = 28f
private val MIDDLE = Offset(600f, 600f)

private val HEAD = Offset(600f, 371f)
private val NECK = Offset(600f, 493f)
private val PELVIS = Offset(600f, 725f)

// The left half. The right half mirrors it.
private val SHOULDER = Offset(438f, 525f)
private val HAND = Offset(352f, 680f)
private val HIP = Offset(438f, 689f)
private val FOOT = Offset(489f, 866f)
private val SIDES = listOf(false, true)
private fun Offset.on(right: Boolean) = if (right) Offset(UNITS - x, y) else this

private val GRADIENT = Brush.verticalGradient(
    0f to Color(0xFFE5FD1E),
    0.2f to Color(0xFFCBFB34),
    0.4f to Color(0xFFC8FB3C),
    0.61f to Color(0xFF96FA66),
    0.67f to Color(0xFF76F07B),
    0.8f to Color(0xFF51E190),
    0.86f to Color(0xFF3BD99D),
    1f to Color(0xFF22D2A7),
    startY = 227f,
    endY = 972f
)

internal fun easeOut(t: Float): Float {
    val left = 1 - t
    return 1 - left * left * left
}

/** Quick start, a little too far, then back. */
internal fun overshoot(t: Float): Float {
    val back = t - 1
    return 1 + 2.7f * back * back * back + 1.7f * back * back
}
