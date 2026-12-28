package com.app.smartform.update

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.app.smartform.BuildConfig
import com.app.smartform.settings.SettingsStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException

sealed interface UpdateState {
    data object Idle : UpdateState

    // Answers to "Check now", shown in Options.
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data object NoAnswer : UpdateState

    /** Something to decide about, shown in a dialog. */
    sealed interface Prompt : UpdateState { val release: Release }

    data class Available(override val release: Release) : Prompt
    data class Downloading(override val release: Release, val progress: Float) : Prompt
    data class DownloadFailed(override val release: Release) : Prompt

    /** @param opened true once Android's installer has been opened. It opens by itself only once. */
    data class Ready(override val release: Release, val file: File, val opened: Boolean = false) : Prompt
}

/** Looks for a new version once a day, and brings it to the point where Android installs it. */
class UpdateViewModel(app: Application) : AndroidViewModel(app) {

    private val store = UpdateStore(app)
    private val source = UpdateSource(File(app.cacheDir, FOLDER))

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private var job: Job? = null

    init {
        viewModelScope.launch { source.cleanUp(current = BuildConfig.VERSION_NAME) }
    }

    /** Call whenever the app opens. Says nothing unless there is a new version. */
    fun checkIfDue() {
        if (!SUPPORTED || job?.isActive == true || _state.value is UpdateState.Prompt) return
        job = viewModelScope.launch {
            val schedule = store.load()
            val now = System.currentTimeMillis()
            if (!schedule.checkIsDue(now) || !SettingsStore(getApplication()).load().updateChecks) return@launch
            val release = try {
                source.newest()
            } catch (_: IOException) {
                return@launch // no connection: the next start tries again
            }
            store.save(schedule.copy(lastCheckMs = now))
            if (release != null && release.isNew() && schedule.mayOffer(release.version, now)) {
                _state.value = UpdateState.Available(release)
            }
        }
    }

    /** "Check now" in Options. Always gives an answer. */
    fun checkNow() {
        if (_state.value is UpdateState.Checking || _state.value is UpdateState.Prompt) return
        job?.cancel()
        _state.value = UpdateState.Checking
        job = viewModelScope.launch {
            _state.value = try {
                val release = source.newest()
                store.save(store.load().copy(lastCheckMs = System.currentTimeMillis()))
                if (release != null && release.isNew()) UpdateState.Available(release) else UpdateState.UpToDate
            } catch (_: IOException) {
                UpdateState.NoAnswer
            }
        }
    }

    /** Forgets the answer to "Check now", so that the next time starts fresh. */
    fun clearAnswer() {
        if (_state.value == UpdateState.UpToDate || _state.value == UpdateState.NoAnswer) _state.value = UpdateState.Idle
    }

    fun download() {
        val release = (_state.value as? UpdateState.Prompt)?.release ?: return
        if (_state.value is UpdateState.Downloading) return
        _state.value = UpdateState.Downloading(release, 0f)
        job = viewModelScope.launch {
            _state.value = try {
                val file = source.download(release) { progress ->
                    val shown = _state.value as? UpdateState.Downloading
                    // Every percent is enough: each one redraws the dialog.
                    if (shown != null && progress - shown.progress >= 0.01f) {
                        _state.compareAndSet(shown, shown.copy(progress = progress))
                    }
                }
                UpdateState.Ready(release, file)
            } catch (_: IOException) {
                UpdateState.DownloadFailed(release)
            }
        }
    }

    fun installerOpened() {
        (_state.value as? UpdateState.Ready)?.let { _state.value = it.copy(opened = true) }
    }

    /** "Later", or "Cancel" while downloading. The same version comes up again in a few days. */
    fun putOff() {
        val release = (_state.value as? UpdateState.Prompt)?.release ?: return
        job?.cancel()
        _state.value = UpdateState.Idle
        viewModelScope.launch {
            store.save(store.load().copy(putOff = release.version, putOffMs = System.currentTimeMillis()))
        }
    }

    private fun Release.isNew() = Release.isNewer(version, BuildConfig.VERSION_NAME)

    companion object {
        /** Development builds are a separate app, which a release can't replace. */
        val SUPPORTED = !BuildConfig.DEBUG

        /** In the cache, and shared with Android's installer: see res/xml/update_files.xml. */
        const val FOLDER = "updates"
    }
}
