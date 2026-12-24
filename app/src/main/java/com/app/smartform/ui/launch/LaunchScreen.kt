package com.app.smartform.ui.launch

import android.animation.ValueAnimator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.app.smartform.ui.theme.Charcoal900
import com.app.smartform.ui.theme.InkHigh

/** Lives as long as the app is in memory, so turning the phone or coming back doesn't replay it. */
private var shown = false

/** True once per cold start, and never when the phone's animations are turned off. */
fun launchIsDue(): Boolean = !shown && ValueAnimator.areAnimatorsEnabled()

/**
 * The logo draws itself and the name rises in. Then the logo's brackets open up to the size of
 * the screen, onto the camera that has been starting underneath. A tap skips ahead to that.
 */
@Composable
fun LaunchScreen(onDone: () -> Unit) {
    var ms by remember { mutableFloatStateOf(0f) }
    val opening by remember { derivedStateOf { ms >= LaunchTiming.OPEN } }
    LaunchedEffect(Unit) {
        shown = true
        var last = withFrameNanos { it }
        while (ms < LaunchTiming.END) {
            val now = withFrameNanos { it }
            // The camera starts at the same time and can hold up a frame. Carry on from there
            // instead of jumping ahead.
            ms += ((now - last) / 1_000_000f).coerceAtMost(MAX_STEP_MS)
            last = now
        }
        onDone()
    }

    val pen = remember { LogoPen() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                // Lets touches through to the app as soon as it is visible.
                if (opening) Modifier
                else Modifier.pointerInput(Unit) { detectTapGestures { ms = maxOf(ms, LaunchTiming.OPEN) } }
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val open = openAt(ms)
            drawRect(Charcoal900, alpha = 1 - open)
            val size = LOGO.toPx()
            val middle = center - Offset(0f, RAISED.toPx())
            // From the logo's own corners to just inside the corners of the screen.
            val reach = Offset(
                (center.x - size * 0.301f - MARGIN.toPx()).coerceAtLeast(0f),
                (center.y - size * 0.31f - MARGIN.toPx()).coerceAtLeast(0f)
            )
            with(pen) { drawLogo(middle, size, ms, open, reach) }
        }
        Text(
            "SmartForm",
            color = InkHigh,
            // A picture more than a text, so it doesn't follow the text size in the settings.
            fontSize = with(LocalDensity.current) { 34.dp.toSp() },
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.02).em,
            modifier = Modifier
                .offset(y = LOGO * 0.32f + 44.dp - RAISED)
                .graphicsLayer {
                    val p = LaunchTiming.name.at(ms)
                    alpha = easeOut(p) * (1 - (openAt(ms) / 0.35f).coerceAtMost(1f))
                    translationY = 28.dp.toPx() * (1 - overshoot(p))
                }
        )
    }
}

private fun openAt(ms: Float): Float =
    ((ms - LaunchTiming.OPEN) / (LaunchTiming.END - LaunchTiming.OPEN)).coerceIn(0f, 1f)

private const val MAX_STEP_MS = 34f // two frames
private val LOGO = 300.dp           // the whole icon; the brackets take up two thirds of it
private val RAISED = 32.dp          // leaves room for the name
private val MARGIN = 28.dp
