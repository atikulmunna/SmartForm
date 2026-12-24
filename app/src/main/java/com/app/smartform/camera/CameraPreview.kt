package com.app.smartform.camera

import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.app.smartform.hand.HandFrame
import com.app.smartform.hand.HandProcessor
import com.app.smartform.pose.PoseFrame
import com.app.smartform.pose.PoseProcessor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

private const val TAG = "CameraPreview"

/**
 * Shows the front camera and feeds its frames to the pose and hand models.
 *
 * @param active  false turns the camera off, and with it both models.
 * @param attempt change this to start the camera again after a failure.
 */
@Composable
fun CameraPreview(
    modifier: Modifier = Modifier,
    active: Boolean = true,
    attempt: Int = 0,
    onPoseFrame: (PoseFrame) -> Unit,
    onHandFrame: (HandFrame?) -> Unit,
    onStatus: (CameraStatus) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    val poseExecutor: ExecutorService = remember { Executors.newSingleThreadExecutor() }
    val handExecutor: ExecutorService = remember { Executors.newSingleThreadExecutor() }

    val poseProcessor = remember { PoseProcessor(context) }
    val handProcessor = remember { HandProcessor(context) }

    // Declared before the camera effect, so it is cleaned up after the camera has stopped.
    DisposableEffect(Unit) {
        onDispose {
            // Closed on their own threads, so a frame still being read can finish first.
            poseExecutor.execute { runCatching { poseProcessor.close() } }
            handExecutor.execute { runCatching { handProcessor.close() } }
            poseExecutor.shutdown()
            handExecutor.shutdown()
        }
    }

    DisposableEffect(lifecycleOwner, active, attempt) {
        if (!active) return@DisposableEffect onDispose { }

        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        var stopped = false
        var stopWatching = {}

        val listener = Runnable {
            if (stopped) return@Runnable
            val cameraProvider = runCatching { cameraProviderFuture.get() }.getOrElse {
                Log.e(TAG, "Camera service didn't start", it)
                onStatus(CameraStatus.Failed(CameraProblem.OTHER))
                return@Runnable
            }

            val preview = Preview.Builder()
                .build()
                .also { it.setSurfaceProvider(previewView.surfaceProvider) }

            val selector = CameraSelector.DEFAULT_FRONT_CAMERA
            val isFrontCamera = true
            if (!runCatching { cameraProvider.hasCamera(selector) }.getOrDefault(false)) {
                onStatus(CameraStatus.Failed(CameraProblem.NO_FRONT_CAMERA))
                return@Runnable
            }

            // Pose: YUV (ML Kit-safe)
            val poseAnalysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                .build()

            poseAnalysis.setAnalyzer(poseExecutor) { imageProxy ->
                poseProcessor.process(
                    imageProxy = imageProxy,
                    isFrontCamera = isFrontCamera,
                    onPoseFrame = onPoseFrame
                )
                // PoseProcessor closes imageProxy asynchronously (in addOnCompleteListener)
            }

            // Hands: RGBA (MediaPipe-friendly)
            val handAnalysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .build()

            handAnalysis.setAnalyzer(handExecutor) { imageProxy ->
                // Use camera timestamp (ns) -> ms. More stable than uptimeMillis().
                val tsMs = imageProxy.imageInfo.timestamp / 1_000_000L

                try {
                    handProcessor.process(
                        imageProxy = imageProxy,
                        isFrontCamera = isFrontCamera,
                        timestampMs = tsMs,
                        onHandFrame = onHandFrame
                    )
                } catch (t: Throwable) {
                    Log.e(TAG, "Hand analysis failed for a frame", t)
                    onHandFrame(null)
                } finally {
                    // HandProcessor does NOT close, so we close here.
                    runCatching { imageProxy.close() }
                }
            }

            lateinit var starter: CameraStarter
            starter = CameraStarter(
                withHands = handProcessor.available,
                bind = { withHands ->
                    stopWatching()
                    cameraProvider.unbindAll()
                    val streams = listOfNotNull(preview, poseAnalysis, handAnalysis.takeIf { withHands })
                    val state = cameraProvider
                        .bindToLifecycle(lifecycleOwner, selector, *streams.toTypedArray())
                        .cameraInfo.cameraState
                    val observer = Observer<CameraState> { starter.onState(it) }
                    stopWatching = { state.removeObserver(observer) }
                    state.observe(lifecycleOwner, observer)
                },
                report = onStatus
            )
            starter.start()
        }

        cameraProviderFuture.addListener(listener, ContextCompat.getMainExecutor(context))

        onDispose {
            stopped = true
            stopWatching()
            // Not ready yet means nothing was started. Waiting for it here would freeze the app.
            if (cameraProviderFuture.isDone) runCatching { cameraProviderFuture.get().unbindAll() }
        }
    }

    AndroidView(modifier = modifier, factory = { previewView })
}
