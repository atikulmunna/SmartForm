package com.app.smartform.ui.workout

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.app.smartform.BuildConfig
import com.app.smartform.camera.CameraProblem
import com.app.smartform.exercise.ExerciseMode
import com.app.smartform.session.LiveFrame
import com.app.smartform.session.SessionUiState
import com.app.smartform.settings.Settings
import com.app.smartform.update.UpdateState
import com.app.smartform.update.UpdateViewModel
import com.app.smartform.ui.DebugPanel
import com.app.smartform.ui.theme.Charcoal800
import com.app.smartform.ui.theme.Charcoal900
import com.app.smartform.ui.theme.InkHigh
import com.app.smartform.ui.theme.InkMuted
import com.app.smartform.ui.theme.Lexend
import com.app.smartform.ui.theme.NeonLime
import com.app.smartform.ui.theme.QualityColors

/** Text straight on the camera picture. The soft shadow separates it from a bright room. */
val OnCamera = TextStyle(
    fontFamily = Lexend,
    color = InkHigh,
    shadow = Shadow(Charcoal900.copy(alpha = 0.7f), blurRadius = 20f)
)

/** Height of Lexend's digits, as a share of the font size. */
private const val DIGIT_HEIGHT = 0.7f

/** Readable from about two metres. Sized in dp, because larger system text would push it off screen. */
@Composable
fun BigNumber(text: String, compact: Boolean, modifier: Modifier = Modifier, color: Color = InkHigh) {
    val size: Dp = if (compact) 92.dp else 148.dp
    val fontSize = with(LocalDensity.current) { size.toSp() }
    Text(
        text = text,
        style = OnCamera.copy(
            color = color,
            fontSize = fontSize,
            fontWeight = FontWeight.Medium,
            letterSpacing = (-0.05).em
        ),
        maxLines = 1,
        softWrap = false,
        // Takes up only the digits themselves. Fonts add room above and below that would push
        // the text under the number down over the person's face.
        modifier = modifier.layout { measurable, constraints ->
            val text = measurable.measure(constraints)
            val digits = (size * DIGIT_HEIGHT).roundToPx()
            layout(text.width, digits) { text.place(0, digits - text[FirstBaseline]) }
        }
    )
}

/**
 * The rep count, a short [cue], and a smaller [note].
 *
 * @param reps     null hides the number.
 * @param counting false dims the number, because reps don't count until the form is fixed.
 */
@Composable
fun Headline(reps: Int?, counting: Boolean, cue: Cue?, note: String?, compact: Boolean, modifier: Modifier = Modifier) {
    Column(modifier) {
        if (reps != null) {
            RepNumber(reps, counting, compact)
            Spacer(Modifier.height(12.dp))
        }

        AnimatedContent(
            targetState = cue,
            transitionSpec = {
                (fadeIn(tween(160)) + slideInVertically(spring(0.6f, Spring.StiffnessMedium)) { it / 3 })
                    .togetherWith(fadeOut(tween(100)))
                    .using(SizeTransform(clip = false) { _, _ -> snap() })
            },
            label = "cue"
        ) { shown ->
            Text(
                text = shown?.text.orEmpty(),
                style = OnCamera,
                color = when (shown?.tone) {
                    CueTone.GOOD -> NeonLime
                    CueTone.FIX -> QualityColors.Shallow
                    else -> InkHigh
                },
                fontSize = 28.sp,
                lineHeight = 36.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
            )
        }

        AnimatedVisibility(visible = note != null) {
            var text by remember { mutableStateOf(note.orEmpty()) }
            if (note != null) text = note // stays while fading out
            Text(
                text = text,
                style = OnCamera,
                fontSize = 16.sp,
                lineHeight = 23.sp,
                modifier = Modifier.padding(top = 8.dp).widthIn(max = 420.dp)
            )
        }
    }
}

@Composable
private fun RepNumber(reps: Int, counting: Boolean, compact: Boolean) {
    val pop = remember { Animatable(1f) }
    var last by remember { mutableIntStateOf(reps) }
    LaunchedEffect(reps) {
        val counted = reps > last
        last = reps
        if (!counted) return@LaunchedEffect
        pop.snapTo(1.2f)
        pop.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 420f))
    }
    val strength by animateFloatAsState(if (counting) 1f else 0.45f, tween(200), label = "counting")
    BigNumber(
        text = reps.toString(),
        compact = compact,
        modifier = Modifier
            .graphicsLayer {
                transformOrigin = TransformOrigin(0f, 0.6f)
                scaleX = pop.value
                scaleY = pop.value
                alpha = strength
            }
            .semantics { contentDescription = repCount(reps) }
    )
}

fun repCount(reps: Int) = if (reps == 1) "1 rep" else "$reps reps"

/** How deep this rep is right now. Full at the target, and it lights up there. */
@Composable
fun DepthBar(depth: () -> Float, fillsUp: Boolean, modifier: Modifier = Modifier) {
    val shown by animateFloatAsState(
        depth().coerceIn(0f, 1f),
        spring(stiffness = Spring.StiffnessMedium),
        label = "depth"
    )
    Box(
        modifier
            .fillMaxHeight()
            .width(24.dp)
            .drawBehind {
                val width = 8.dp.toPx()
                val left = size.width - width
                val round = CornerRadius(width / 2)
                val lit = ((shown - 0.85f) / 0.15f).coerceIn(0f, 1f)
                val color = lerp(NeonLime, Color.White, lit * 0.3f)
                val filled = size.height * shown
                val top = if (fillsUp) size.height - filled else 0f

                drawRoundRect(Charcoal900, Offset(left, 0f), Size(width, size.height), round, alpha = 0.35f)
                drawRoundRect(Color.White, Offset(left, 0f), Size(width, size.height), round, alpha = 0.25f)
                if (lit > 0f) {
                    val spread = 5.dp.toPx()
                    drawRoundRect(
                        color,
                        Offset(left - spread, top - spread),
                        Size(width + 2 * spread, filled + 2 * spread),
                        CornerRadius(width / 2 + spread),
                        alpha = 0.28f * lit
                    )
                }
                drawRoundRect(color, Offset(left, top), Size(width, filled), round)
                val mark = 3.dp.toPx()
                val edge = 1.5.dp.toPx() // a dark rim, so the mark shows on a light wall
                val target = if (fillsUp) 0f else size.height - mark
                drawRoundRect(
                    Charcoal900,
                    Offset(-edge, target - edge),
                    Size(size.width + 2 * edge, mark + 2 * edge),
                    round,
                    alpha = 0.5f
                )
                drawRoundRect(InkHigh, Offset(0f, target), Size(size.width, mark), round)
            }
    )
}

/** Shrinks a little while pressed. */
@Composable
private fun Modifier.pressable(source: MutableInteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.92f else 1f,
        spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium),
        label = "press"
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun RoundButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .pressable(source)
            .size(52.dp)
            .clip(CircleShape)
            .background(Charcoal900.copy(alpha = 0.5f))
            .clickable(source, null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = label, tint = InkHigh, modifier = Modifier.size(26.dp))
    }
}

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    quietColor: Color = Charcoal900.copy(alpha = 0.6f)
) {
    val source = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        interactionSource = source,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (primary) NeonLime else quietColor,
            contentColor = if (primary) Charcoal900 else InkHigh
        ),
        modifier = modifier
            .pressable(source)
            .heightIn(min = 60.dp)
    ) {
        Text(text, fontSize = 18.sp, fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
    }
}

@Composable
fun ReadyControls(current: ExerciseMode, compact: Boolean, onSelect: (ExerciseMode) -> Unit, onStart: () -> Unit) {
    val names: @Composable () -> Unit = { ExerciseNames(current, onSelect) }
    if (compact) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            names()
            StartButton(onStart)
        }
    } else {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            names()
            StartButton(onStart)
        }
    }
}

@Composable
private fun ExerciseNames(current: ExerciseMode, onSelect: (ExerciseMode) -> Unit) {
    Row(
        Modifier
            .horizontalScroll(rememberScrollState())
            .selectableGroup()
    ) {
        for (mode in ExerciseMode.entries) {
            val selected = mode == current
            Box(
                Modifier
                    .clip(CircleShape)
                    .selectable(selected, role = Role.RadioButton) { onSelect(mode) }
                    .heightIn(min = 52.dp)
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = mode.title,
                    style = OnCamera,
                    color = if (selected) NeonLime else InkHigh,
                    fontSize = 19.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun StartButton(onStart: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .pressable(source)
            .border(6.dp, NeonLime.copy(alpha = 0.3f), CircleShape)
            .padding(6.dp)
            .size(84.dp)
            .clip(CircleShape)
            .background(NeonLime)
            .clickable(source, null, role = Role.Button, onClick = onStart),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Rounded.PlayArrow, contentDescription = "Start", tint = Charcoal900, modifier = Modifier.size(46.dp))
    }
}

@Composable
fun PausedControls(onFinish: () -> Unit, onResume: () -> Unit) {
    Row(Modifier.widthIn(max = 480.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PillButton("Finish", onFinish, Modifier.weight(1f), primary = false)
        PillButton("Resume", onResume, Modifier.weight(1.6f))
    }
}

@Composable
fun CameraProblemMessage(problem: CameraProblem, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val (title, message) = when (problem) {
        CameraProblem.NO_FRONT_CAMERA ->
            "No front camera found" to "SmartForm needs a front camera to see your form."
        CameraProblem.IN_USE ->
            "The camera is busy" to "Another app is using it. Close that app, then try again."
        CameraProblem.TURNED_OFF ->
            "The camera is turned off" to "Your phone's settings are blocking it. Allow it there, then try again."
        CameraProblem.DO_NOT_DISTURB ->
            "Do Not Disturb is blocking the camera" to "Turn it off, then try again."
        CameraProblem.OTHER ->
            "The camera didn't start" to "Try again. If that doesn't help, restart your phone."
    }
    Column(modifier.widthIn(max = 360.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.headlineSmall, color = InkHigh, textAlign = TextAlign.Center)
        Text(
            message,
            style = MaterialTheme.typography.bodyLarge,
            color = InkMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 10.dp, bottom = 24.dp)
        )
        PillButton("Try again", onRetry)
    }
}

@Composable
fun StartOverDialog(reps: Int, onClear: () -> Unit, onKeep: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeep,
        title = { Text("Clear ${repCount(reps)}?") },
        text = { Text("Your count and scores will go back to zero.") },
        confirmButton = { TextButton(onClick = onClear) { Text("Clear") } },
        dismissButton = { TextButton(onClick = onKeep) { Text("Keep reps") } }
    )
}

/** Development only: shows that this set is being recorded. */
@Composable
fun RecordingMark(modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(QualityColors.TooFast))
        Text("Rec", style = OnCamera, fontSize = 13.sp, modifier = Modifier.padding(start = 6.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OptionsSheet(
    ui: SessionUiState,
    live: () -> LiveFrame,
    settings: Settings,
    isCalibrated: Boolean,
    onSettings: (Settings) -> Unit,
    update: UpdateState,
    onCheckForUpdate: () -> Unit,
    recordSets: Boolean,
    onRecordSets: (Boolean) -> Unit,
    onCalibrate: () -> Unit,
    onStartOver: () -> Unit,
    onDismiss: () -> Unit
) {
    var showDebug by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Charcoal800,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    ) {
        if (BuildConfig.DEBUG && showDebug) {
            val frame = live()
            DebugPanel(
                modeName = ui.mode.title,
                isRunning = ui.isRunning,
                formOk = ui.formOk,
                effectiveRunning = ui.effectiveRunning,
                reps = ui.reps,
                phase = ui.phase,
                angle = frame.angle,
                thresholds = ui.thresholds,
                avgScore = ui.avgScore,
                sessionGood = ui.sessionGood,
                sessionShallow = ui.sessionShallow,
                sessionFast = ui.sessionFast,
                feedbackStatus = ui.posture.status,
                feedbackScore = ui.posture.score,
                feedbackDetails = ui.posture.details,
                repDebug = frame.repDebug,
                lastQuality = ui.lastQuality
            )
            return@ModalBottomSheet
        }
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(
                "Options",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = InkHigh,
                modifier = Modifier.padding(horizontal = 24.dp).padding(bottom = 8.dp)
            )
            OptionRow("Calibrate ${ui.mode.title.lowercase()}", if (isCalibrated) "Your range" else "Default depth", onCalibrate)
            SwitchRow("Body lines", settings.bodyLines) { onSettings(settings.copy(bodyLines = it)) }
            SwitchRow("Sounds", settings.sounds) { onSettings(settings.copy(sounds = it)) }
            if (ui.reps > 0) OptionRow("Start over", repCount(ui.reps), onStartOver)
            if (UpdateViewModel.SUPPORTED) {
                SwitchRow("Look for updates", settings.updateChecks) { onSettings(settings.copy(updateChecks = it)) }
                OptionRow("Version ${BuildConfig.VERSION_NAME}", updateAnswer(update), onCheckForUpdate)
            }
            // Only in builds made for development. Releases don't contain it at all.
            if (BuildConfig.DEBUG) {
                SwitchRow("Record sets", recordSets, onRecordSets)
                OptionRow("Debug", null) { showDebug = true }
            }
        }
    }
}

private fun updateAnswer(update: UpdateState): String = when (update) {
    UpdateState.Checking -> "Checking..."
    UpdateState.UpToDate -> "Up to date"
    UpdateState.NoAnswer -> "No connection"
    is UpdateState.Prompt -> "${update.release.version} is here"
    UpdateState.Idle -> "Check now"
}

@Composable
private fun OptionRow(title: String, value: String?, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 64.dp)
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, fontSize = 18.sp, color = InkHigh)
        Spacer(Modifier.weight(1f))
        if (value != null) Text(value, fontSize = 16.sp, color = InkMuted)
    }
}

/** The whole row switches, not only the small switch at its end. */
@Composable
private fun SwitchRow(title: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(on, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 64.dp)
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, Modifier.weight(1f), fontSize = 18.sp, color = InkHigh)
        Switch(
            checked = on,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                uncheckedThumbColor = InkMuted,
                uncheckedBorderColor = InkMuted,
                uncheckedTrackColor = Color.Transparent
            )
        )
    }
}
