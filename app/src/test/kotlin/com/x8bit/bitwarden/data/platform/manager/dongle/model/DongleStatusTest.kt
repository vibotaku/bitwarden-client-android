package com.x8bit.bitwarden.data.platform.manager.dongle.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class DongleStatusTest {

    @Test
    fun `fromBytes should parse every protocol status`() {
        mapOf(
            "OK" to DongleStatus.OK,
            "ERR_DECRYPT" to DongleStatus.ERR_DECRYPT,
            "ERR_REPLAY" to DongleStatus.ERR_REPLAY,
            "ERR_TOO_LONG" to DongleStatus.ERR_TOO_LONG,
            "ERR_CHARSET" to DongleStatus.ERR_CHARSET,
            "BUSY" to DongleStatus.BUSY,
        ).forEach { (wireValue, status) ->
            assertEquals(status, DongleStatus.fromBytes(wireValue.toByteArray(Charsets.US_ASCII)))
        }
    }

    @Test
    fun `fromBytes should return null for unknown or missing statuses`() {
        assertNull(DongleStatus.fromBytes(null))
        assertNull(DongleStatus.fromBytes(ByteArray(0)))
        assertNull(DongleStatus.fromBytes("ok".toByteArray()))
        assertNull(DongleStatus.fromBytes("ERR_NOPE".toByteArray()))
    }

    @Test
    fun `toSendResult should map every status`() {
        assertEquals(DongleSendResult.Success, DongleStatus.OK.toSendResult())
        assertEquals(
            DongleSendResult.Error(DongleSendError.DONGLE_DECRYPT_FAILED),
            DongleStatus.ERR_DECRYPT.toSendResult(),
        )
        assertEquals(
            DongleSendResult.Error(DongleSendError.DONGLE_REPLAY),
            DongleStatus.ERR_REPLAY.toSendResult(),
        )
        assertEquals(
            DongleSendResult.Error(DongleSendError.DONGLE_TOO_LONG),
            DongleStatus.ERR_TOO_LONG.toSendResult(),
        )
        assertEquals(
            DongleSendResult.Error(DongleSendError.DONGLE_CHARSET),
            DongleStatus.ERR_CHARSET.toSendResult(),
        )
        assertEquals(
            DongleSendResult.Error(DongleSendError.DONGLE_BUSY),
            DongleStatus.BUSY.toSendResult(),
        )
    }
}
