package com.x8bit.bitwarden.data.platform.manager.dongle

import com.bitwarden.core.data.manager.dispatcher.FakeDispatcherManager
import com.x8bit.bitwarden.data.platform.manager.dongle.model.DongleField
import com.x8bit.bitwarden.data.platform.manager.dongle.model.DongleQrCode
import com.x8bit.bitwarden.data.platform.manager.dongle.model.DongleSendError
import com.x8bit.bitwarden.data.platform.manager.dongle.model.DongleSendResult
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.security.SecureRandom
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class DongleSendManagerTest {

    private val transport: DongleBleTransport = mockk()
    private val secureRandom: SecureRandom = mockk {
        every { nextBytes(any()) } answers {
            val bytes = firstArg<ByteArray>()
            bytes.indices.forEach { bytes[it] = it.toByte() }
        }
    }
    private val clock: Clock = Clock.fixed(Instant.ofEpochSecond(1_700_000_000L), ZoneOffset.UTC)

    private val manager: DongleSendManager = DongleSendManagerImpl(
        transport = transport,
        clock = clock,
        secureRandom = secureRandom,
        dispatcherManager = FakeDispatcherManager(),
    )

    @Test
    fun `send should encrypt the text and send it to the scanned dongle`() = runTest {
        val message = slot<ByteArray>()
        coEvery {
            transport.send(advertisedName = "BWD-A1B2C3", message = capture(message))
        } returns DongleSendResult.Success

        val result = manager.send(
            qrCode = createQrCode(),
            field = DongleField.USERNAME,
            text = "bwd-test-123",
        )

        assertEquals(DongleSendResult.Success, result)
        // With the test vector's key, nonce and time this is the protocol test vector.
        assertArrayEquals(
            (
                "01000102030405060708090a0b3c20a239ffc7b739a163e1a98bcb1a1ae7fbf351830f724d" +
                    "0a54c7a93f1d73903b2199cc9ff122a844944f90a8b3b1fc5c9855e21a62cb867c0964b8"
                )
                .chunked(2)
                .map { it.toInt(16).toByte() }
                .toByteArray(),
            message.captured,
        )
    }

    @Test
    fun `send should return the transport error`() = runTest {
        coEvery {
            transport.send(advertisedName = any(), message = any())
        } returns DongleSendResult.Error(DongleSendError.DONGLE_NOT_FOUND)

        val result = manager.send(
            qrCode = createQrCode(),
            field = DongleField.PASSWORD,
            text = "password",
        )

        assertEquals(DongleSendResult.Error(DongleSendError.DONGLE_NOT_FOUND), result)
    }

    @Test
    fun `send should not contact the dongle when the text cannot be typed`() = runTest {
        mapOf(
            "" to DongleSendError.EMPTY_TEXT,
            "x".repeat(257) to DongleSendError.TEXT_TOO_LONG,
            "pässword" to DongleSendError.UNSUPPORTED_CHARACTERS,
        ).forEach { (text, error) ->
            val result = manager.send(
                qrCode = createQrCode(),
                field = DongleField.PASSWORD,
                text = text,
            )

            assertEquals(DongleSendResult.Error(error), result)
        }
        coVerify(exactly = 0) { transport.send(advertisedName = any(), message = any()) }
    }

    private fun createQrCode(): DongleQrCode =
        DongleQrCode(dongleId = "A1B2C3", sessionKey = ByteArray(32) { it.toByte() })
}
