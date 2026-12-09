package com.x8bit.bitwarden.ui.vault.feature.donglesend.camera

import android.hardware.camera2.CameraCharacteristics
import android.os.Build
import android.util.Size
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.compose.CameraXViewfinder
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.InitializationException
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.ZoomState
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.viewfinder.compose.MutableCoordinateTransformer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.x8bit.bitwarden.ui.vault.feature.donglesend.model.DongleCameraLens
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import timber.log.Timber
import java.util.concurrent.Executors

/**
 * How long the focus ring stays on screen after a tap.
 */
private const val FOCUS_RING_DURATION_MS: Long = 1_000L

/**
 * How long a tap-to-focus point is held before returning to continuous autofocus.
 */
private const val TAP_TO_FOCUS_DURATION_MS: Long = 3_000L

/**
 * The analysis resolution. The dongle's QR code is small, so analyze more pixels than CameraX's
 * 640x480 default.
 */
private const val ANALYSIS_TARGET_WIDTH: Int = 1600
private const val ANALYSIS_TARGET_HEIGHT: Int = 1200
private val ANALYSIS_TARGET_SIZE: Size = Size(ANALYSIS_TARGET_WIDTH, ANALYSIS_TARGET_HEIGHT)

/**
 * The camera preview for scanning a dongle's QR code.
 *
 * It binds the [lens] back camera, reports whether the phone has a close-up camera, keeps the
 * camera's zoom in [controller], and supports tap to focus and pinch to zoom. Between taps the
 * camera uses CameraX's default continuous autofocus.
 *
 * @param lens The back camera to use.
 * @param controller Holds the zoom of the bound camera.
 * @param analyzer The analyzer that receives the frames.
 * @param onCloseUpCameraAvailabilityReceive Called with whether a close-up camera exists.
 * @param cameraErrorReceive Called when the camera can't be started.
 * @param modifier The [Modifier] for this composable.
 */
@Suppress("LongMethod")
@Composable
fun DongleCameraPreview(
    lens: DongleCameraLens,
    controller: DongleCameraController,
    analyzer: ImageAnalysis.Analyzer,
    onCloseUpCameraAvailabilityReceive: (Boolean) -> Unit,
    cameraErrorReceive: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Draw nothing in tests to avoid flaky HardwareRenderer issues, like CameraPreview.
    if ("robolectric" == Build.FINGERPRINT) return
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnAvailability by rememberUpdatedState(onCloseUpCameraAvailabilityReceive)
    val currentCameraErrorReceive by rememberUpdatedState(cameraErrorReceive)

    val surfaceRequests = remember { MutableStateFlow<SurfaceRequest?>(null) }
    val preview = remember {
        Preview.Builder().build().apply {
            setSurfaceProvider { request -> surfaceRequests.value = request }
        }
    }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(analysisExecutor) {
        onDispose { analysisExecutor.shutdown() }
    }
    val imageAnalysis = remember(analyzer) {
        ImageAnalysis.Builder()
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            ANALYSIS_TARGET_SIZE,
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER,
                        ),
                    )
                    .build(),
            )
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
            .apply { setAnalyzer(analysisExecutor, analyzer) }
    }

    LaunchedEffect(lens, imageAnalysis) {
        val camera = try {
            val provider = ProcessCameraProvider.awaitInstance(context = context)
            val backCameraInfos = provider.availableCameraInfos
                .filter { it.lensFacing == CameraSelector.LENS_FACING_BACK }
            val backCameras = backCameraInfos.map { it.toDongleBackCamera() }
            val choice = backCameras.toDongleCameraChoice()
            if (choice == null) {
                currentCameraErrorReceive()
                return@LaunchedEffect
            }
            currentOnAvailability(choice.closeUp != null)
            val target = when (lens) {
                DongleCameraLens.NORMAL -> choice.normal
                DongleCameraLens.CLOSE_UP -> choice.closeUp ?: choice.normal
            }
            val targetInfo = backCameraInfos[backCameras.indexOf(target)]
            provider.unbindAll()
            provider.bindToLifecycle(
                lifecycleOwner = lifecycleOwner,
                cameraSelector = targetInfo.cameraSelector,
                useCases = arrayOf(preview, imageAnalysis),
            )
        } catch (e: IllegalStateException) {
            onCameraError(e, currentCameraErrorReceive)
            return@LaunchedEffect
        } catch (e: IllegalArgumentException) {
            onCameraError(e, currentCameraErrorReceive)
            return@LaunchedEffect
        } catch (e: InitializationException) {
            onCameraError(e, currentCameraErrorReceive)
            return@LaunchedEffect
        }

        controller.attach(camera.cameraControl)
        val zoomObserver = Observer<ZoomState> {
            controller.onZoomStateChange(
                minZoomRatio = it.minZoomRatio,
                maxZoomRatio = it.maxZoomRatio,
                zoomRatio = it.zoomRatio,
            )
        }
        camera.cameraInfo.zoomState.observe(lifecycleOwner, zoomObserver)
        try {
            awaitCancellation()
        } finally {
            camera.cameraInfo.zoomState.removeObserver(zoomObserver)
            controller.detach()
        }
    }

    val surfaceRequest by surfaceRequests.collectAsState()
    var focusPoint by remember { mutableStateOf<Offset?>(null) }
    LaunchedEffect(focusPoint) {
        if (focusPoint != null) {
            delay(FOCUS_RING_DURATION_MS)
            focusPoint = null
        }
    }
    Box(modifier = modifier) {
        surfaceRequest?.let { request ->
            CameraXViewfinder(
                surfaceRequest = request,
                coordinateTransformer = remember { MutableCoordinateTransformer() },
                isTapToFocusEnabled = true,
                onTapToFocus = { offset, _ -> focusPoint = offset },
                autoCancelDurationMillis = TAP_TO_FOCUS_DURATION_MS,
                isPinchToZoomEnabled = true,
                onZoomRatioChanged = { controller.changeZoomRatio(it) },
                modifier = Modifier.fillMaxSize(),
            )
        }
        focusPoint?.let { point ->
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    color = Color.White,
                    radius = 32.dp.toPx(),
                    center = point,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        }
    }
}

private fun onCameraError(error: Exception, cameraErrorReceive: () -> Unit) {
    Timber.w(error, "Could not start the dongle scan camera")
    cameraErrorReceive()
}

@OptIn(ExperimentalCamera2Interop::class)
private fun CameraInfo.toDongleBackCamera(): DongleBackCamera {
    val camera2Info = Camera2CameraInfo.from(this)
    return DongleBackCamera(
        id = camera2Info.cameraId,
        intrinsicZoomRatio = intrinsicZoomRatio,
        minimumFocusDistanceDiopters = camera2Info
            .getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE)
            ?: 0f,
    )
}
