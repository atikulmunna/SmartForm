package com.app.smartform.camera

import android.os.SystemClock
import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.app.smartform.gesture.Gesture
import com.app.smartform.gesture.GestureDetector
import com.app.smartform.hand.HandFrame
import com.app.smartform.hand.HandPace
import com.app.smartform.hand.HandProcessor
import com.app.smartform.pose.PoseFrame
import com.app.smartform.pose.PoseProcessor
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Feeds one stream of camera frames to both models: every frame to the body model, and a copy
 * of the ones [pace] picks to the hand model, which works on [handThread] meanwhile. Two
 * separate streams would be simpler, but not every phone can run them next to the preview.
 */
class FrameAnalyzer(
    private val poses: PoseProcessor,
    private val hands: HandProcessor,
    private val handThread: Executor,
    private val pace: HandPace,
    private val onPoseFrame: (PoseFrame) -> Unit,
    private val onHandFrame: (HandFrame) -> Unit
) : ImageAnalysis.Analyzer {

    private val handsBusy = AtomicBoolean(false)

    override fun analyze(image: ImageProxy) {
        val nowMs = SystemClock.uptimeMillis()
        if (hands.available && !handsBusy.get() && pace.isDue(nowMs)) lookForHands(image, nowMs)
        // Closes the frame when it's done with it, and the camera then sends the next one.
        poses.process(image, isFrontCamera = true, onPoseFrame = onPoseFrame)
    }

    private fun lookForHands(image: ImageProxy, nowMs: Long) {
        try {
            hands.copy(image)
            handsBusy.set(true)
            handThread.execute { detectHands(nowMs) }
        } catch (e: RuntimeException) {
            Log.e(TAG, "Couldn't pass a frame on to hand tracking", e)
        }
    }

    private fun detectHands(nowMs: Long) {
        try {
            val frame = hands.detect(nowMs) ?: return
            if (GestureDetector.detect(frame) != Gesture.None) pace.sawGesture(nowMs)
            onHandFrame(frame)
        } catch (e: RuntimeException) {
            Log.e(TAG, "Hand tracking failed for a frame", e)
        } finally {
            handsBusy.set(false)
        }
    }

    private companion object {
        const val TAG = "FrameAnalyzer"
    }
}
