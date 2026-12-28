package com.app.smartform.ui.workout

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.smartform.gesture.Gesture
import com.app.smartform.exercise.ExerciseMode
import com.app.smartform.guide.Guide
import com.app.smartform.ui.theme.Charcoal600
import com.app.smartform.ui.theme.Charcoal800
import com.app.smartform.ui.theme.Charcoal900
import com.app.smartform.ui.theme.NeonLime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.Locale

/** Width divided by height of the pictures. */
const val GUIDE_ASPECT = 640f / 560f

/** The looping demonstration at the top of a guide. */
@Composable
fun GuideAnimation(guide: Guide, modifier: Modifier = Modifier) {
    val assets = LocalContext.current.assets
    val motion = guide.motion
    var picture by remember(guide) { mutableStateOf<ImageBitmap?>(null) }
    var ring by remember(guide) { mutableFloatStateOf(0f) }
    var timesDone by remember(guide) { mutableIntStateOf(0) }

    LaunchedEffect(guide) {
        val pictures = GuidePictures.load(assets, guide) ?: return@LaunchedEffect
        if (currentCoroutineContext()[MotionDurationScale]?.scaleFactor == 0f) {
            // Animations are turned off in the phone's settings: show the end position.
            picture = pictures.decode(motion.frames - 1)
            ring = if (motion.ringMs > 0) 1f else 0f
            return@LaunchedEffect
        }
        var shown = -1
        val start = withFrameMillis { it }
        while (true) {
            val time = withFrameMillis { it } - start
            ring = motion.ringAt(time)
            timesDone = motion.timesDone(time)
            val next = motion.frameAt(time)
            if (next != shown) {
                picture = pictures.decode(next)
                shown = next
            }
        }
    }

    BoxWithConstraints(
        modifier
            .aspectRatio(GUIDE_ASPECT)
            .semantics { contentDescription = guide.picture }
    ) {
        // A soft light behind the person, so dark clothes stand out from the dark card.
        Canvas(Modifier.fillMaxSize()) {
            drawRect(
                Brush.radialGradient(
                    0f to Charcoal600,
                    0.55f to Charcoal600.copy(alpha = 0.45f),
                    1f to Charcoal800.copy(alpha = 0f),
                    center = Offset(size.width * 0.5f, size.height * 0.48f),
                    radius = size.width * 0.52f
                )
            )
        }
        Canvas(
            Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        ) {
            picture?.let {
                drawImage(
                    it,
                    dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                    filterQuality = FilterQuality.Medium
                )
            }
            fadeCutEdges()
        }
        val spot = guide.target?.let(::spotOf) ?: return@BoxWithConstraints
        Canvas(Modifier.fillMaxSize()) { drawHoldRing(spot, ring) }
        Box(
            Modifier
                .align(Alignment.TopStart)
                .offset(x = maxWidth * 0.11f, y = maxHeight * 0.36f)
        ) { Outcome(guide.target, timesDone) }
    }
}

/** What the gesture does in the app: the start button turns to pause, or the exercise changes. */
@Composable
private fun Outcome(gesture: Gesture, timesDone: Int) {
    AnimatedContent(
        targetState = timesDone,
        transitionSpec = {
            (fadeIn(tween(120)) + scaleIn(spring(0.45f, Spring.StiffnessMedium), initialScale = 0.6f)) togetherWith
                fadeOut(tween(100))
        },
        contentAlignment = Alignment.Center,
        label = "outcome"
    ) { done ->
        if (gesture == Gesture.Pinch) {
            Box(
                Modifier.size(64.dp).background(NeonLime, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (done % 2 == 0) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                    contentDescription = null,
                    tint = Charcoal900,
                    modifier = Modifier.size(36.dp)
                )
            }
        } else {
            Text(ExerciseMode.entries.let { it[done % it.size] }.title, color = NeonLime, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

/** Where the ring goes, as a share of the picture's width and height, and its size. */
private class Spot(val x: Float, val y: Float, val radius: Float)

private fun spotOf(gesture: Gesture) =
    if (gesture == Gesture.Pinch) Spot(0.671f, 0.446f, 0.085f) else Spot(0.520f, 0.540f, 0.150f)

private fun DrawScope.drawHoldRing(spot: Spot, progress: Float) {
    if (progress <= 0f) return
    val center = Offset(size.width * spot.x, size.height * spot.y)
    val radius = size.width * spot.radius
    val stroke = Stroke(5.dp.toPx(), cap = StrokeCap.Round)
    drawCircle(Charcoal900, radius, center, alpha = 0.35f, style = Stroke(8.dp.toPx()))
    drawCircle(Color.White, radius, center, alpha = 0.45f, style = stroke)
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

/** Arms and legs run out of some pictures. Fading the last bit looks better than a hard cut. */
private fun DrawScope.fadeCutEdges() {
    drawRect(Brush.verticalGradient(0.86f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
    drawRect(Brush.horizontalGradient(0.84f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
}

/**
 * The pictures of one guide. They stay compressed in memory and are unpacked one at a time into
 * three reused bitmaps: unpacking all of them would take over 40 MB.
 */
private class GuidePictures(private val files: List<ByteArray>) {

    private val spares = arrayOfNulls<Bitmap>(3)
    private var turn = 0

    suspend fun decode(index: Int): ImageBitmap? = withContext(Dispatchers.Default) {
        val bytes = files[index]
        turn = (turn + 1) % spares.size
        val options = BitmapFactory.Options().apply {
            inMutable = true
            inBitmap = spares[turn]
        }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        spares[turn] = bitmap
        bitmap?.asImageBitmap()
    }

    companion object {
        suspend fun load(assets: AssetManager, guide: Guide): GuidePictures? = withContext(Dispatchers.IO) {
            try {
                GuidePictures(
                    List(guide.motion.frames) { i ->
                        assets.open("guide/${guide.key}/%02d.webp".format(Locale.ROOT, i)).use { it.readBytes() }
                    }
                )
            } catch (_: IOException) {
                null // The tips still explain it.
            }
        }
    }
}
