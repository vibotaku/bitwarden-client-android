package com.x8bit.bitwarden.data.platform.manager.dongle

import com.bitwarden.core.data.manager.dispatcher.DispatcherManager
import com.x8bit.bitwarden.data.platform.manager.dongle.model.DongleField
import com.x8bit.bitwarden.data.platform.manager.dongle.model.DongleQrCode
import com.x8bit.bitwarden.data.platform.manager.dongle.model.DongleSendError
import com.x8bit.bitwarden.data.platform.manager.dongle.model.DongleSendResult
import kotlinx.coroutines.withContext
import java.security.SecureRandom
import java.time.Clock

/**
 * The default implementation of [DongleSendManager].
 */
class DongleSendManagerImpl(
    private val transport: DongleBleTransport,
    private val clock: Clock,
    private val secureRandom: SecureRandom,
    private val dispatcherManager: DispatcherManager,
) : DongleSendManager {

    override suspend fun send(
        qrCode: DongleQrCode,
        field: DongleField,
        text: String,
    ): DongleSendResult {
        DongleMessageCodec.validateText(text)?.let { return DongleSendResult.Error(it) }
        val message = withContext(dispatcherManager.default) {
            val plaintext = DongleMessageCodec.buildPlaintext(
                field = field,
                text = text,
                timestampSeconds = clock.instant().epochSecond,
            )
            val nonce = ByteArray(DongleProtocol.NONCE_LENGTH_BYTES)
                .also { secureRandom.nextBytes(it) }
            try {
                DongleMessageCodec.encrypt(qrCode = qrCode, plaintext = plaintext, nonce = nonce)
            } finally {
                plaintext.fill(0)
            }
        }
        if (message.size !in DongleMessageCodec.messageLengthRange) {
            return DongleSendResult.Error(DongleSendError.TEXT_TOO_LONG)
        }
        return withContext(dispatcherManager.io) {
            transport.send(advertisedName = qrCode.advertisedName, message = message)
        }
    }
}
