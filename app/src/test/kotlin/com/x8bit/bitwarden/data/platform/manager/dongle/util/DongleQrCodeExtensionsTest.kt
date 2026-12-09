package com.x8bit.bitwarden.data.platform.manager.dongle.util

import com.x8bit.bitwarden.data.platform.manager.dongle.model.DongleQrCode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class DongleQrCodeExtensionsTest {

    @Test
    fun `toDongleQrCodeOrNull should parse the protocol test vector QR code`() {
        val result = "BWD1:A1B2C3:$TEST_KEY_BASE64URL".toDongleQrCodeOrNull()

        assertEquals(
            DongleQrCode(dongleId = "A1B2C3", sessionKey = ByteArray(32) { it.toByte() }),
            result,
        )
        assertEquals("BWD-A1B2C3", result?.advertisedName)
    }

    @Test
    fun `toDongleQrCodeOrNull should parse a key using the base64url alphabet`() {
        val result = "BWD1:00FF9A:3q2-7wAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"
            .toDongleQrCodeOrNull()

        val expectedKey = ByteArray(32).apply {
            this[0] = 0xDE.toByte()
            this[1] = 0xAD.toByte()
            this[2] = 0xBE.toByte()
            this[3] = 0xEF.toByte()
        }
        assertEquals(DongleQrCode(dongleId = "00FF9A", sessionKey = expectedKey), result)
    }

    @Test
    fun `toDongleQrCodeOrNull should ignore surrounding whitespace`() {
        val result = "  BWD1:A1B2C3:$TEST_KEY_BASE64URL\n".toDongleQrCodeOrNull()

        assertEquals("A1B2C3", result?.dongleId)
    }

    @Test
    fun `toDongleQrCodeOrNull should reject codes that are not v1 dongle codes`() {
        listOf(
            "",
            "otpauth://totp/Example:alice@example.com?secret=JBSWY3DPEHPK3PXP",
            "https://bitwarden.com",
            // Wrong prefix or version.
            "BWD2:A1B2C3:$TEST_KEY_BASE64URL",
            "bwd1:A1B2C3:$TEST_KEY_BASE64URL",
            // Wrong number of parts.
            "BWD1:A1B2C3",
            "BWD1:A1B2C3:$TEST_KEY_BASE64URL:extra",
            // Bad ids.
            "BWD1:a1b2c3:$TEST_KEY_BASE64URL",
            "BWD1:A1B2C:$TEST_KEY_BASE64URL",
            "BWD1:A1B2C3D:$TEST_KEY_BASE64URL",
            "BWD1:G1B2C3:$TEST_KEY_BASE64URL",
            // Bad keys: padded, standard alphabet, too short, too long.
            "BWD1:A1B2C3:$TEST_KEY_BASE64URL=",
            "BWD1:A1B2C3:3q2+7wAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",
            "BWD1:A1B2C3:${TEST_KEY_BASE64URL.dropLast(1)}",
            "BWD1:A1B2C3:${TEST_KEY_BASE64URL}A",
        ).forEach { text ->
            assertNull(text.toDongleQrCodeOrNull(), "Expected $text to be rejected")
        }
    }

    @Test
    fun `DongleQrCode toString should not reveal the key`() {
        val qrCode = "BWD1:A1B2C3:$TEST_KEY_BASE64URL".toDongleQrCodeOrNull()

        assertFalse(qrCode.toString().contains(TEST_KEY_BASE64URL))
        assertEquals(
            "DongleQrCode(dongleId=A1B2C3, sessionKey=<redacted>)",
            qrCode.toString(),
        )
    }

    @Test
    fun `DongleQrCode clear should zero the key`() {
        val qrCode = requireNotNull("BWD1:A1B2C3:$TEST_KEY_BASE64URL".toDongleQrCodeOrNull())

        qrCode.clear()

        assertEquals(ByteArray(32).toList(), qrCode.sessionKey.toList())
    }
}

private const val TEST_KEY_BASE64URL: String = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8"
