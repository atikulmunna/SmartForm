package com.app.smartform.ui.launch

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform

/** The complete logo, sharp at any size. */
@Composable
fun Logo(modifier: Modifier = Modifier) {
    val pen = remember { LogoPen() }
    Canvas(modifier) { with(pen) { drawLogo(center, size.minDimension, ms = LaunchTiming.OPEN) } }
}

/** One part of the logo: when it starts to appear, and how long it takes, in milliseconds. */
internal class Part(val start: Float, val length: Float) {
    val end get() = start + length
    fun at(ms: Float) = ((ms - start) / length).coerceIn(0f, 1f)
}

/** The figure grows from the neck to the hands and from the hips to the feet. */
internal object LaunchTiming {
    val brackets = Part(0f, 300f)
    val neck = Part(140f, 220f)
    val head = Part(190f, 300f)
    val shoulders = Part(200f, 120f)
    val shoulderDots = Part(290f, 220f)
    val arms = Part(320f, 130f)
    val handDots = Part(420f, 220f)
    val pelvis = Part(280f, 130f)
    val hipDots = Part(380f, 220f)
    val legs = Part(410f, 130f)
    val footDots = Part(510f, 220f)
    val floor = Part(560f, 240f)
    val name = Part(480f, 420f)

    val drawing = listOf(
        brackets, neck, head, shoulders, shoulderDots, arms, handDots, pelvis, hipDots, legs, footDots, floor, name
    )

    /** The logo is complete and has been still for a moment. The brackets open onto the camera. */
    const val OPEN = 1080f
    const val END = 1440f
}

/**
 * Draws the logo from lines, measured from the app icon in units of 1200 x 1200, so that every
 * part can grow. Keeps its paths, because this runs on every frame.
 */
internal class LogoPen {

    // Top left, top right, bottom left, bottom right.
    private val brackets = listOf(
        bracket(239f, 227f, 1, 1), bracket(961f, 227f, -1, 1), bracket(239f, 972f, 1, -1), bracket(961f, 972f, -1, -1)
    )
    private val measures = brackets.map { path -> PathMeasure().apply { setPath(path, false) } }
    private val piece = Path()

    private val floor = Path().apply {
        moveTo(365f, 895f)
        quadraticTo(600f, 1010f, 835f, 895f)
    }
    private val floorMeasure = PathMeasure().apply { setPath(floor, false) }

    /**
     * @param size      width of the whole icon on screen, in pixels.
     * @param ms        time since the launch began.
     * @param open      0 to 1: the brackets move out by [reach] and the figure fades.
     * @param reach     how far each bracket travels, in pixels.
     */
    fun DrawScope.drawLogo(center: Offset, size: Float, ms: Float, open: Float = 0f, reach: Offset = Offset.Zero) {
        val unit = size / UNITS
        withTransform({
            translate(center.x - size / 2, center.y - size / 2)
            scale(unit, unit, Offset.Zero)
        }) {
            drawBrackets(ms, open, reach / unit)
            val visible = 1 - (open / 0.35f).coerceAtMost(1f)
            if (visible > 0f) scale(1f + 0.12f * open, MIDDLE) { drawFigure(ms, visible) }
        }
    }

    private fun DrawScope.drawBrackets(ms: Float, open: Float, reach: Offset) {
        val p = LaunchTiming.brackets.at(ms)
        val alpha = (p * 3).coerceAtMost(1f) * (1 - ((open - 0.6f) / 0.4f).coerceIn(0f, 1f))
        if (alpha <= 0f) return
        val out = open * open * (3 - 2 * open)
        // Closes in on the figure, a little too far, and settles: a camera finding its focus.
        scale(1.4f - 0.4f * overshoot(p), MIDDLE) {
            brackets.forEachIndexed { i, whole ->
                val shift = Offset(if (i % 2 == 0) -reach.x else reach.x, if (i < 2) -reach.y else reach.y) * out
                translate(shift.x, shift.y) {
                    drawPath(grown(measures[i], whole, easeOut(p)), GRADIENT, alpha, LINE)
                }
            }
        }
    }

    private fun DrawScope.drawFigure(ms: Float, alpha: Float) = with(LaunchTiming) {
        val glow = head.at(ms) * alpha
        drawCircle(HEAD_GLOW, GLOW, HEAD, alpha = glow)
        drawCircle(HEAD_FILL, 40f, HEAD, alpha = glow)
        val turn = 180f * easeOut(head.at(ms))
        if (turn > 0f) {
            drawArc(
                GRADIENT, 90f - turn, 2 * turn, false,
                HEAD - Offset(50f, 50f), Size(100f, 100f), alpha, Stroke(LINE.width)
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

        val p = floor.at(ms)
        if (p > 0f) drawPath(grown(floorMeasure, this@LogoPen.floor, easeOut(p)), FLOOR, alpha = alpha, style = Stroke(16f))
    }

    private fun DrawScope.line(from: Offset, to: Offset, p: Float, alpha: Float) {
        if (p > 0f) drawLine(GRADIENT, from, lerp(from, to, easeOut(p)), LINE.width, StrokeCap.Round, alpha = alpha)
    }

    private fun DrawScope.dot(at: Offset, radius: Float, p: Float, alpha: Float) {
        if (p > 0f) drawCircle(GRADIENT, radius * overshoot(p), at, alpha)
    }

    /** The middle part of a line, growing to both ends. */
    private fun grown(measure: PathMeasure, whole: Path, p: Float): Path {
        if (p >= 1f) return whole
        val half = measure.length / 2
        piece.reset()
        measure.getSegment(half * (1 - p), half * (1 + p), piece, true)
        return piece
    }

    private companion object {
        const val UNITS = 1200f
        val MIDDLE = Offset(600f, 600f)
        val LINE = Stroke(28f, cap = StrokeCap.Round, join = StrokeJoin.Round)

        val HEAD = Offset(600f, 371f)
        val NECK = Offset(600f, 493f)
        val PELVIS = Offset(600f, 725f)

        // The left half. The right half mirrors it.
        val SHOULDER = Offset(438f, 525f)
        val HAND = Offset(352f, 680f)
        val HIP = Offset(438f, 689f)
        val FOOT = Offset(489f, 866f)
        val SIDES = listOf(false, true)
        fun Offset.on(right: Boolean) = if (right) Offset(UNITS - x, y) else this

        val GRADIENT = Brush.verticalGradient(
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
        val FLOOR = Brush.horizontalGradient(
            0f to Color(0x0033EBBC),
            0.5f to Color(0xFF33EBBC),
            1f to Color(0x0033EBBC),
            startX = 365f,
            endX = 835f
        )
        const val GLOW = 150f
        val HEAD_FILL = Color(0xFF2C3502)
        val HEAD_GLOW = Brush.radialGradient(
            0.4f to Color(0x38E5FD1E),
            0.65f to Color(0x14E5FD1E),
            1f to Color(0x00E5FD1E),
            center = HEAD,
            radius = GLOW
        )

        /** A rounded corner at [x], [y] whose arms point in the direction [sx], [sy]. */
        fun bracket(x: Float, y: Float, sx: Int, sy: Int) = Path().apply {
            val arm = 161f
            val round = 57f
            val bend = round * 0.448f // makes the curve a quarter circle
            moveTo(x, y + sy * arm)
            lineTo(x, y + sy * round)
            cubicTo(x, y + sy * bend, x + sx * bend, y, x + sx * round, y)
            lineTo(x + sx * arm, y)
        }
    }
}

internal fun easeOut(t: Float): Float {
    val left = 1 - t
    return 1 - left * left * left
}

/** Quick start, a little too far, then back. */
internal fun overshoot(t: Float): Float {
    val back = t - 1
    return 1 + 2.7f * back * back * back + 1.7f * back * back
}
