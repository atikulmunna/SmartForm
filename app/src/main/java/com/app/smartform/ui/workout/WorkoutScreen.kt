package com.app.smartform.ui.workout

import android.app.Activity
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.app.smartform.BuildConfig
import com.app.smartform.calibration.CalibrationStep
import com.app.smartform.camera.CameraPreview
import com.app.smartform.camera.CameraStatus
import com.app.smartform.gesture.Gesture
import com.app.smartform.gesture.GestureDetector
import com.app.smartform.gesture.GestureHold
import com.app.smartform.guide.Guide
import com.app.smartform.hand.HandFrame
import com.app.smartform.hand.HandPace
import com.app.smartform.exercise.ExerciseMode
import com.app.smartform.session.SessionUiState
import com.app.smartform.session.SessionViewModel
import com.app.smartform.settings.Settings
import com.app.smartform.ui.CalibrationControls
import com.app.smartform.ui.CalibrationDialog
import com.app.smartform.ui.CalibrationPrompt
import com.app.smartform.ui.SaveSetDialog
import com.app.smartform.ui.UpdateDialog
import com.app.smartform.ui.beep
import com.app.smartform.ui.summary.SummaryScreen
import com.app.smartform.ui.theme.Charcoal900
import com.app.smartform.update.UpdateState
import com.app.smartform.update.UpdateViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop

/** What the screen is for right now. Decides which few things are on it. */
private enum class Stage { READY, LIVE, PAUSED, CALIBRATING, NO_CAMERA }

/**
 * The camera, full screen, with as little as possible on top: you, one number, one short cue.
 *
 * @param covered true while something else is on top of this screen. Guides and gestures wait for it.
 */
@Composable
fun WorkoutScreen(covered: Boolean, vm: SessionViewModel = viewModel(), updates: UpdateViewModel = viewModel()) {
    val ui by vm.uiState
    val calib by vm.calib
    val notice by vm.notice
    val confirmStartOver by vm.confirmStartOver
    val summary by vm.summary
    val unsavedSet by vm.unsavedSet
    val settings = vm.settings.collectAsState().value ?: Settings()

    var cameraStatus by remember { mutableStateOf<CameraStatus?>(null) }
    var cameraAttempt by remember { mutableIntStateOf(0) }
    val cameraProblem = (cameraStatus as? CameraStatus.Failed)?.problem
    val withHands = cameraStatus != CameraStatus.Running(withHands = false)

    var showOptions by rememberSaveable { mutableStateOf(false) }
    var showCalibrate by rememberSaveable { mutableStateOf(false) }

    val stage = when {
        calib != null -> Stage.CALIBRATING
        cameraProblem != null -> Stage.NO_CAMERA
        ui.isRunning -> Stage.LIVE
        ui.reps > 0 -> Stage.PAUSED
        else -> Stage.READY
    }

    // ---- Guides: the "how to" card ----
    val seenGuides by vm.seenGuides.collectAsState()
    var guides by rememberSaveable(stateSaver = GuidesSaver) { mutableStateOf(emptyList<Guide>()) }
    var guideIndex by rememberSaveable { mutableIntStateOf(0) }
    var guideManaged by remember { mutableStateOf(false) }
    val guide = guides.getOrNull(guideIndex)

    val closeGuides: () -> Unit = {
        guideManaged = false
        if (guide != null) vm.markSeen(Guide.seenWhenClosed(guides, guideIndex))
        guides = emptyList()
    }
    val nextGuide: () -> Unit = {
        guideManaged = false
        if (guideIndex < guides.lastIndex) guideIndex++ else closeGuides()
    }
    val nothingOpen = !showOptions && !showCalibrate && !confirmStartOver && summary == null && unsavedSet == null

    // ---- A new version: only ever between sets, and never on top of something else ----
    val update by updates.state.collectAsState()
    val updatePrompt = (update as? UpdateState.Prompt)?.takeIf {
        !covered && nothingOpen && guide == null && (stage == Stage.READY || stage == Stage.NO_CAMERA)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { updates.checkIfDue() }

    val canTeach = !covered && stage == Stage.READY && nothingOpen && guide == null && updatePrompt == null &&
        cameraStatus is CameraStatus.Running
    LaunchedEffect(canTeach, seenGuides, ui.mode, withHands) {
        val due = Guide.due(ui.mode, seenGuides ?: return@LaunchedEffect, withHands)
        if (!canTeach || due.isEmpty()) return@LaunchedEffect
        delay(500) // let the camera picture appear first
        guides = due
        guideIndex = 0
    }
    LaunchedEffect(guideManaged) {
        if (!guideManaged) return@LaunchedEffect
        if (settings.sounds) beep(times = 1)
        delay(1100)
        nextGuide()
    }

    // ---- Gestures: detect -> hold -> ViewModel ----
    val gestureHold = remember { GestureHold() }
    var held by remember { mutableStateOf(HeldGesture()) }
    var palmRefused by remember { mutableStateOf(false) }
    val gesturesOn = !covered && nothingOpen && updatePrompt == null && calib == null && cameraProblem == null && !guideManaged
    val handPace = remember { HandPace() }
    SideEffect {
        handPace.need = when {
            !gesturesOn -> HandPace.Need.NONE
            stage == Stage.LIVE -> HandPace.Need.IN_SET
            else -> HandPace.Need.WAITING
        }
    }

    val onHands by rememberUpdatedState<(HandFrame) -> Unit> { frame ->
        val nowMs = SystemClock.uptimeMillis()
        val seen = GestureDetector.detect(frame)
        val ignored = when {
            !gesturesOn -> true
            // A gesture page waits for its own gesture. On an exercise page a pinch means "Got it".
            guide != null -> seen != (guide.target ?: Gesture.Pinch)
            else -> ui.isRunning && seen == Gesture.OpenPalm
        }
        val gesture = if (ignored) Gesture.None else seen

        val action = gestureHold.update(gesture, nowMs)
        when {
            action == null -> Unit
            guide?.target != null -> guideManaged = true
            guide != null -> nextGuide()
            action == GestureHold.Action.PINCH -> vm.toggleRunning()
            else -> palmRefused = !vm.cycleMode()
        }
        val progress = gestureHold.progress(nowMs)
        held = if (progress > 0f) HeldGesture(gesture, progress, frame) else HeldGesture()
    }
    LaunchedEffect(gesturesOn) {
        held = HeldGesture() // no more frames arrive to end a hold that was under way
        if (gesturesOn) vm.handFrame.drop(1).collect { frame -> frame?.let(onHands) }
    }

    // ---- Messages ----
    LaunchedEffect(palmRefused) {
        if (!palmRefused) return@LaunchedEffect
        delay(2500)
        palmRefused = false
    }
    LaunchedEffect(notice) {
        val shown = notice ?: return@LaunchedEffect
        if (shown.success && settings.sounds) beep(times = 2)
        delay(3500)
        vm.clearNotice()
    }
    val message = notice?.text ?: "Finish this set to switch exercise".takeIf { palmRefused && stage == Stage.PAUSED }

    KeepScreenOn(ui.isRunning || calib != null)
    LaunchedEffect(calib?.step) {
        if (calib?.step == CalibrationStep.BENT && settings.sounds) beep(times = 1)
    }

    // Android 11 and older close the app on Back, which would lose the reps. Newer versions
    // only put it in the background, so do the same everywhere.
    val activity = LocalContext.current as Activity
    BackHandler(enabled = ui.isRunning || ui.reps > 0) { activity.moveTaskToBack(true) }
    BackHandler(enabled = calib != null) { vm.cancelCalibration() }

    Box(
        Modifier
            .fillMaxSize()
            .background(Charcoal900)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        gestureHold.touched(SystemClock.uptimeMillis())
                    }
                }
            }
    ) {
        CameraPreview(
            handPace = handPace,
            modifier = Modifier.fillMaxSize(),
            active = summary == null,
            attempt = cameraAttempt,
            onPoseFrame = { vm.submitPoseFrame(it) },
            onHandFrame = { vm.submitHandFrame(it) },
            onStatus = { cameraStatus = it }
        )
        BodyLinesOverlay(
            frame = { vm.live.value.pose },
            mode = ui.mode,
            thresholds = ui.thresholds,
            issue = ui.posture.issue,
            reps = ui.reps,
            visible = settings.bodyLines && stage != Stage.PAUSED && stage != Stage.NO_CAMERA,
            modifier = Modifier.fillMaxSize()
        )
        HoldRing(held = { held }, modifier = Modifier.fillMaxSize())
        Shade(
            dim = when (stage) {
                Stage.PAUSED -> 0.4f
                Stage.NO_CAMERA -> 0.94f // the last picture may still be showing
                else -> 0f
            },
            controls = stage != Stage.LIVE
        )

        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp)
        ) {
            val compact = maxHeight < 480.dp

            Headline(
                stage = stage,
                ui = ui,
                message = message,
                withHands = withHands,
                compact = compact,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(end = 64.dp)
            )
            calib?.let {
                CalibrationPrompt(it, compact, Modifier.align(Alignment.TopStart).fillMaxWidth())
            }
            if (cameraProblem != null && stage == Stage.NO_CAMERA) {
                CameraProblemMessage(
                    problem = cameraProblem,
                    onRetry = { cameraAttempt++ },
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            if (BuildConfig.DEBUG && vm.recordSets.value) RecordingMark(Modifier.align(Alignment.BottomStart))

            if (stage != Stage.CALIBRATING && (stage != Stage.NO_CAMERA || ui.isRunning)) {
                AnimatedContent(
                    targetState = ui.isRunning,
                    transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) },
                    label = "corner button",
                    modifier = Modifier.align(Alignment.TopEnd)
                ) { running ->
                    if (running) {
                        RoundButton(Icons.Rounded.Pause, "Pause", onClick = { vm.toggleRunning() })
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            RoundButton(Icons.Rounded.Tune, "Options", onClick = { showOptions = true })
                            RoundButton(Icons.AutoMirrored.Rounded.HelpOutline, "How to", onClick = {
                                guides = Guide.help(ui.mode, withHands)
                                guideIndex = 0
                            })
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = stage == Stage.LIVE,
                enter = fadeIn(tween(250)),
                exit = fadeOut(tween(150)),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .height(minOf(300.dp, maxHeight * 0.42f))
            ) {
                DepthBar(
                    depth = { vm.live.value.angle?.let { ui.thresholds.depthOf(it).toFloat() } ?: 0f },
                    fillsUp = ui.mode.bendsUpwards
                )
            }

            AnimatedContent(
                targetState = stage,
                transitionSpec = {
                    val rise = spring<IntOffset>(
                        dampingRatio = 0.75f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                    (fadeIn(tween(200)) + slideInVertically(rise) { it / 2 }) togetherWith
                        (fadeOut(tween(120)) + slideOutVertically(tween(160)) { it / 2 })
                },
                contentAlignment = Alignment.BottomCenter,
                label = "controls",
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) { shown ->
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    when (shown) {
                        Stage.READY -> ReadyControls(ui.mode, compact, onSelect = vm::selectMode, onStart = vm::toggleRunning)
                        Stage.PAUSED -> PausedControls(onFinish = vm::endSession, onResume = vm::toggleRunning)
                        Stage.CALIBRATING -> CalibrationControls(onCancel = vm::cancelCalibration)
                        Stage.LIVE, Stage.NO_CAMERA -> Unit
                    }
                }
            }
        }

        updatePrompt?.let {
            UpdateDialog(it, updates::download, updates::installerOpened, updates::putOff)
        }
        if (showOptions) {
            var askedForUpdate by remember { mutableStateOf(false) }
            LaunchedEffect(update, askedForUpdate) {
                if (askedForUpdate && update is UpdateState.Prompt) showOptions = false // makes room for the answer
            }
            DisposableEffect(Unit) { onDispose { updates.clearAnswer() } }
            OptionsSheet(
                ui = ui,
                live = { vm.live.value },
                settings = settings,
                isCalibrated = ui.isCalibrated,
                onSettings = vm::changeSettings,
                update = update,
                onCheckForUpdate = {
                    askedForUpdate = true
                    updates.checkNow()
                },
                recordSets = vm.recordSets.value,
                onRecordSets = vm::setRecordSets,
                onCalibrate = {
                    showOptions = false
                    showCalibrate = true
                },
                onStartOver = {
                    showOptions = false
                    vm.requestStartOver()
                },
                onDismiss = { showOptions = false }
            )
        }
        if (showCalibrate) {
            CalibrationDialog(
                modeName = ui.mode.title,
                isCalibrated = ui.isCalibrated,
                sounds = settings.sounds,
                onStart = {
                    showCalibrate = false
                    vm.startCalibration()
                },
                onReset = {
                    showCalibrate = false
                    vm.resetCalibration()
                },
                onDismiss = { showCalibrate = false }
            )
        }
        if (confirmStartOver) {
            StartOverDialog(reps = ui.reps, onClear = vm::startOver, onKeep = vm::cancelStartOver)
        }

        GuideCard(
            page = guide?.let {
                GuidePage(it, guideIndex, guides.size, withHands, hold = { held.progress }, managed = guideManaged)
            },
            onNext = nextGuide,
            onClose = closeGuides
        )
        BackHandler(enabled = guide != null) { closeGuides() }

        AnimatedContent(
            targetState = summary,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) using null },
            label = "summary",
            modifier = Modifier.fillMaxSize()
        ) { stats ->
            Box(Modifier.fillMaxSize()) {
                if (stats != null) SummaryScreen(stats, ui.mode, vm::returnToSession, vm::finishSummary)
            }
        }
        BackHandler(enabled = summary != null) { vm.returnToSession() }

        if (BuildConfig.DEBUG && unsavedSet != null) {
            SaveSetDialog(onSave = vm::saveRecording, onDiscard = vm::discardRecording)
        }
    }
}

private val SessionUiState.isCalibrated: Boolean
    get() = thresholds != mode.defaultRange

private val GuidesSaver = listSaver<List<Guide>, String>(
    save = { guides -> guides.map { it.key } },
    restore = { keys -> keys.mapNotNull(Guide::withKey) }
)

/** The top left corner: the rep count when there is one, and one line of text. */
@Composable
private fun Headline(
    stage: Stage,
    ui: SessionUiState,
    message: String?,
    withHands: Boolean,
    compact: Boolean,
    modifier: Modifier
) {
    if (stage == Stage.CALIBRATING) return
    val live = stage == Stage.LIVE
    val cue = when {
        message != null -> Cue(message, CueTone.PLAIN)
        live -> cueDuringSet(ui.posture, ui.justFinished, ui.mode)
        stage == Stage.PAUSED -> Cue("Paused", CueTone.PLAIN)
        stage == Stage.READY -> Cue(startHint(ui.posture, withHands), CueTone.PLAIN)
        else -> null
    }
    Headline(
        reps = ui.reps.takeIf { live || it > 0 },
        counting = !live || ui.posture.issue == null,
        cue = cue,
        note = if (stage == Stage.READY && message == null) startNote(ui.mode, withHands) else null,
        compact = compact,
        modifier = modifier
    )
}

/** Darkens the edges, so text stays readable when the room is bright. */
@Composable
private fun Shade(dim: Float, controls: Boolean) {
    val dimmed by animateFloatAsState(dim, tween(300), label = "dim")
    val bottom by animateFloatAsState(if (controls) 0.85f else 0f, tween(300), label = "bottom")
    Box(
        Modifier.fillMaxSize().drawBehind {
            drawRect(Charcoal900, alpha = dimmed)
            drawRect(
                Brush.verticalGradient(
                    0f to Charcoal900.copy(alpha = 0.65f),
                    0.2f to Charcoal900.copy(alpha = 0.55f),
                    0.38f to Charcoal900.copy(alpha = 0f)
                )
            )
            drawRect(
                Brush.verticalGradient(
                    0.62f to Charcoal900.copy(alpha = 0f),
                    0.82f to Charcoal900.copy(alpha = 0.7f),
                    1f to Charcoal900
                ),
                alpha = bottom
            )
        }
    )
}

/** Stops the screen from timing out: nobody touches the phone during a set. */
@Composable
private fun KeepScreenOn(on: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, on) {
        view.keepScreenOn = on
        onDispose { view.keepScreenOn = false }
    }
}
