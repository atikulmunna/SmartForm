package com.app.smartform.ui.workout

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.smartform.guide.Guide
import com.app.smartform.ui.theme.Charcoal600
import com.app.smartform.ui.theme.Charcoal800
import com.app.smartform.ui.theme.Charcoal900
import com.app.smartform.ui.theme.InkHigh
import com.app.smartform.ui.theme.InkMuted
import com.app.smartform.ui.theme.NeonLime

/**
 * What the card shows.
 *
 * @param hold    how far the person has held the gesture themselves, from 0 to 1.
 * @param managed true once they held a taught gesture long enough.
 */
data class GuidePage(
    val guide: Guide,
    val index: Int,
    val count: Int,
    val withHands: Boolean,
    val hold: () -> Float = { 0f },
    val managed: Boolean = false
) {
    val isLast get() = index == count - 1
}

/** The floating "how to" card over the dimmed camera. Closed when [page] is null. */
@Composable
fun GuideCard(page: GuidePage?, onNext: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    var last by remember { mutableStateOf(page) }
    if (page != null) last = page // stays on screen while the card leaves

    AnimatedVisibility(page != null, modifier, enter = fadeIn(tween(220)), exit = fadeOut(tween(180))) {
        val shown = last ?: return@AnimatedVisibility
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .background(Charcoal900.copy(alpha = 0.72f))
                .pointerInput(Unit) {} // the buttons underneath are out of reach
                .safeDrawingPadding()
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            val sideways = maxHeight < 480.dp
            val pictureWidth = if (sideways) maxHeight * GUIDE_ASPECT else minOf(maxWidth, maxHeight * 0.46f * GUIDE_ASPECT)
            Box(
                Modifier
                    .animateEnterExit(
                        enter = scaleIn(spring(0.68f, 380f), initialScale = 0.86f) +
                            slideInVertically(spring(0.72f, 380f)) { it / 8 },
                        exit = scaleOut(tween(180), targetScale = 0.94f)
                    )
                    .widthIn(max = if (sideways) 760.dp else 440.dp)
                    .clip(RoundedCornerShape(32.dp))
                    .background(Charcoal800)
                    .semantics { paneTitle = "How to" }
            ) {
                if (sideways) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Turning(shown) { GuideAnimation(it.guide, Modifier.width(minOf(pictureWidth, 340.dp))) }
                        Words(shown, onNext, Modifier.weight(1f).padding(top = 20.dp, end = 24.dp, bottom = 20.dp))
                    }
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Turning(shown) { GuideAnimation(it.guide, Modifier.width(pictureWidth)) }
                        Words(shown, onNext, Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 24.dp))
                    }
                }
                CloseButton(onClose, Modifier.align(Alignment.TopEnd).padding(8.dp))
            }
        }
    }
}

/** Slides the next page in when the guide changes, and only then. */
@Composable
private fun Turning(page: GuidePage, content: @Composable (GuidePage) -> Unit) {
    AnimatedContent(
        targetState = page,
        contentKey = { it.guide },
        transitionSpec = {
            (fadeIn(tween(220)) + slideInHorizontally(spring(0.78f, Spring.StiffnessMediumLow)) { it / 4 }) togetherWith
                fadeOut(tween(120))
        },
        label = "page"
    ) { content(it) }
}

@Composable
private fun Words(page: GuidePage, onNext: () -> Unit, modifier: Modifier) {
    Column(modifier) {
        Turning(page) { shown ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    shown.guide.title,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = InkHigh,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(Modifier.height(10.dp))
                for (tip in shown.guide.tips) Tip(tip)
                if (shown.withHands) HoldHint(shown)
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (page.count > 1) {
                Dots(page.index, page.count)
                Spacer(Modifier.width(24.dp))
            }
            PillButton(if (page.isLast) "Got it" else "Next", onNext, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Tip(text: String) {
    Row(Modifier.padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val lineHeight = with(LocalDensity.current) { 23.sp.toDp() } // grows with the phone's text size
        Box(Modifier.padding(top = (lineHeight - 7.dp) / 2).size(7.dp).background(NeonLime, CircleShape))
        Text(text, fontSize = 16.sp, lineHeight = 23.sp, color = InkHigh)
    }
}

/** The camera is running behind the card, so a gesture can be practised, or used to go on, right here. */
@Composable
private fun HoldHint(page: GuidePage) {
    val hold = page.hold()
    val holding = hold >= 0.15f
    val color by animateColorAsState(if (holding || page.managed) NeonLime else InkMuted, label = "hint")
    Row(
        Modifier.padding(top = 12.dp).heightIn(min = 28.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            val fill by animateFloatAsState(if (page.managed) 1f else hold, tween(80), label = "hold")
            Canvas(Modifier.size(22.dp)) {
                val stroke = Stroke(3.dp.toPx(), cap = StrokeCap.Round)
                drawCircle(Charcoal600, size.minDimension / 2, style = stroke)
                drawArc(NeonLime, -90f, 360f * fill, false, Offset.Zero, Size(size.width, size.height), style = stroke)
            }
            if (page.managed) Icon(Icons.Rounded.Check, null, tint = NeonLime, modifier = Modifier.size(16.dp))
        }
        Text(
            when {
                page.managed -> "That's it!"
                holding -> "Keep holding"
                page.guide.target != null -> "Try it now, facing your phone"
                else -> "Or pinch and hold to go on"
            },
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            color = color,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
    }
}

@Composable
private fun Dots(index: Int, count: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(count) { i ->
            val width by animateDpAsState(if (i == index) 20.dp else 7.dp, spring(0.6f, Spring.StiffnessMedium), label = "dot")
            Box(
                Modifier
                    .height(7.dp)
                    .width(width)
                    .background(if (i == index) NeonLime else InkMuted.copy(alpha = 0.45f), CircleShape)
            )
        }
    }
}

@Composable
private fun CloseButton(onClose: () -> Unit, modifier: Modifier) {
    Box(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(remember { MutableInteractionSource() }, null, onClickLabel = null, onClick = onClose),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = InkHigh, modifier = Modifier.size(24.dp))
    }
}
