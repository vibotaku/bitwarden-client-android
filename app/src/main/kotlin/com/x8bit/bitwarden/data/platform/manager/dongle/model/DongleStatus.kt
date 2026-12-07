package com.x8bit.bitwarden.data.platform.manager.dongle.model

/**
 * The statuses a dongle reports on its `status` characteristic, as plain ASCII strings.
 *
 * @property wireValue The ASCII string the dongle sends.
 */
enum class DongleStatus(val wireValue: String) {
    OK(wireValue = "OK"),
    ERR_DECRYPT(wireValue = "ERR_DECRYPT"),
    ERR_REPLAY(wireValue = "ERR_REPLAY"),
    ERR_TOO_LONG(wireValue = "ERR_TOO_LONG"),
    ERR_CHARSET(wireValue = "ERR_CHARSET"),
    BUSY(wireValue = "BUSY"),
    ;

    /**
     * Converts the status to a [DongleSendResult].
     */
    fun toSendResult(): DongleSendResult = when (this) {
        OK -> DongleSendResult.Success
        ERR_DECRYPT -> DongleSendResult.Error(DongleSendError.DONGLE_DECRYPT_FAILED)
        ERR_REPLAY -> DongleSendResult.Error(DongleSendError.DONGLE_REPLAY)
        ERR_TOO_LONG -> DongleSendResult.Error(DongleSendError.DONGLE_TOO_LONG)
        ERR_CHARSET -> DongleSendResult.Error(DongleSendError.DONGLE_CHARSET)
        BUSY -> DongleSendResult.Error(DongleSendError.DONGLE_BUSY)
    }

    @Suppress("UndocumentedPublicClass")
    companion object {
        /**
         * Parses the raw bytes of a status notification, or returns `null` if the status is
         * unknown.
         */
        fun fromBytes(value: ByteArray?): DongleStatus? {
            val text = value?.toString(Charsets.US_ASCII)?.trim() ?: return null
            return entries.firstOrNull { it.wireValue == text }
        }
    }
}
