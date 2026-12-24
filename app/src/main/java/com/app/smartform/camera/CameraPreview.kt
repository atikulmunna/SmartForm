package com.app.smartform.camera

import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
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
 * @param active false turns the camera off, and with it both models.
 */
@Composable
fun CameraPreview(
    modifier: Modifier = Modifier,
    active: Boolean = true,
    onPoseFrame: (PoseFrame) -> Unit,
    onHandFrame: (HandFrame?) -> Unit,
    onGesturesAvailable: (Boolean) -> Unit = {}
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

    LaunchedEffect(handProcessor) { onGesturesAvailable(handProcessor.available) }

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

    DisposableEffect(lifecycleOwner, active) {
        if (!active) return@DisposableEffect onDispose { }

        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        var stopped = false

        val listener = Runnable {
            if (stopped) return@Runnable
            val cameraProvider = cameraProviderFuture.get()

            val preview = Preview.Builder()
                .build()
                .also { it.setSurfaceProvider(previewView.surfaceProvider) }

            val selector = CameraSelector.DEFAULT_FRONT_CAMERA
            val isFrontCamera = true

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

            runCatching {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
                    preview,
                    poseAnalysis,
                    handAnalysis
                )
            }.onFailure {
                // If binding fails, avoid silent crash; also stop overlays.
                Log.e(TAG, "Failed to bind camera use-cases", it)
                onHandFrame(null)
            }
        }

        cameraProviderFuture.addListener(listener, ContextCompat.getMainExecutor(context))

        onDispose {
            stopped = true
            // Not ready yet means nothing was started. Waiting for it here would freeze the app.
            if (cameraProviderFuture.isDone) runCatching { cameraProviderFuture.get().unbindAll() }
        }
    }

    AndroidView(modifier = modifier, factory = { previewView })
}
