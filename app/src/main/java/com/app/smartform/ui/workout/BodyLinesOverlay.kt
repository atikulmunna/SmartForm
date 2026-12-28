package com.app.smartform.ui.workout

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.app.smartform.camera.FillCenter
import com.app.smartform.pose.BodyLines
import com.app.smartform.pose.BodyPart
import com.app.smartform.pose.FormIssue
import com.app.smartform.pose.PoseFrame
import com.app.smartform.pose.PoseMath
import com.app.smartform.pose.part
import com.app.smartform.pose.workingPart
import com.app.smartform.reps.ExerciseMode
import com.app.smartform.reps.RepThresholds
import com.app.smartform.ui.theme.Charcoal900
import com.app.smartform.ui.theme.NeonLime
import com.app.smartform.ui.theme.QualityColors
import com.google.mlkit.vision.pose.PoseLandmark
import kotlinx.coroutines.flow.first

/**
 * Traces the body over the camera picture. The limbs doing the work are lime and light up on
 * the way to full depth, the rest is a thin white line, and a part that needs fixing is amber.
 *
 * @param frame read while drawing, so a new frame doesn't recompose anything.
 */
@Composable
fun BodyLinesOverlay(
    frame: () -> PoseFrame?,
    mode: ExerciseMode,
    thresholds: RepThresholds,
    issue: FormIssue?,
    reps: Int,
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    val lines = remember { BodyLines() }
    val latest by rememberUpdatedState(frame)
    var drawnAt by remember { mutableLongStateOf(0L) }

    LaunchedEffect(lines) {
        while (true) {
            var taken = snapshotFlow { latest() }.first { it != null }
            taken?.let(lines::setTarget)
            var lastNanos = withFrameNanos { it }
            var moving = true
            while (moving || latest() !== taken) {
                val next = latest()
                if (next !== taken) {
                    taken = next
                    next?.let(lines::setTarget)
                }
                withFrameNanos { nanos ->
                    moving = lines.step((nanos - lastNanos) / 1_000_000f)
                    lastNanos = nanos
                    drawnAt = nanos
                }
            }
            // Nothing moves any more, so stop redrawing until the camera sends something new.
            snapshotFlow { latest() }.first { it !== taken }
        }
    }

    // A counted rep sends a short pulse of light through the working limbs.
    val pulse = remember { Animatable(0f) }
    LaunchedEffect(reps) {
        if (reps == 0) return@LaunchedEffect
        pulse.snapTo(1f)
        pulse.animateTo(0f, tween(450, easing = FastOutSlowInEasing))
    }

    val shown by animateFloatAsState(if (visible) 1f else 0f, tween(250), label = "lines")
    val counting by animateFloatAsState(if (issue == null) 1f else 0f, tween(200), label = "counting")
    val marked = issue?.part
    val path = remember { Path() }

    Canvas(modifier) {
        // Reading this here redraws the lines without recomposing anything.
        if (drawnAt == 0L || shown == 0f) return@Canvas
        val f = latest() ?: return@Canvas
        val place = FillCenter(f.cropRect, f.isFrontCamera, size)

        fun at(type: Int): Offset = lines.joint(type).let { place.toView(it.x, it.y) }
        fun alpha(vararg types: Int): Float = types.minOf { lines.joint(it).alpha } * shown

        fun quiet(part: BodyPart, from: Offset, to: Offset, alpha: Float) {
            if (part == marked) {
                glowLine(from, to, QualityColors.Shallow, alpha, core = 6.dp.toPx(), glow = 20.dp.toPx())
            } else {
                drawLine(Charcoal900, from, to, 5.dp.toPx(), StrokeCap.Round, alpha = 0.25f * alpha)
                drawLine(Color.White, from, to, 2.5.dp.toPx(), StrokeCap.Round, alpha = 0.6f * alpha)
            }
        }

        val leftShoulder = at(PoseLandmark.LEFT_SHOULDER)
        val rightShoulder = at(PoseLandmark.RIGHT_SHOULDER)
        val leftHip = at(PoseLandmark.LEFT_HIP)
        val rightHip = at(PoseLandmark.RIGHT_HIP)
        val shoulders = alpha(PoseLandmark.LEFT_SHOULDER, PoseLandmark.RIGHT_SHOULDER)
        val hips = alpha(PoseLandmark.LEFT_HIP, PoseLandmark.RIGHT_HIP)
        quiet(BodyPart.SHOULDERS, leftShoulder, rightShoulder, shoulders)
        quiet(BodyPart.HIPS, leftHip, rightHip, hips)
        quiet(BodyPart.SPINE, (leftShoulder + rightShoulder) / 2f, (leftHip + rightHip) / 2f, minOf(shoulders, hips))

        // Working limbs last, so they lie on top.
        for (part in listOf(BodyPart.ARMS, BodyPart.LEGS).sortedBy { it == mode.workingPart }) {
            val working = part == mode.workingPart
            for (right in listOf(false, true)) {
                val (a, b, c) = limb(part, right)
                // Curls need both arms on screen, since each one is counted.
                val side = if (working && mode == ExerciseMode.CURL) 1f else lines.sideAlpha(right)
                val upper = alpha(a, b) * side
                val lower = alpha(b, c) * side
                val pa = at(a)
                val pb = at(b)
                val pc = at(c)
                if (!working) {
                    quiet(part, pa, pb, upper)
                    quiet(part, pb, pc, lower)
                    continue
                }

                val angle = PoseMath.angleDeg(pa.x, pa.y, pb.x, pb.y, pc.x, pc.y)
                val depth = thresholds.depthOf(angle).toFloat().coerceIn(0f, 1f) * counting
                val lit = ((depth - 0.8f) / 0.2f).coerceIn(0f, 1f)
                val color = lerp(Color.White, lerp(NeonLime, FullDepth, lit), counting)
                val glow = (12.dp + 14.dp * depth + 16.dp * pulse.value).toPx()
                if (minOf(upper, lower) > 0.98f) {
                    // One path, so the two halves don't overlap at the joint.
                    path.rewind()
                    path.moveTo(pa.x, pa.y)
                    path.lineTo(pb.x, pb.y)
                    path.lineTo(pc.x, pc.y)
                    glowPath(path, color, core = 5.dp.toPx(), glow)
                } else {
                    glowLine(pa, pb, color, upper, core = 5.dp.toPx(), glow)
                    glowLine(pb, pc, color, lower, core = 5.dp.toPx(), glow)
                }
                joint(pa, color, upper)
                joint(pb, color, maxOf(upper, lower))
                joint(pc, color, lower)
            }
        }
    }
}

private val FullDepth = Color(0xFFEAFFB3)

private fun limb(part: BodyPart, right: Boolean): Triple<Int, Int, Int> {
    val joints = if (right) BodyLines.RIGHT else BodyLines.LEFT
    val first = if (part == BodyPart.ARMS) 0 else 3
    return Triple(joints[first], joints[first + 1], joints[first + 2])
}

private fun DrawScope.glowPath(path: Path, color: Color, core: Float, glow: Float) {
    fun stroke(width: Float) = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)
    drawPath(path, color, alpha = 0.22f, style = stroke(glow))
    drawPath(path, Charcoal900, alpha = 0.3f, style = stroke(core * 1.7f)) // keeps it visible on white
    drawPath(path, color, style = stroke(core))
}

private fun DrawScope.glowLine(from: Offset, to: Offset, color: Color, alpha: Float, core: Float, glow: Float) {
    if (alpha <= 0f) return
    drawLine(color, from, to, glow, StrokeCap.Round, alpha = 0.22f * alpha)
    drawLine(Charcoal900, from, to, core * 1.7f, StrokeCap.Round, alpha = 0.3f * alpha)
    drawLine(color, from, to, core, StrokeCap.Round, alpha = alpha)
}

private fun DrawScope.joint(at: Offset, color: Color, alpha: Float) {
    if (alpha <= 0f) return
    drawCircle(color, 8.dp.toPx(), at, alpha = alpha)
    drawCircle(Charcoal900, 4.5.dp.toPx(), at, alpha = alpha)
}
