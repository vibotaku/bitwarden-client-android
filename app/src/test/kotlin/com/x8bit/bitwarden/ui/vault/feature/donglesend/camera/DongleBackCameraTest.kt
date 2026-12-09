package com.x8bit.bitwarden.ui.vault.feature.donglesend.camera

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class DongleBackCameraTest {

    @Test
    fun `toDongleCameraChoice should return null without back cameras`() {
        assertNull(emptyList<DongleBackCamera>().toDongleCameraChoice())
    }

    @Test
    fun `toDongleCameraChoice should offer no close-up camera with a single back camera`() {
        assertEquals(
            DongleCameraChoice(normal = MAIN, closeUp = null),
            listOf(MAIN).toDongleCameraChoice(),
        )
    }

    @Test
    fun `toDongleCameraChoice should use an ultra-wide camera for close-up`() {
        assertEquals(
            DongleCameraChoice(normal = MAIN, closeUp = ULTRA_WIDE),
            listOf(MAIN, TELEPHOTO, ULTRA_WIDE).toDongleCameraChoice(),
        )
    }

    @Test
    fun `toDongleCameraChoice should use a macro camera that focuses closer for close-up`() {
        val macro = DongleBackCamera(
            id = "4",
            intrinsicZoomRatio = 1f,
            minimumFocusDistanceDiopters = 33f,
        )

        assertEquals(
            DongleCameraChoice(normal = MAIN, closeUp = macro),
            listOf(MAIN, macro).toDongleCameraChoice(),
        )
    }

    @Test
    fun `toDongleCameraChoice should prefer the camera that focuses closest`() {
        val fixedFocusUltraWide = ULTRA_WIDE.copy(id = "5", minimumFocusDistanceDiopters = 0f)

        assertEquals(
            DongleCameraChoice(normal = MAIN, closeUp = ULTRA_WIDE),
            listOf(MAIN, fixedFocusUltraWide, ULTRA_WIDE).toDongleCameraChoice(),
        )
    }

    @Test
    fun `toDongleCameraChoice should prefer the widest camera when the focus is equal`() {
        val wider = ULTRA_WIDE.copy(id = "6", intrinsicZoomRatio = 0.5f)

        assertEquals(
            DongleCameraChoice(normal = MAIN, closeUp = wider),
            listOf(MAIN, ULTRA_WIDE, wider).toDongleCameraChoice(),
        )
    }

    @Test
    fun `toDongleCameraChoice should not use a telephoto camera for close-up`() {
        assertEquals(
            DongleCameraChoice(normal = MAIN, closeUp = null),
            listOf(MAIN, TELEPHOTO).toDongleCameraChoice(),
        )
    }
}

private val MAIN = DongleBackCamera(
    id = "0",
    intrinsicZoomRatio = 1f,
    minimumFocusDistanceDiopters = 10f,
)

private val TELEPHOTO = DongleBackCamera(
    id = "2",
    intrinsicZoomRatio = 3f,
    minimumFocusDistanceDiopters = 2f,
)

private val ULTRA_WIDE = DongleBackCamera(
    id = "3",
    intrinsicZoomRatio = 0.6f,
    minimumFocusDistanceDiopters = 25f,
)
