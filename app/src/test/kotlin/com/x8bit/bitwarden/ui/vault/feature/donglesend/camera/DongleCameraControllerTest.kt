package com.x8bit.bitwarden.ui.vault.feature.donglesend.camera

import androidx.camera.core.CameraControl
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DongleCameraControllerTest {

    private val cameraControl: CameraControl = mockk {
        every { setZoomRatio(any()) } returns mockk()
    }
    private val controller = DongleCameraController()

    @Test
    fun `zoom should not be adjustable before a camera reports its zoom range`() {
        assertFalse(controller.isZoomAdjustable)
    }

    @Test
    fun `onZoomStateChange should cap the maximum zoom ratio at 10`() {
        controller.onZoomStateChange(minZoomRatio = 0.6f, maxZoomRatio = 30f, zoomRatio = 1f)

        assertTrue(controller.isZoomAdjustable)
        assertEquals(0.6f, controller.minZoomRatio)
        assertEquals(10f, controller.maxZoomRatio)
        assertEquals(1f, controller.zoomRatio)
    }

    @Test
    fun `onZoomStateChange should keep the zoom ratio within the offered range`() {
        controller.onZoomStateChange(minZoomRatio = 1f, maxZoomRatio = 30f, zoomRatio = 20f)

        assertEquals(10f, controller.zoomRatio)
    }

    @Test
    fun `changeZoomRatio should clamp the ratio and zoom the attached camera`() {
        controller.attach(cameraControl)
        controller.onZoomStateChange(minZoomRatio = 1f, maxZoomRatio = 8f, zoomRatio = 1f)

        controller.changeZoomRatio(3f)
        assertEquals(3f, controller.zoomRatio)
        verify { cameraControl.setZoomRatio(3f) }

        controller.changeZoomRatio(12f)
        assertEquals(8f, controller.zoomRatio)
        verify { cameraControl.setZoomRatio(8f) }

        controller.changeZoomRatio(0.5f)
        assertEquals(1f, controller.zoomRatio)
        verify { cameraControl.setZoomRatio(1f) }
    }

    @Test
    fun `detach should stop zooming the camera and reset the zoom range`() {
        controller.attach(cameraControl)
        controller.onZoomStateChange(minZoomRatio = 1f, maxZoomRatio = 8f, zoomRatio = 2f)

        controller.detach()
        controller.changeZoomRatio(3f)

        assertFalse(controller.isZoomAdjustable)
        assertEquals(1f, controller.zoomRatio)
        verify(exactly = 0) { cameraControl.setZoomRatio(any()) }
    }
}
