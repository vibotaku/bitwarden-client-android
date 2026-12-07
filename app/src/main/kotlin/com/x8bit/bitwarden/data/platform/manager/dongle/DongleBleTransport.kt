package com.x8bit.bitwarden.data.platform.manager.dongle

import com.x8bit.bitwarden.data.platform.manager.dongle.model.DongleSendResult

/**
 * Delivers an already encrypted message to a dongle over Bluetooth Low Energy.
 */
interface DongleBleTransport {
    /**
     * Scans for the dongle advertising [advertisedName], connects, negotiates the MTU, subscribes
     * to the status, writes the length-prefixed [message], waits for the status notification and
     * disconnects.
     */
    suspend fun send(advertisedName: String, message: ByteArray): DongleSendResult
}
