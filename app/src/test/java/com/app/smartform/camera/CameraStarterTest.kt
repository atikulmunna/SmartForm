package com.app.smartform.camera

import androidx.camera.core.CameraState
import com.app.smartform.camera.CameraStatus.Failed
import com.app.smartform.camera.CameraStatus.Running
import org.junit.Assert.assertEquals
import org.junit.Test

class CameraStarterTest {

    private val reports = mutableListOf<CameraStatus>()

    private fun starter(withHands: Boolean = true, bind: () -> Unit = {}) =
        CameraStarter(withHands, bind, report = { reports += it })

    private fun error(code: Int) = CameraState.StateError.create(code, RuntimeException())
    private val open = CameraState.create(CameraState.Type.OPEN)

    @Test
    fun workingCamera_isReported_withOrWithoutHands() {
        for (hands in listOf(true, false)) {
            reports.clear()
            val starter = starter(hands)
            starter.start()
            starter.onState(CameraState.create(CameraState.Type.OPENING))
            starter.onState(open)
            assertEquals(setOf<CameraStatus>(Running(withHands = hands)), reports.toSet())
        }
    }

    @Test
    fun cameraThatNeverStarts_isReportedOnce() {
        starter { throw IllegalArgumentException("no such camera") }.start()
        assertEquals(listOf<CameraStatus>(Failed(CameraProblem.OTHER)), reports)
    }

    @Test
    fun cameraTakenByAnotherApp_recoversByItself() {
        val starter = starter()
        starter.start()
        starter.onState(CameraState.create(CameraState.Type.PENDING_OPEN, error(CameraState.ERROR_CAMERA_IN_USE)))
        assertEquals(Failed(CameraProblem.IN_USE), reports.last())
        starter.onState(open)
        assertEquals(Running(withHands = true), reports.last())
    }
}
