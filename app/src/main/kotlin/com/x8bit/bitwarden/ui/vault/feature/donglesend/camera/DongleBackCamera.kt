package com.x8bit.bitwarden.ui.vault.feature.donglesend.camera

/**
 * The properties of a back camera that matter when choosing one to scan a dongle's QR code.
 *
 * @property id The Camera2 id of the camera.
 * @property intrinsicZoomRatio The field of view relative to the default back camera; a value
 * below 1 means an ultra-wide camera.
 * @property minimumFocusDistanceDiopters The closest focus distance in diopters (1 / meters);
 * a larger value focuses closer and 0 means the camera has a fixed focus.
 */
data class DongleBackCamera(
    val id: String,
    val intrinsicZoomRatio: Float,
    val minimumFocusDistanceDiopters: Float,
)

/**
 * The back cameras offered on the dongle scan screen.
 *
 * @property normal The main back camera.
 * @property closeUp The camera used for close-up scans, or `null` if the phone has none.
 */
data class DongleCameraChoice(
    val normal: DongleBackCamera,
    val closeUp: DongleBackCamera?,
)

/**
 * Chooses the normal and close-up cameras from the phone's back cameras, listed in the order
 * CameraX reports them (the first one is the camera CameraX uses by default).
 *
 * The close-up camera is another back camera that is wider (ultra-wide) or focuses closer
 * (macro) than the normal one. If several qualify, the one that focuses closest wins, then the
 * widest. Returns `null` when there is no back camera.
 */
fun List<DongleBackCamera>.toDongleCameraChoice(): DongleCameraChoice? {
    val normal = firstOrNull() ?: return null
    val closeUp = drop(1)
        .filter {
            it.intrinsicZoomRatio < normal.intrinsicZoomRatio ||
                it.minimumFocusDistanceDiopters > normal.minimumFocusDistanceDiopters
        }
        .maxWithOrNull(
            compareBy<DongleBackCamera> { it.minimumFocusDistanceDiopters }
                .thenByDescending { it.intrinsicZoomRatio },
        )
    return DongleCameraChoice(normal = normal, closeUp = closeUp)
}
