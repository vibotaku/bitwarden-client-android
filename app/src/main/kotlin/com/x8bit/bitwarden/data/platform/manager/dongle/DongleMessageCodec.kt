package com.x8bit.bitwarden.data.platform.manager.dongle

import com.x8bit.bitwarden.data.platform.manager.dongle.model.DongleField
import com.x8bit.bitwarden.data.platform.manager.dongle.model.DongleQrCode
import com.x8bit.bitwarden.data.platform.manager.dongle.model.DongleSendError
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

private const val AES_ALGORITHM: String = "AES"
private const val AES_GCM_TRANSFORMATION: String = "AES/GCM/NoPadding"
private const val BYTE_MASK: Int = 0xFF
private const val BITS_PER_BYTE: Int = 8

/**
 * Builds the encrypted messages and the BLE frames of the dongle send protocol.
 *
 * Every function here is pure, so the encoding can be checked against the protocol's test vector.
 */
object DongleMessageCodec {

    /**
     * Checks whether the dongle can type the [text], and returns the reason if it cannot.
     */
    fun validateText(text: String): DongleSendError? = when {
        text.isEmpty() -> DongleSendError.EMPTY_TEXT
        text.length > DongleProtocol.MAX_TEXT_LENGTH -> DongleSendError.TEXT_TOO_LONG
        text.any {
            it < DongleProtocol.MIN_PRINTABLE_CHAR || it > DongleProtocol.MAX_PRINTABLE_CHAR
        } -> DongleSendError.UNSUPPORTED_CHARACTERS

        else -> null
    }

    /**
     * Builds the UTF-8 JSON plaintext, `{"t":"u"|"p","v":"<text>","ts":<unix seconds>}`.
     *
     * The [text] must already have passed [validateText], so only `"` and `\` need escaping.
     */
    fun buildPlaintext(
        field: DongleField,
        text: String,
        timestampSeconds: Long,
    ): ByteArray {
        val escaped = StringBuilder(text.length + text.length / 2)
        text.forEach { char ->
            when (char) {
                '"' -> escaped.append("\\\"")
                '\\' -> escaped.append("\\\\")
                else -> escaped.append(char)
            }
        }
        val json = StringBuilder()
            .append("{\"t\":\"")
            .append(field.protocolValue)
            .append("\",\"v\":\"")
            .append(escaped)
            .append("\",\"ts\":")
            .append(timestampSeconds)
            .append('}')
        val bytes = json.toString().toByteArray(Charsets.UTF_8)
        escaped.setLength(0)
        json.setLength(0)
        return bytes
    }

    /**
     * Encrypts the [plaintext] for the dongle in the [qrCode] with the given 12-byte [nonce].
     *
     * Returns `version(1)=0x01 | nonce(12) | AES-256-GCM ciphertext + tag(16)`.
     */
    fun encrypt(
        qrCode: DongleQrCode,
        plaintext: ByteArray,
        nonce: ByteArray,
    ): ByteArray {
        require(nonce.size == DongleProtocol.NONCE_LENGTH_BYTES) { "Invalid nonce length" }
        val key = qrCode.sessionKey
        val cipherText = try {
            Cipher
                .getInstance(AES_GCM_TRANSFORMATION)
                .apply {
                    init(
                        Cipher.ENCRYPT_MODE,
                        SecretKeySpec(key, AES_ALGORITHM),
                        GCMParameterSpec(DongleProtocol.GCM_TAG_LENGTH_BITS, nonce),
                    )
                    updateAAD(DongleProtocol.additionalAuthenticatedData(qrCode.dongleId))
                }
                .doFinal(plaintext)
        } finally {
            key.fill(0)
        }
        return byteArrayOf(DongleProtocol.MESSAGE_VERSION) + nonce + cipherText
    }

    /**
     * Splits the [message] into the writes for the `rx` characteristic: the message is prefixed
     * with its length as 2 big-endian bytes, and the result is cut into pieces of at most
     * [maxChunkSize] bytes.
     */
    fun frame(message: ByteArray, maxChunkSize: Int): List<ByteArray> {
        require(maxChunkSize >= DongleProtocol.LENGTH_PREFIX_BYTES) { "Chunk size too small" }
        require(message.size in messageLengthRange) { "Invalid message length" }
        val frame = byteArrayOf(
            ((message.size shr BITS_PER_BYTE) and BYTE_MASK).toByte(),
            (message.size and BYTE_MASK).toByte(),
        ) + message
        return frame
            .indices
            .step(maxChunkSize)
            .map { start -> frame.copyOfRange(start, minOf(start + maxChunkSize, frame.size)) }
    }

    /**
     * The message lengths the dongle accepts.
     */
    val messageLengthRange: IntRange
        get() = DongleProtocol.MIN_MESSAGE_LENGTH_BYTES..DongleProtocol.MAX_MESSAGE_LENGTH_BYTES
}
