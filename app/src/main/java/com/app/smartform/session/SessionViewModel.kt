package com.app.smartform.session

import android.app.Application
import android.os.SystemClock
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.app.smartform.calibration.CalibrationFlow
import com.app.smartform.calibration.CalibrationProgress
import com.app.smartform.calibration.CalibrationStore
import com.app.smartform.hand.HandFrame
import com.app.smartform.pose.PoseFrame
import com.app.smartform.pose.PostureFeedback
import com.app.smartform.reps.CalibrationProfile
import com.app.smartform.reps.ExerciseMode
import com.app.smartform.reps.RepQuality
import com.app.smartform.reps.RepThresholds
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Immutable snapshot the workout UI renders from. */
data class SessionUiState(
    val mode: ExerciseMode = ExerciseMode.CURL,
    val modeName: String = "Curl",
    val poseFrame: PoseFrame? = null,
    val isRunning: Boolean = false,
    val reps: Int = 0,
    val phase: String = "IDLE",
    val angle: Double? = null,
    val posture: PostureFeedback = PostureFeedback("Detecting...", "Hold still for a moment", 0),
    val formOk: Boolean = false,
    val effectiveRunning: Boolean = false,
    val thresholds: RepThresholds = CalibrationProfile().curl,
    val lastQuality: RepQuality? = null,
    /** The last rep, only for a few seconds after it. */
    val justFinished: RepQuality? = null,
    val avgScore: Int = 0,
    val sessionGood: Int = 0,
    val sessionShallow: Int = 0,
    val sessionFast: Int = 0,
    val repTimeline: List<RepQuality> = emptyList(),
    val repDebug: String = "",
)

/** A short message about something that just finished. */
data class Notice(val text: String, val success: Boolean = false)

/** Something the user tapped that would clear their reps, waiting for a yes or no. */
sealed interface ClearRequest {
    data class SwitchTo(val mode: ExerciseMode, val modeName: String) : ClearRequest
    data object ResetCount : ClearRequest
}

/**
 * Owns all in-session state that used to live inside the `CameraScreen` composable:
 * rep counting, quality/session tallies, posture evaluation, and calibration.
 *
 * Why this exists:
 *  - Survives configuration changes (rotation) — the session is no longer lost.
 *  - Pose frames drive rep counting via a plain method call instead of a per-frame
 *    `LaunchedEffect`, removing coroutine churn at camera frame rate.
 *  - Hand frames arrive on a background analyzer thread; they land in a thread-safe
 *    [StateFlow] here instead of a Compose state written off the main thread.
 */
class SessionViewModel(
    app: Application,
    private val saved: SavedStateHandle
) : AndroidViewModel(app) {

    private val store = CalibrationStore(app)
    private val engine = SessionEngine()

    private var profile = CalibrationProfile()
    private var calibration: CalibrationFlow? = null
    private var calibrationJob: Job? = null
    private var running = false

    private var modeIndex = saved[KEY_MODE] ?: 0

    private val _uiState = mutableStateOf(SessionUiState())
    val uiState: State<SessionUiState> = _uiState

    /** Null unless a calibration is under way. */
    private val _calib = mutableStateOf<CalibrationProgress?>(null)
    val calib: State<CalibrationProgress?> = _calib

    private val _notice = mutableStateOf<Notice?>(null)
    val notice: State<Notice?> = _notice

    private val _clearRequest = mutableStateOf<ClearRequest?>(null)
    val clearRequest: State<ClearRequest?> = _clearRequest

    /** The finished session, while its summary is open. Kept here so rotation doesn't lose it. */
    private val _summary = mutableStateOf<SessionStats?>(null)
    val summary: State<SessionStats?> = _summary

    // Hand frames come from a background analyzer thread -> keep them off Compose state.
    private val _handFrame = MutableStateFlow<HandFrame?>(null)
    val handFrame: StateFlow<HandFrame?> = _handFrame.asStateFlow()

    init {
        val mode = currentMode()
        _uiState.value = _uiState.value.copy(
            mode = mode,
            modeName = modeName(mode),
            thresholds = thresholdsFor(mode)
        )
        viewModelScope.launch {
            store.profileFlow.collect { p ->
                profile = p
                _uiState.value = _uiState.value.copy(thresholds = thresholdsFor(currentMode()))
            }
        }
    }

    // ---- Frame ingestion -------------------------------------------------------

    /** Called on the main thread (ML Kit success callback). */
    fun submitPoseFrame(frame: PoseFrame) {
        val mode = currentMode()
        val out = engine.onFrame(frame, mode, running, profile)
        calibration?.addFrame(engine.primaryAngle(mode, frame), out.posture, SystemClock.uptimeMillis())
        val stats = engine.stats()

        _uiState.value = SessionUiState(
            mode = mode,
            modeName = modeName(mode),
            poseFrame = frame,
            isRunning = running,
            reps = out.rep.reps,
            phase = out.rep.phase,
            angle = out.rep.angle,
            posture = out.posture,
            formOk = out.formOk,
            effectiveRunning = out.effectiveRunning,
            thresholds = out.thresholds,
            lastQuality = engine.lastQuality,
            justFinished = out.justFinished,
            avgScore = stats.avgScore,
            sessionGood = stats.good,
            sessionShallow = stats.shallow,
            sessionFast = stats.fast,
            repTimeline = stats.repTimeline,
            repDebug = out.rep.debug,
        )
    }

    /** May be called from any thread (background analyzer). Null frames are ignored. */
    fun submitHandFrame(frame: HandFrame?) {
        if (frame != null) _handFrame.value = frame
    }

    // ---- Session controls ------------------------------------------------------

    fun setRunning(run: Boolean) {
        running = run
        _uiState.value = _uiState.value.copy(
            isRunning = run,
            effectiveRunning = run && _uiState.value.formOk
        )
    }

    fun toggleRunning() = setRunning(!running)

    /** Moves to the next exercise. Refuses if that would clear reps, and returns false. */
    fun cycleMode(): Boolean {
        if (hasReps) return false
        switchTo((modeIndex + 1) % 3)
        return true
    }

    /** Selects an exercise from an on-screen control, asking first if there are reps to lose. */
    fun selectMode(mode: ExerciseMode) {
        when {
            mode == currentMode() -> return
            hasReps -> _clearRequest.value = ClearRequest.SwitchTo(mode, modeName(mode))
            else -> switchTo(indexOf(mode))
        }
    }

    /** Clears the count from an on-screen control, asking first if there are reps to lose. */
    fun requestReset() {
        if (hasReps) _clearRequest.value = ClearRequest.ResetCount else resetSession()
    }

    fun confirmClear() {
        val request = _clearRequest.value ?: return
        _clearRequest.value = null
        when (request) {
            is ClearRequest.SwitchTo -> switchTo(indexOf(request.mode))
            ClearRequest.ResetCount -> resetSession()
        }
    }

    fun cancelClear() {
        _clearRequest.value = null
    }

    private val hasReps: Boolean get() = engine.stats().reps > 0

    private fun switchTo(index: Int) {
        modeIndex = index
        saved[KEY_MODE] = index
        resetSession()
    }

    /** Clears rep count + session tallies; leaves running state untouched. */
    fun resetSession() {
        engine.reset()
        val mode = currentMode()
        _uiState.value = _uiState.value.copy(
            mode = mode,
            modeName = modeName(mode),
            reps = 0,
            phase = "IDLE",
            angle = null,
            lastQuality = null,
            justFinished = null,
            avgScore = 0,
            sessionGood = 0,
            sessionShallow = 0,
            sessionFast = 0,
            repTimeline = emptyList(),
            repDebug = "",
            thresholds = thresholdsFor(mode),
        )
    }

    /** Stops the session and opens its summary. */
    fun endSession() {
        setRunning(false)
        cancelClear()
        _summary.value = engine.stats()
    }

    /** Closes the summary and starts over. */
    fun finishSummary() {
        _summary.value = null
        resetSession()
    }

    /** Closes the summary and goes back to the paused session, so ending by mistake loses nothing. */
    fun returnToSession() {
        _summary.value = null
    }

    // ---- Calibration -----------------------------------------------------------

    /** Calibrates the current exercise. Runs by itself from here: see [CalibrationFlow]. */
    fun startCalibration() {
        if (running) return
        cancelCalibration()
        val mode = currentMode()
        val flow = CalibrationFlow(mode, SystemClock.uptimeMillis())
        calibration = flow
        calibrationJob = viewModelScope.launch {
            var outcome: CalibrationFlow.Outcome? = null
            while (outcome == null) {
                _calib.value = flow.progress
                delay(100)
                outcome = flow.tick(SystemClock.uptimeMillis())
            }
            calibration = null
            _calib.value = null
            when (outcome) {
                is CalibrationFlow.Outcome.Done -> {
                    _notice.value = Notice("${modeName(mode)} calibrated to your range.", success = true)
                    store.saveProfile(profile.with(mode, outcome.thresholds))
                }
                CalibrationFlow.Outcome.GaveUp ->
                    _notice.value = Notice("Calibration stopped. Nothing was changed.")
            }
        }
    }

    fun cancelCalibration() {
        calibrationJob?.cancel()
        calibration = null
        _calib.value = null
    }

    /** Goes back to the default depth for the current exercise only. */
    fun resetCalibration() {
        val mode = currentMode()
        viewModelScope.launch { store.saveProfile(profile.with(mode, CalibrationProfile().forMode(mode))) }
        _notice.value = Notice("${modeName(mode)} is back to the default depth.")
    }

    fun clearNotice() {
        _notice.value = null
    }

    // ---- Helpers ---------------------------------------------------------------

    fun currentMode(): ExerciseMode = when (modeIndex) {
        0 -> ExerciseMode.CURL
        1 -> ExerciseMode.SQUAT
        else -> ExerciseMode.PUSHUP
    }

    private fun indexOf(mode: ExerciseMode): Int = when (mode) {
        ExerciseMode.CURL -> 0
        ExerciseMode.SQUAT -> 1
        ExerciseMode.PUSHUP -> 2
    }

    private fun modeName(mode: ExerciseMode): String = when (mode) {
        ExerciseMode.CURL -> "Curl"
        ExerciseMode.SQUAT -> "Squat"
        ExerciseMode.PUSHUP -> "Push-up"
    }

    private fun thresholdsFor(mode: ExerciseMode): RepThresholds = profile.forMode(mode)

    private companion object {
        const val KEY_MODE = "modeIndex"
    }
}
