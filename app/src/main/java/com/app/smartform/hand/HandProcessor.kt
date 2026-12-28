package com.app.smartform.hand

import android.content.Context
import android.graphics.Rect
import android.util.Log
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.ByteBufferImageBuilder
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker

/** Finds hands in camera frames: [copy] a frame, then [detect] on another thread. Never both at once. */
class HandProcessor(context: Context) {

    private val picture = UprightPicture()

    // Null if the model asset is missing/corrupt. We degrade to "no gestures"
    // instead of crashing the whole app on first composition.
    private val landmarker: HandLandmarker? = try {
        val baseOptions = BaseOptions.builder()
            .setModelAssetPath("hand_landmarker.task")
            .build()

        val options = HandLandmarker.HandLandmarkerOptions.builder()
            .setBaseOptions(baseOptions)
            .setRunningMode(RunningMode.VIDEO)
            .setNumHands(2)
            .setMinHandDetectionConfidence(0.5f)
            .setMinTrackingConfidence(0.5f)
            .setMinHandPresenceConfidence(0.5f)
            .build()

        HandLandmarker.createFromOptions(context.applicationContext, options)
    } catch (t: Throwable) {
        Log.e(TAG, "Failed to initialize HandLandmarker, gesture control disabled", t)
        null
    }

    /** True when hand tracking (and therefore gesture control) is available. */
    val available: Boolean get() = landmarker != null

    /** Keeps an upright copy of [image], which can be closed afterwards. */
    fun copy(image: ImageProxy) {
        val (y, u, v) = image.planes.map { Plane(it.buffer, it.rowStride, it.pixelStride) }
        picture.copy(y, u, v, image.width, image.height, image.imageInfo.rotationDegrees)
    }

    /** Finds the hands in the last copy. [timestampMs] has to grow from call to call. */
    fun detect(timestampMs: Long): HandFrame? {
        val lm = landmarker ?: return null
        val image = ByteBufferImageBuilder(picture.buffer, picture.width, picture.height, MPImage.IMAGE_FORMAT_RGBA).build()
        val result = lm.detectForVideo(image, timestampMs)

        val hands = result.landmarks().mapIndexed { i, landmarks ->
            val handed = result.handedness()[i].firstOrNull()
            OneHand(
                handedness = handed?.categoryName() ?: "Unknown",
                score = handed?.score() ?: 0f,
                landmarks = landmarks.map { HandPoint(it.x(), it.y(), it.z()) } // normalized
            )
        }
        return HandFrame(
            imageWidth = picture.width,
            imageHeight = picture.height,
            cropRect = Rect(0, 0, picture.width, picture.height),
            isFrontCamera = true,
            timestampMs = timestampMs,
            hands = hands
        )
    }

    fun close() {
        landmarker?.close()
    }

    private companion object {
        const val TAG = "HandProcessor"
    }
}
