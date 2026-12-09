package com.x8bit.bitwarden.data.platform.manager.dongle

import java.util.UUID

/**
 * Constants for v1 of the Bitwarden to T-Dongle-S3 send protocol.
 *
 * The source of truth is `docs/protocol.md` in the vibotaku/bitwarden-dongle-s3 firmware
 * repository. The GATT UUIDs and the chunking details live here so they are easy to change if the
 * firmware changes them.
 */
object DongleProtocol {
    /**
     * The prefix and version tag of the QR code shown by the dongle (`BWD1:<id>:<key>`).
     */
    const val QR_CODE_PREFIX: String = "BWD1"

    /**
     * The prefix of the name the dongle advertises over BLE (`BWD-<id>`).
     */
    const val ADVERTISED_NAME_PREFIX: String = "BWD-"

    /**
     * The length of the dongle's short id, in uppercase hex characters.
     */
    const val DONGLE_ID_LENGTH: Int = 6

    /**
     * The length of the session key in bytes (AES-256).
     */
    const val KEY_LENGTH_BYTES: Int = 32

    /**
     * The first byte of every message.
     */
    const val MESSAGE_VERSION: Byte = 0x01

    /**
     * The AES-GCM nonce length in bytes.
     */
    const val NONCE_LENGTH_BYTES: Int = 12

    /**
     * The AES-GCM authentication tag length in bits.
     */
    const val GCM_TAG_LENGTH_BITS: Int = 128

    /**
     * The maximum number of characters the dongle accepts in one send.
     */
    const val MAX_TEXT_LENGTH: Int = 256

    /**
     * The lowest character the dongle can type (space).
     */
    const val MIN_PRINTABLE_CHAR: Char = ' '

    /**
     * The highest character the dongle can type (tilde).
     */
    const val MAX_PRINTABLE_CHAR: Char = '~'

    /**
     * The MTU the app asks for. The dongle supports up to 247.
     */
    const val REQUESTED_MTU: Int = 247

    /**
     * The default ATT MTU when no MTU has been negotiated.
     */
    const val DEFAULT_MTU: Int = 23

    /**
     * The ATT header overhead of a write request, in bytes.
     */
    const val ATT_WRITE_OVERHEAD: Int = 3

    /**
     * The smallest valid message: version, nonce and tag around an empty ciphertext.
     */
    const val MIN_MESSAGE_LENGTH_BYTES: Int = 29

    /**
     * The largest message the dongle accepts.
     */
    const val MAX_MESSAGE_LENGTH_BYTES: Int = 1024

    /**
     * The size of the big-endian total-length prefix at the start of the first chunk.
     */
    const val LENGTH_PREFIX_BYTES: Int = 2

    /**
     * The custom BWD GATT service.
     */
    val SERVICE_UUID: UUID = UUID.fromString("85e90001-d550-4259-ab1a-20206297538c")

    /**
     * The `rx` characteristic (write with response) that receives the encrypted message.
     */
    val RX_CHARACTERISTIC_UUID: UUID = UUID.fromString("85e90002-d550-4259-ab1a-20206297538c")

    /**
     * The `status` characteristic (notify) that reports the result of a send.
     */
    val STATUS_CHARACTERISTIC_UUID: UUID =
        UUID.fromString("85e90003-d550-4259-ab1a-20206297538c")

    /**
     * The standard Client Characteristic Configuration Descriptor, used to enable notifications.
     */
    val CLIENT_CHARACTERISTIC_CONFIG_UUID: UUID =
        UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    /**
     * How long to scan for the dongle before giving up.
     */
    const val SCAN_TIMEOUT_MS: Long = 15_000L

    /**
     * How long to wait for the connection, service discovery and setup steps.
     */
    const val CONNECT_TIMEOUT_MS: Long = 15_000L

    /**
     * How long to wait for the status notification after the message is written. The dongle
     * types the text before it reports `OK`, which takes a few seconds for long text.
     */
    const val STATUS_TIMEOUT_MS: Long = 15_000L

    /**
     * Builds the advertised BLE name for the dongle with the given [dongleId].
     */
    fun advertisedName(dongleId: String): String = "$ADVERTISED_NAME_PREFIX$dongleId"

    /**
     * Builds the AES-GCM additional authenticated data for the dongle with the given [dongleId].
     */
    fun additionalAuthenticatedData(dongleId: String): ByteArray =
        "$QR_CODE_PREFIX:$dongleId".toByteArray(Charsets.US_ASCII)
}
