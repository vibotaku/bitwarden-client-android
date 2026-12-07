package com.x8bit.bitwarden.data.platform.manager.dongle

import com.x8bit.bitwarden.data.platform.manager.dongle.model.DongleField
import com.x8bit.bitwarden.data.platform.manager.dongle.model.DongleQrCode
import com.x8bit.bitwarden.data.platform.manager.dongle.model.DongleSendError
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class DongleMessageCodecTest {

    @Test
    fun `buildPlaintext should match the protocol test vector plaintext`() {
        val plaintext = DongleMessageCodec.buildPlaintext(
            field = DongleField.USERNAME,
            text = "bwd-test-123",
            timestampSeconds = 1_700_000_000L,
        )

        assertEquals(
            """{"t":"u","v":"bwd-test-123","ts":1700000000}""",
            plaintext.toString(Charsets.UTF_8),
        )
    }

    @Test
    fun `buildPlaintext should use p for passwords and escape quotes and backslashes`() {
        val plaintext = DongleMessageCodec.buildPlaintext(
            field = DongleField.PASSWORD,
            text = """a"b\c/d""",
            timestampSeconds = 42L,
        )

        assertEquals(
            """{"t":"p","v":"a\"b\\c/d","ts":42}""",
            plaintext.toString(Charsets.UTF_8),
        )
    }

    @Test
    fun `encrypt should produce the protocol test vector message`() {
        val plaintext = """{"t":"u","v":"bwd-test-123","ts":1700000000}"""
            .toByteArray(Charsets.UTF_8)

        val message = DongleMessageCodec.encrypt(
            qrCode = TEST_QR_CODE,
            plaintext = plaintext,
            nonce = TEST_NONCE,
        )

        assertEquals(TEST_VECTOR_MESSAGE_HEX, message.toHex())
        assertEquals(73, message.size)
    }

    @Test
    fun `encrypt should produce a message the dongle can decrypt with the AAD`() {
        val plaintext = DongleMessageCodec.buildPlaintext(
            field = DongleField.PASSWORD,
            text = "correct horse battery staple",
            timestampSeconds = 1_700_000_123L,
        )

        val message = DongleMessageCodec.encrypt(
            qrCode = TEST_QR_CODE,
            plaintext = plaintext,
            nonce = TEST_NONCE,
        )

        assertEquals(DongleProtocol.MESSAGE_VERSION, message[0])
        assertArrayEquals(TEST_NONCE, message.copyOfRange(1, 13))
        assertArrayEquals(plaintext, decrypt(message))
    }

    @Test
    fun `encrypt should reject a nonce that is not 12 bytes`() {
        assertThrows<IllegalArgumentException> {
            DongleMessageCodec.encrypt(
                qrCode = TEST_QR_CODE,
                plaintext = ByteArray(1),
                nonce = ByteArray(16),
            )
        }
    }

    @Test
    fun `frame should prefix the length and fit the protocol test vector in one write`() {
        val message = TEST_VECTOR_MESSAGE_HEX.hexToBytes()

        val chunks = DongleMessageCodec.frame(message = message, maxChunkSize = 244)

        assertEquals(1, chunks.size)
        assertEquals("0049$TEST_VECTOR_MESSAGE_HEX", chunks.single().toHex())
    }

    @Test
    fun `frame should split the frame into chunks of at most the chunk size`() {
        val message = ByteArray(600) { it.toByte() }

        val chunks = DongleMessageCodec.frame(message = message, maxChunkSize = 244)

        assertEquals(listOf(244, 244, 114), chunks.map { it.size })
        val frame = chunks.reduce { acc, bytes -> acc + bytes }
        assertEquals(0x02, frame[0].toInt())
        assertEquals(0x58, frame[1].toInt())
        assertArrayEquals(message, frame.copyOfRange(2, frame.size))
    }

    @Test
    fun `frame should work with the default MTU`() {
        val message = ByteArray(29)

        val chunks = DongleMessageCodec.frame(message = message, maxChunkSize = 20)

        assertEquals(listOf(20, 11), chunks.map { it.size })
    }

    @Test
    fun `frame should reject messages outside the accepted length`() {
        assertThrows<IllegalArgumentException> {
            DongleMessageCodec.frame(message = ByteArray(28), maxChunkSize = 244)
        }
        assertThrows<IllegalArgumentException> {
            DongleMessageCodec.frame(message = ByteArray(1025), maxChunkSize = 244)
        }
    }

    @Test
    fun `validateText should accept printable US-ASCII up to 256 characters`() {
        assertNull(DongleMessageCodec.validateText("a"))
        assertNull(DongleMessageCodec.validateText(" !~ P@ss\"w\\rd{}"))
        assertNull(DongleMessageCodec.validateText("x".repeat(256)))
        val allPrintable = (0x20..0x7E).map { it.toChar() }.joinToString(separator = "")
        assertNull(DongleMessageCodec.validateText(allPrintable))
    }

    @Test
    fun `validateText should reject empty, too long and unsupported text`() {
        assertEquals(DongleSendError.EMPTY_TEXT, DongleMessageCodec.validateText(""))
        assertEquals(
            DongleSendError.TEXT_TOO_LONG,
            DongleMessageCodec.validateText("x".repeat(257)),
        )
        listOf("tab\there", "new\nline", "café", "emoji😀", "del\u007F").forEach {
            assertEquals(
                DongleSendError.UNSUPPORTED_CHARACTERS,
                DongleMessageCodec.validateText(it),
            )
        }
    }

    @Test
    fun `the longest valid text should fit in the largest accepted message`() {
        val plaintext = DongleMessageCodec.buildPlaintext(
            field = DongleField.PASSWORD,
            text = "\"".repeat(256),
            timestampSeconds = Long.MAX_VALUE,
        )

        val message = DongleMessageCodec.encrypt(
            qrCode = TEST_QR_CODE,
            plaintext = plaintext,
            nonce = TEST_NONCE,
        )

        assertTrue(message.size in DongleMessageCodec.messageLengthRange)
    }

    private fun decrypt(message: ByteArray): ByteArray =
        Cipher
            .getInstance("AES/GCM/NoPadding")
            .apply {
                init(
                    Cipher.DECRYPT_MODE,
                    SecretKeySpec(TEST_KEY, "AES"),
                    GCMParameterSpec(128, message.copyOfRange(1, 13)),
                )
                updateAAD("BWD1:A1B2C3".toByteArray(Charsets.US_ASCII))
            }
            .doFinal(message.copyOfRange(13, message.size))
}

private val TEST_KEY: ByteArray = ByteArray(32) { it.toByte() }
private val TEST_NONCE: ByteArray = ByteArray(12) { it.toByte() }
private val TEST_QR_CODE: DongleQrCode = DongleQrCode(dongleId = "A1B2C3", sessionKey = TEST_KEY)

/**
 * The 73-byte message from the test vector in the firmware's docs/protocol.md.
 */
private const val TEST_VECTOR_MESSAGE_HEX: String =
    "01000102030405060708090a0b3c20a239ffc7b739a163e1a98bcb1a1ae7fbf351830f724d" +
        "0a54c7a93f1d73903b2199cc9ff122a844944f90a8b3b1fc5c9855e21a62cb867c0964b8"

private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

private fun String.hexToBytes(): ByteArray =
    chunked(2).map { it.toInt(16).toByte() }.toByteArray()
