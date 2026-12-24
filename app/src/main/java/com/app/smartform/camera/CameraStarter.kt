package com.app.smartform.camera

import android.util.Log
import androidx.camera.core.CameraState

sealed interface CameraStatus {
    /** @param withHands false when gestures aren't available and only the buttons work. */
    data class Running(val withHands: Boolean) : CameraStatus
    data class Failed(val problem: CameraProblem) : CameraStatus
}

enum class CameraProblem { NO_FRONT_CAMERA, IN_USE, TURNED_OFF, DO_NOT_DISTURB, OTHER }

/**
 * Starts the camera, and starts it again without hand tracking if the phone can't run the
 * preview, pose, and hand streams together. Phones report that in two ways: refusing at once,
 * or accepting and then failing a moment later.
 *
 * @param bind   starts the camera, or throws.
 * @param report told whenever the camera starts working or stops.
 */
class CameraStarter(
    private var withHands: Boolean,
    private val bind: (withHands: Boolean) -> Unit,
    private val report: (CameraStatus) -> Unit
) {
    private var handledError: CameraState.StateError? = null

    fun start() {
        val error = runCatching { bind(withHands) }.exceptionOrNull()
        if (error == null) {
            report(CameraStatus.Running(withHands))
            return
        }
        Log.e(TAG, "Camera didn't start (hand tracking: $withHands)", error)
        if (withHands) {
            withHands = false
            start()
        } else {
            report(CameraStatus.Failed(CameraProblem.OTHER))
        }
    }

    /** Takes the state the camera reports after it was started. */
    fun onState(state: CameraState) {
        val error = state.error
        when {
            error == null ->
                if (state.type == CameraState.Type.OPEN) report(CameraStatus.Running(withHands))

            // Still the old state: starting again hasn't taken effect yet.
            error == handledError -> Unit

            error.code == CameraState.ERROR_STREAM_CONFIG && withHands -> {
                Log.e(TAG, "Phone can't run all camera streams, going on without hand tracking", error.cause)
                handledError = error
                withHands = false
                start()
            }

            else -> {
                Log.e(TAG, "Camera error ${error.code}", error.cause)
                report(CameraStatus.Failed(problemFor(error.code)))
            }
        }
    }

    private fun problemFor(code: Int): CameraProblem = when (code) {
        CameraState.ERROR_CAMERA_IN_USE,
        CameraState.ERROR_MAX_CAMERAS_IN_USE -> CameraProblem.IN_USE
        CameraState.ERROR_CAMERA_DISABLED -> CameraProblem.TURNED_OFF
        CameraState.ERROR_DO_NOT_DISTURB_MODE_ENABLED -> CameraProblem.DO_NOT_DISTURB
        else -> CameraProblem.OTHER
    }

    private companion object {
        const val TAG = "CameraStarter"
    }
}
