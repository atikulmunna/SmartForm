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
 * Starts the camera and reports how it goes.
 *
 * @param bind   starts the camera, or throws.
 * @param report told whenever the camera starts working or stops.
 */
class CameraStarter(
    withHands: Boolean,
    private val bind: () -> Unit,
    private val report: (CameraStatus) -> Unit
) {
    private val running = CameraStatus.Running(withHands)

    fun start() {
        try {
            bind()
            report(running)
        } catch (e: RuntimeException) {
            Log.e(TAG, "Camera didn't start", e)
            report(CameraStatus.Failed(CameraProblem.OTHER))
        }
    }

    /** Takes the state the camera reports after it was started. */
    fun onState(state: CameraState) {
        val error = state.error
        if (error != null) {
            Log.e(TAG, "Camera error ${error.code}", error.cause)
            report(CameraStatus.Failed(problemFor(error.code)))
        } else if (state.type == CameraState.Type.OPEN) {
            report(running)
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
