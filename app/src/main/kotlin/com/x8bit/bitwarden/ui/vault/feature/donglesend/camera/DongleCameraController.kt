package com.x8bit.bitwarden.ui.vault.feature.donglesend.camera

import androidx.camera.core.CameraControl
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue

/**
 * The highest zoom ratio offered. Further digital zoom only enlarges blur.
 */
private const val MAX_ZOOM_RATIO: Float = 10f

/**
 * Holds the zoom of the camera bound by [DongleCameraPreview] so the scan screen's zoom slider
 * can show and change it.
 */
@Stable
class DongleCameraController {
    private var cameraControl: CameraControl? = null

    /**
     * The lowest zoom ratio of the bound camera.
     */
    var minZoomRatio: Float by mutableFloatStateOf(1f)
        private set

    /**
     * The highest zoom ratio offered for the bound camera.
     */
    var maxZoomRatio: Float by mutableFloatStateOf(1f)
        private set

    /**
     * The current zoom ratio of the bound camera.
     */
    var zoomRatio: Float by mutableFloatStateOf(1f)
        private set

    /**
     * Whether a camera is bound and its zoom can change.
     */
    val isZoomAdjustable: Boolean
        get() = maxZoomRatio > minZoomRatio

    /**
     * Starts controlling the zoom through [cameraControl].
     */
    fun attach(cameraControl: CameraControl) {
        this.cameraControl = cameraControl
    }

    /**
     * Stops controlling the camera and resets the zoom range.
     */
    fun detach() {
        cameraControl = null
        minZoomRatio = 1f
        maxZoomRatio = 1f
        zoomRatio = 1f
    }

    /**
     * Updates the zoom range and ratio from the camera's zoom state.
     */
    fun onZoomStateChange(minZoomRatio: Float, maxZoomRatio: Float, zoomRatio: Float) {
        this.minZoomRatio = minZoomRatio
        this.maxZoomRatio = maxZoomRatio.coerceAtMost(MAX_ZOOM_RATIO).coerceAtLeast(minZoomRatio)
        this.zoomRatio = zoomRatio.coerceIn(this.minZoomRatio, this.maxZoomRatio)
    }

    /**
     * Sets the zoom to [ratio], kept within the offered range.
     */
    fun changeZoomRatio(ratio: Float) {
        val clampedRatio = ratio.coerceIn(minZoomRatio, maxZoomRatio)
        zoomRatio = clampedRatio
        cameraControl?.setZoomRatio(clampedRatio)
    }
}
