package com.app.smartform.ui.summary

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.smartform.exercise.ExerciseMode
import com.app.smartform.reps.RepQuality
import com.app.smartform.session.SessionStats
import com.app.smartform.ui.theme.Charcoal700
import com.app.smartform.ui.theme.Charcoal900
import com.app.smartform.ui.theme.InkHigh
import com.app.smartform.ui.theme.InkMuted
import com.app.smartform.ui.theme.NeonLime
import com.app.smartform.ui.theme.QualityColors
import com.app.smartform.ui.workout.BigNumber
import com.app.smartform.ui.workout.CueTone
import com.app.smartform.ui.workout.PillButton
import kotlinx.coroutines.withTimeoutOrNull

/**
 * How the set went: the count, the depth of each rep, and one piece of advice.
 * The count stays exactly where it was during the set.
 */
@Composable
fun SummaryScreen(stats: SessionStats, mode: ExerciseMode, onBack: () -> Unit, onDone: () -> Unit) {
    val reps = stats.repTimeline
    val advice = remember(reps, mode) { adviceFor(reps, mode) }

    // Kept out here, because the upright and sideways layouts don't share what is inside them.
    var risen by rememberSaveable { mutableStateOf(false) }
    var showDetails by rememberSaveable { mutableStateOf(false) }

    Surface(Modifier.fillMaxSize(), color = Charcoal900) {
        BoxWithConstraints(
            Modifier
                .safeDrawingPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp)
        ) {
            if (maxHeight < 480.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                            Count(stats.reps, mode, compact = true)
                            AdviceText(advice, Modifier.padding(vertical = 20.dp))
                        }
                        Buttons(onBack, onDone)
                    }
                    val scroll = rememberScrollState()
                    Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(scroll)) {
                        RepBars(reps, mode, height = 150.dp, risen, onRisen = { risen = true })
                        Details(stats, showDetails, { showDetails = it }, scroll, Modifier.padding(top = 12.dp))
                    }
                }
            } else {
                // On a small phone the bars give way, so the advice still fits without scrolling.
                val bars = (maxHeight - 500.dp).coerceIn(96.dp, 190.dp)
                Column {
                    val scroll = rememberScrollState()
                    Column(Modifier.weight(1f).verticalScroll(scroll)) {
                        Count(stats.reps, mode, compact = false)
                        RepBars(
                            reps, mode, height = bars, risen, onRisen = { risen = true },
                            Modifier.padding(top = 28.dp)
                        )
                        AdviceText(advice, Modifier.padding(top = 36.dp))
                        Details(
                            stats, showDetails, { showDetails = it }, scroll,
                            Modifier.padding(top = 20.dp, bottom = 16.dp)
                        )
                    }
                    Buttons(onBack, onDone, Modifier.align(Alignment.CenterHorizontally))
                }
            }
        }
    }
}

@Composable
private fun Count(reps: Int, mode: ExerciseMode, compact: Boolean) {
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        BigNumber("$reps", compact)
        Spacer(Modifier.height(12.dp))
        Text(exerciseNoun(mode, reps), fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Medium, color = InkHigh)
    }
}

@Composable
private fun AdviceText(advice: Advice, modifier: Modifier) {
    Column(modifier.widthIn(max = 480.dp)) {
        Text(
            advice.title,
            fontSize = 26.sp,
            lineHeight = 34.sp,
            fontWeight = FontWeight.Medium,
            color = when (advice.tone) {
                CueTone.GOOD -> NeonLime
                CueTone.FIX -> QualityColors.Shallow
                CueTone.PLAIN -> InkHigh
            }
        )
        Text(advice.text, fontSize = 17.sp, lineHeight = 26.sp, color = InkHigh, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun Buttons(onBack: () -> Unit, onDone: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.padding(top = 12.dp).widthIn(max = 480.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PillButton("Back", onBack, Modifier.weight(1f), primary = false, quietColor = Charcoal700)
        PillButton("Done", onDone, Modifier.weight(1.6f))
    }
}

/** The numbers most people don't need. Closed until asked for. */
@Composable
private fun Details(
    stats: SessionStats,
    open: Boolean,
    onOpen: (Boolean) -> Unit,
    scroll: ScrollState,
    modifier: Modifier
) {
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "arrow")
    LaunchedEffect(open) {
        if (!open) return@LaunchedEffect
        // Follow the numbers down as they unfold.
        withTimeoutOrNull(600) { snapshotFlow { scroll.maxValue }.collect { scroll.scrollTo(it) } }
    }
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .clickable(role = Role.Button) { onOpen(!open) }
                .heightIn(min = 52.dp)
                .semantics { stateDescription = if (open) "Open" else "Closed" },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Details", fontSize = 17.sp, color = InkMuted)
            Icon(Icons.Rounded.ExpandMore, null, Modifier.padding(start = 4.dp).rotate(turn), tint = InkMuted)
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                val times = stats.repTimeline.map(RepQuality::tempoMs).filter { it > 0 }
                Trend("Average score", "${stats.avgScore}", stats.repTimeline.map { it.score.toFloat() }, top = 100f)
                if (times.isNotEmpty()) {
                    Trend(
                        "Time under tension",
                        "${seconds(times.average().toLong())} per rep",
                        times.map { it.toFloat() },
                        top = times.max().toFloat()
                    )
                }
            }
        }
    }
}

/** One number, and how it changed from the first rep to the last. The line starts at zero. */
@Composable
private fun Trend(name: String, value: String, points: List<Float>, top: Float) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(name, Modifier.weight(1f), fontSize = 17.sp, color = InkHigh)
            Text(value, fontSize = 17.sp, fontWeight = FontWeight.Medium, color = InkHigh)
        }
        if (points.size < 2) return@Column
        Canvas(Modifier.fillMaxWidth().padding(top = 12.dp).height(44.dp)) {
            val edge = 5.dp.toPx()
            fun at(i: Int) = Offset(
                edge + (size.width - 2 * edge) * i / points.lastIndex,
                edge + (size.height - 2 * edge) * (1 - points[i] / top)
            )
            drawLine(InkMuted.copy(alpha = 0.3f), Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
            val line = Path().apply {
                moveTo(at(0).x, at(0).y)
                for (i in 1..points.lastIndex) lineTo(at(i).x, at(i).y)
            }
            drawPath(line, InkHigh, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawCircle(Charcoal900, 6.dp.toPx(), at(points.lastIndex))
            drawCircle(InkHigh, 4.dp.toPx(), at(points.lastIndex))
        }
    }
}
