package com.app.smartform.session

import android.app.Application
import android.os.SystemClock
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.app.smartform.BuildConfig
import com.app.smartform.calibration.CalibrationFlow
import com.app.smartform.calibration.CalibrationProgress
import com.app.smartform.calibration.CalibrationStore
import com.app.smartform.guide.Guide
import com.app.smartform.guide.GuideStore
import com.app.smartform.hand.HandFrame
import com.app.smartform.pose.PoseFrame
import com.app.smartform.pose.PostureFeedback
import com.app.smartform.record.CameraAngle
import com.app.smartform.record.RecordedSet
import com.app.smartform.record.RecordingStore
import com.app.smartform.record.SetRecorder
import com.app.smartform.reps.CalibrationProfile
import com.app.smartform.reps.ExerciseMode
import com.app.smartform.reps.RepQuality
import com.app.smartform.reps.RepThresholds
import com.app.smartform.settings.Settings
import com.app.smartform.settings.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Immutable snapshot the workout UI renders from. Only holds what changes now and then: every
 * change redraws the whole screen. What changes with every camera frame is in [LiveFrame].
 */
data class SessionUiState(
    val mode: ExerciseMode = ExerciseMode.CURL,
    val modeName: String = "Curl",
    val isRunning: Boolean = false,
    val reps: Int = 0,
    val phase: String = "IDLE",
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
)

/** What the last camera frame showed. Read it as late as possible, best while drawing. */
data class LiveFrame(
    val pose: PoseFrame? = null,
    val angle: Double? = null,
    val repDebug: String = ""
)

/** A short message about something that just finished. */
data class Notice(val text: String, val success: Boolean = false)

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
    private val guideStore = GuideStore(app)
    private val settingsStore = SettingsStore(app)

    /** When the current pose frame arrived. The engine's clock, so a recorded set replays exactly. */
    private var frameMs = 0L
    private val engine = SessionEngine { frameMs }

    private var profile = CalibrationProfile()
    private var calibration: CalibrationFlow? = null
    private var calibrationJob: Job? = null
    private var running = false

    private var modeIndex = saved[KEY_MODE] ?: 0

    private val _uiState = mutableStateOf(SessionUiState())
    val uiState: State<SessionUiState> = _uiState

    private val _live = mutableStateOf(LiveFrame())
    val live: State<LiveFrame> = _live

    /** Null unless a calibration is under way. */
    private val _calib = mutableStateOf<CalibrationProgress?>(null)
    val calib: State<CalibrationProgress?> = _calib

    private val _notice = mutableStateOf<Notice?>(null)
    val notice: State<Notice?> = _notice

    /** True while asking whether the reps should really be cleared. */
    private val _confirmStartOver = mutableStateOf(false)
    val confirmStartOver: State<Boolean> = _confirmStartOver

    /** The finished session, while its summary is open. Kept here so rotation doesn't lose it. */
    private val _summary = mutableStateOf<SessionStats?>(null)
    val summary: State<SessionStats?> = _summary

    // Hand frames come from a background analyzer thread -> keep them off Compose state.
    private val _handFrame = MutableStateFlow<HandFrame?>(null)
    val handFrame: StateFlow<HandFrame?> = _handFrame.asStateFlow()

    /** The guides that have been closed before. Null until that is read from storage. */
    private val _seenGuides = MutableStateFlow<Set<Guide>?>(null)
    val seenGuides: StateFlow<Set<Guide>?> = _seenGuides.asStateFlow()

    /** Null until read from storage. */
    private val _settings = MutableStateFlow<Settings?>(null)
    val settings: StateFlow<Settings?> = _settings.asStateFlow()

    // Recording sets for the unit tests: development builds only.
    private val recorder = if (BuildConfig.DEBUG) SetRecorder() else null
    private val _recordSets = mutableStateOf(BuildConfig.DEBUG)
    val recordSets: State<Boolean> = _recordSets

    /** A finished recording, while asking what really happened in it. */
    private val _unsavedSet = mutableStateOf<RecordedSet?>(null)
    val unsavedSet: State<RecordedSet?> = _unsavedSet

    init {
        val mode = currentMode()
        _uiState.value = _uiState.value.copy(
            mode = mode,
            modeName = modeName(mode),
            thresholds = thresholdsFor(mode)
        )
        viewModelScope.launch { _seenGuides.value = guideStore.load() + _seenGuides.value.orEmpty() }
        viewModelScope.launch {
            val stored = settingsStore.load()
            _settings.compareAndSet(null, stored)
        }
        viewModelScope.launch {
            store.profileFlow.collect { p ->
                profile = p
                _uiState.value = _uiState.value.copy(thresholds = thresholdsFor(currentMode()))
            }
        }
    }

    fun markSeen(guides: Collection<Guide>) {
        _seenGuides.value = _seenGuides.value.orEmpty() + guides
        viewModelScope.launch { guideStore.add(guides) }
    }

    fun changeSettings(settings: Settings) {
        _settings.value = settings
        viewModelScope.launch { settingsStore.save(settings) }
    }

    // ---- Frame ingestion -------------------------------------------------------

    /** Called on the main thread (ML Kit success callback). */
    fun submitPoseFrame(frame: PoseFrame) {
        val mode = currentMode()
        frameMs = SystemClock.uptimeMillis()
        if (_recordSets.value) recorder?.add(frame, frameMs, running)
        val out = engine.onFrame(frame, mode, running, profile)
        calibration?.addFrame(engine.primaryAngle(mode, frame), out.posture, frameMs)
        val stats = engine.stats()

        _live.value = LiveFrame(frame, out.rep.angle, out.rep.debug)
        _uiState.value = SessionUiState(
            mode = mode,
            modeName = modeName(mode),
            isRunning = running,
            reps = out.rep.reps,
            phase = out.rep.phase,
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
        )
    }

    /** May be called from any thread (background analyzer). */
    fun submitHandFrame(frame: HandFrame) {
        _handFrame.value = frame
    }

    // ---- Session controls ------------------------------------------------------

    fun setRunning(run: Boolean) {
        // Without reps there is no summary, but a set the app missed entirely is worth recording most.
        if (running && !run && !hasReps) offerRecording()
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

    /** Selects an exercise. The list is only on screen while there are no reps to lose. */
    fun selectMode(mode: ExerciseMode) {
        if (mode != currentMode() && !hasReps) switchTo(indexOf(mode))
    }

    fun requestStartOver() {
        _confirmStartOver.value = hasReps
    }

    fun startOver() {
        _confirmStartOver.value = false
        resetSession()
    }

    fun cancelStartOver() {
        _confirmStartOver.value = false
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
        recorder?.reset()
        val mode = currentMode()
        _live.value = _live.value.copy(angle = null, repDebug = "")
        _uiState.value = _uiState.value.copy(
            mode = mode,
            modeName = modeName(mode),
            reps = 0,
            phase = "IDLE",
            lastQuality = null,
            justFinished = null,
            avgScore = 0,
            sessionGood = 0,
            sessionShallow = 0,
            sessionFast = 0,
            thresholds = thresholdsFor(mode),
        )
    }

    /** Stops the session and opens its summary. */
    fun endSession() {
        setRunning(false)
        cancelStartOver()
        _summary.value = engine.stats()
    }

    /** Closes the summary and starts over. */
    fun finishSummary() {
        _summary.value = null
        offerRecording()
        resetSession()
    }

    /** Closes the summary and goes back to the paused session, so ending by mistake loses nothing. */
    fun returnToSession() {
        _summary.value = null
    }

    // ---- Recording (development builds only) ------------------------------------

    fun setRecordSets(on: Boolean) {
        _recordSets.value = on
        if (!on) recorder?.reset()
    }

    private fun offerRecording() {
        val mode = currentMode()
        _unsavedSet.value = recorder?.take(mode, thresholdsFor(mode), engine.stats().reps)
    }

    fun saveRecording(reps: Int, angle: CameraAngle) {
        val set = _unsavedSet.value ?: return
        _unsavedSet.value = null
        viewModelScope.launch {
            _notice.value = try {
                val total = withContext(Dispatchers.IO) { RecordingStore(getApplication()).save(set, reps, angle) }
                Notice("Set saved. $total so far.")
            } catch (e: IOException) {
                Notice("The set couldn't be saved.")
            }
        }
    }

    fun discardRecording() {
        _unsavedSet.value = null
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
