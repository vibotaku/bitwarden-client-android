package com.x8bit.bitwarden.data.platform.manager.dongle

import com.x8bit.bitwarden.data.platform.manager.dongle.model.DongleField
import com.x8bit.bitwarden.data.platform.manager.dongle.model.DongleQrCode
import com.x8bit.bitwarden.data.platform.manager.dongle.model.DongleSendResult

/**
 * Sends a login field to a T-Dongle-S3, which types it as a USB keyboard.
 */
interface DongleSendManager {
    /**
     * Validates the [text], encrypts it for the dongle in the [qrCode] and sends it over BLE.
     */
    suspend fun send(
        qrCode: DongleQrCode,
        field: DongleField,
        text: String,
    ): DongleSendResult
}
