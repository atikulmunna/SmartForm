package com.app.smartform.camera

import androidx.camera.core.CameraState
import com.app.smartform.camera.CameraStatus.Failed
import com.app.smartform.camera.CameraStatus.Running
import org.junit.Assert.assertEquals
import org.junit.Test

class CameraStarterTest {

    private val binds = mutableListOf<Boolean>()
    private val reports = mutableListOf<CameraStatus>()

    private fun starter(withHands: Boolean = true, canBind: (withHands: Boolean) -> Boolean = { true }) =
        CameraStarter(
            withHands,
            bind = { hands ->
                binds += hands
                require(canBind(hands)) { "too many streams" }
            },
            report = { reports += it }
        )

    private fun error(code: Int) = CameraState.StateError.create(code, RuntimeException())
    private val open = CameraState.create(CameraState.Type.OPEN)
    private fun openWith(error: CameraState.StateError) = CameraState.create(CameraState.Type.OPEN, error)

    @Test
    fun workingCamera_keepsHandTracking() {
        val starter = starter()
        starter.start()
        starter.onState(CameraState.create(CameraState.Type.OPENING))
        starter.onState(open)
        assertEquals(listOf(true), binds)
        assertEquals(Running(withHands = true), reports.last())
    }

    @Test
    fun refusedStreams_retryWithoutHands() {
        starter(canBind = { hands -> !hands }).start()
        assertEquals(listOf(true, false), binds)
        assertEquals(listOf<CameraStatus>(Running(withHands = false)), reports)
    }

    @Test
    fun streamsFailingLater_retryWithoutHands() {
        val starter = starter()
        val failure = openWith(error(CameraState.ERROR_STREAM_CONFIG))
        starter.start()
        starter.onState(failure)
        starter.onState(failure) // the old state is reported once more before the restart
        starter.onState(open)
        assertEquals(listOf(true, false), binds)
        assertEquals(Running(withHands = false), reports.last())
        assertEquals(emptyList<CameraStatus>(), reports.filterIsInstance<Failed>())
    }

    @Test
    fun streamsFailingEvenWithoutHands_areReported() {
        val starter = starter()
        starter.start()
        repeat(2) { starter.onState(openWith(error(CameraState.ERROR_STREAM_CONFIG))) }
        assertEquals(listOf(true, false), binds)
        assertEquals(Failed(CameraProblem.OTHER), reports.last())
    }

    @Test
    fun cameraThatNeverStarts_isReportedOnce() {
        for (hands in listOf(true, false)) {
            binds.clear()
            reports.clear()
            starter(withHands = hands, canBind = { false }).start()
            assertEquals(if (hands) listOf(true, false) else listOf(false), binds)
            assertEquals(listOf<CameraStatus>(Failed(CameraProblem.OTHER)), reports)
        }
    }

    @Test
    fun cameraTakenByAnotherApp_recoversByItself() {
        val starter = starter()
        starter.start()
        starter.onState(CameraState.create(CameraState.Type.PENDING_OPEN, error(CameraState.ERROR_CAMERA_IN_USE)))
        assertEquals(Failed(CameraProblem.IN_USE), reports.last())
        starter.onState(open)
        assertEquals(Running(withHands = true), reports.last())
        assertEquals(listOf(true), binds)
    }
}
