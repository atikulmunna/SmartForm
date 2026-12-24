package com.app.smartform.ui.summary

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.smartform.reps.ExerciseMode
import com.app.smartform.reps.RepQuality
import com.app.smartform.reps.RepRating
import com.app.smartform.ui.theme.InkHigh
import com.app.smartform.ui.theme.InkMuted
import com.app.smartform.ui.theme.QualityColors
import java.util.Locale

/**
 * One bar per rep, as high as the rep was deep, up to the full-depth line.
 * Tapping a bar shows that rep's numbers in place of the legend.
 *
 * @param risen false lets the bars rise once, then calls [onRisen].
 */
@Composable
fun RepBars(
    reps: List<RepQuality>,
    mode: ExerciseMode,
    height: Dp,
    risen: Boolean,
    onRisen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rise = remember { Animatable(if (risen) 1f else 0f) }
    val stagger = (reps.size * 45).coerceAtMost(600)
    LaunchedEffect(Unit) {
        rise.animateTo(1f, tween(BAR_MS + stagger, delayMillis = 120, easing = LinearEasing))
        onRisen()
    }
    var picked by rememberSaveable { mutableStateOf<Int?>(null) }

    Column(modifier) {
        Text(
            if (mode == ExerciseMode.CURL) "Full curl" else "Full depth",
            color = InkMuted,
            fontSize = 14.sp,
            modifier = Modifier.align(Alignment.End)
        )
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val slot = (maxWidth / reps.size.coerceAtLeast(1)).coerceAtMost(36.dp)
            val gap = (slot * 0.25f).coerceAtMost(6.dp)
            Column {
                Canvas(
                    Modifier
                        .fillMaxWidth()
                        .height(height)
                        .semantics { contentDescription = "Depth of each rep. ${totals(reps)}" }
                        .pointerInput(reps) {
                            detectTapGestures { at ->
                                val i = (at.x / slot.toPx()).toInt()
                                picked = i.takeIf { it in reps.indices && it != picked }
                            }
                        }
                ) {
                    val target = 10.dp.toPx() // room above the line for the bounce
                    val step = slot.toPx()
                    val barWidth = step - gap.toPx()
                    val round = CornerRadius((barWidth / 2).coerceAtMost(6.dp.toPx()))
                    val elapsed = rise.value * (BAR_MS + stagger)

                    reps.forEachIndexed { i, rep ->
                        val start = if (reps.size < 2) 0f else stagger * i / (reps.size - 1f)
                        val grown = overshoot(((elapsed - start) / BAR_MS).coerceIn(0f, 1f))
                        val barHeight = (size.height - target) * rep.depthPct / 100f * grown
                        val bar = Rect(Offset(i * step, size.height - barHeight), Size(barWidth, barHeight))
                        drawPath(
                            Path().apply { addRoundRect(RoundRect(bar, topLeft = round, topRight = round)) },
                            color = QualityColors.of(rep.rating),
                            alpha = if (picked == null || picked == i) 1f else 0.3f
                        )
                    }
                    drawLine(
                        InkHigh.copy(alpha = 0.6f),
                        Offset(0f, target),
                        Offset(size.width, target),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
                    )
                }
                if (reps.size > 1) {
                    Row(
                        Modifier.width(slot * reps.size - gap).padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("1", color = InkMuted, fontSize = 14.sp)
                        Text("${reps.size}", color = InkMuted, fontSize = 14.sp, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
        Legend(reps, picked?.takeIf { it in reps.indices }, Modifier.padding(top = 12.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend(reps: List<RepQuality>, picked: Int?, modifier: Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        if (picked != null) {
            LegendItem(reps[picked].rating, "Rep ${picked + 1}: ${describe(reps[picked])}")
        } else {
            for (rating in RepRating.entries) {
                val count = reps.count { it.rating == rating }
                if (count > 0) LegendItem(rating, "${label(rating)} $count")
            }
        }
    }
}

@Composable
private fun LegendItem(rating: RepRating, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(10.dp).background(QualityColors.of(rating), CircleShape))
        Text(text, color = InkHigh, fontSize = 16.sp)
    }
}

private fun label(rating: RepRating) = when (rating) {
    RepRating.GOOD -> "Good"
    RepRating.SHALLOW -> "Shallow"
    RepRating.TOO_FAST -> "Too fast"
}

private fun totals(reps: List<RepQuality>): String = RepRating.entries
    .map { rating -> rating to reps.count { it.rating == rating } }
    .filter { (_, count) -> count > 0 }
    .joinToString { (rating, count) -> "$count ${label(rating).lowercase()}" }

private fun describe(rep: RepQuality): String = "${rep.depthPct}% depth, ${seconds(rep.tempoMs)}"

fun seconds(ms: Long): String = String.format(Locale.US, "%.1f s", ms / 1000.0)

private const val BAR_MS = 420

/** Quick start, a little too far, then back. */
private fun overshoot(t: Float): Float {
    val back = t - 1
    return 1 + 2.2f * back * back * back + 1.2f * back * back
}
