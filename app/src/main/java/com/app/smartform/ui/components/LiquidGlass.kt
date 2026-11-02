package com.app.smartform.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.app.smartform.ui.theme.Charcoal800
import com.app.smartform.ui.theme.Charcoal900
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild

/**
 * Frosted "liquid glass" surface. Whatever is drawn behind it inside a `Modifier.haze(hazeState)`
 * layout (the live camera feed and overlays) shows through blurred, under a light charcoal tint
 * that keeps text readable, a soft diagonal sheen, and a bright hairline edge.
 *
 * The blur needs Android 12+ (RenderEffect). Older devices get a denser flat tint instead.
 */
fun Modifier.liquidGlass(hazeState: HazeState, shape: Shape): Modifier = this
    .hazeChild(state = hazeState, shape = shape, style = GlassStyle)
    .background(GlassSheen, shape)
    .border(width = 1.dp, brush = GlassEdge, shape = shape)

private val GlassStyle = HazeStyle(
    backgroundColor = Charcoal900,
    tint = HazeTint(Charcoal900.copy(alpha = 0.50f)),
    blurRadius = 22.dp,
    noiseFactor = 0.06f,
    fallbackTint = HazeTint(Charcoal800.copy(alpha = 0.82f)),
)

// Light catching the top-left of the pane, fading out across the middle.
private val GlassSheen = Brush.linearGradient(
    0f to Color.White.copy(alpha = 0.14f),
    0.45f to Color.White.copy(alpha = 0.03f),
    1f to Color.White.copy(alpha = 0.06f),
    start = Offset.Zero,
    end = Offset.Infinite,
)

// Brighter on the lit corners, nearly invisible in between.
private val GlassEdge = Brush.linearGradient(
    0f to Color.White.copy(alpha = 0.50f),
    0.5f to Color.White.copy(alpha = 0.08f),
    1f to Color.White.copy(alpha = 0.28f),
    start = Offset.Zero,
    end = Offset.Infinite,
)
