package com.app.smartform.session

import android.app.Application
import android.os.SystemClock
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.app.smartform.calibration.AngleReading
import com.app.smartform.calibration.AngleSampler
import com.app.smartform.calibration.CalibrationResult
import com.app.smartform.calibration.CalibrationState
import com.app.smartform.calibration.CalibrationStep
import com.app.smartform.calibration.CalibrationStore
import com.app.smartform.calibration.Calibrator
import com.app.smartform.hand.HandFrame
import com.app.smartform.pose.PoseFrame
import com.app.smartform.pose.PostureFeedback
import com.app.smartform.reps.CalibrationProfile
import com.app.smartform.reps.ExerciseMode
import com.app.smartform.reps.RepQuality
import com.app.smartform.reps.RepThresholds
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
    val avgScore: Int = 0,
    val sessionGood: Int = 0,
    val sessionShallow: Int = 0,
    val sessionFast: Int = 0,
    val repTimeline: List<RepQuality> = emptyList(),
    val repDebug: String = "",
)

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
    private val angleSampler = AngleSampler()
    private var running = false

    private var modeIndex = saved[KEY_MODE] ?: 0

    private val _uiState = mutableStateOf(SessionUiState())
    val uiState: State<SessionUiState> = _uiState

    private val _calib = mutableStateOf(CalibrationState())
    val calib: State<CalibrationState> = _calib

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
        if (_calib.value.isActive) {
            engine.primaryAngle(mode, frame)?.let { angleSampler.add(it, SystemClock.uptimeMillis()) }
        }

        val out = engine.onFrame(frame, mode, running, profile)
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

    fun startCalibration() {
        if (running) return
        val mode = currentMode()
        angleSampler.clear()
        _calib.value = CalibrationState(
            isActive = true,
            mode = mode,
            step = CalibrationStep.BASELINE_UP,
            message = "Do UP pose for ${modeName(mode)} and pinch-hold to capture."
        )
    }

    fun resetCalibration() {
        viewModelScope.launch { store.resetToDefaults() }
        _calib.value = _calib.value.copy(isActive = false, message = "Reset calibration to defaults.")
    }

    fun captureCalibration() {
        val c = _calib.value
        if (!c.isActive) return

        val a = when (val reading = angleSampler.read(SystemClock.uptimeMillis())) {
            is AngleReading.Steady -> reading.angle
            AngleReading.Moving -> {
                _calib.value = c.copy(message = "Hold the pose still, then pinch-hold again.")
                return
            }
            AngleReading.NotVisible -> {
                _calib.value = c.copy(message = "Can't see your joints. Step back so your whole body is in view.")
                return
            }
        }
        angleSampler.clear()

        val first = c.capturedUpAngle
        if (c.step == CalibrationStep.BASELINE_UP || first == null) {
            _calib.value = c.copy(
                step = CalibrationStep.BASELINE_DOWN,
                capturedUpAngle = a,
                message = "Captured UP (${a.toInt()}°). Now do DOWN pose and pinch-hold."
            )
            return
        }

        _calib.value = when (val result = Calibrator.calibrate(c.mode, first, a)) {
            is CalibrationResult.Usable -> {
                val newProfile = profile.with(c.mode, result.thresholds)
                viewModelScope.launch { store.saveProfile(newProfile) }
                c.copy(
                    isActive = false,
                    capturedDownAngle = a,
                    message = "Saved: UP=${first.toInt()}°, DOWN=${a.toInt()}°"
                )
            }
            is CalibrationResult.TooSimilar -> restarted(
                c, "Those poses were too alike (${result.differenceDeg.toInt()}° apart)."
            )
            CalibrationResult.NeverStraight -> restarted(
                c, "One pose needs to be fully straight."
            )
        }
    }

    private fun restarted(c: CalibrationState, reason: String) = CalibrationState(
        isActive = true,
        mode = c.mode,
        step = CalibrationStep.BASELINE_UP,
        message = "$reason Let's try again: do UP pose for ${modeName(c.mode)} and pinch-hold."
    )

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
