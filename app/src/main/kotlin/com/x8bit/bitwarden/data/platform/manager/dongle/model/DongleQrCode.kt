package com.x8bit.bitwarden.data.platform.manager.dongle.model

import com.x8bit.bitwarden.data.platform.manager.dongle.DongleProtocol

/**
 * The contents of the QR code shown on a dongle's screen.
 *
 * @property dongleId The dongle's short id (6 uppercase hex characters).
 * @property sessionKey The dongle's current 32-byte AES-256 session key.
 */
class DongleQrCode(
    val dongleId: String,
    sessionKey: ByteArray,
) {
    private val key: ByteArray = sessionKey.copyOf()

    /**
     * A copy of the session key.
     */
    val sessionKey: ByteArray get() = key.copyOf()

    /**
     * The BLE name the dongle advertises.
     */
    val advertisedName: String get() = DongleProtocol.advertisedName(dongleId = dongleId)

    /**
     * Overwrites the session key in memory. Call this once the key is no longer needed.
     */
    fun clear() {
        key.fill(0)
    }

    override fun equals(other: Any?): Boolean =
        other is DongleQrCode && other.dongleId == dongleId && other.key.contentEquals(key)

    override fun hashCode(): Int = 31 * dongleId.hashCode() + key.contentHashCode()

    // Never include the key in logs or crash reports.
    override fun toString(): String = "DongleQrCode(dongleId=$dongleId, sessionKey=<redacted>)"
}
