package com.x8bit.bitwarden.ui.vault.feature.donglesend.model

/**
 * The back camera used to scan a dongle's QR code.
 */
enum class DongleCameraLens {
    /**
     * The phone's main back camera.
     */
    NORMAL,

    /**
     * An ultra-wide or macro back camera that can focus closer than the main one.
     */
    CLOSE_UP,
}
