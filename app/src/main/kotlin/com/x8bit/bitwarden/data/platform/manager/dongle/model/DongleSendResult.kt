package com.x8bit.bitwarden.data.platform.manager.dongle.model

/**
 * The result of sending a field to a dongle.
 */
sealed class DongleSendResult {
    /**
     * The dongle decrypted the message, typed the text and reported `OK`.
     */
    data object Success : DongleSendResult()

    /**
     * The send failed. Nothing was typed unless the [error] says otherwise.
     */
    data class Error(val error: DongleSendError) : DongleSendResult()
}

/**
 * The reasons a send to a dongle can fail.
 */
enum class DongleSendError {
    /**
     * The field is empty, so there is nothing to send.
     */
    EMPTY_TEXT,

    /**
     * The text is longer than the dongle accepts.
     */
    TEXT_TOO_LONG,

    /**
     * The text has a character the dongle cannot type (only printable US-ASCII is supported).
     */
    UNSUPPORTED_CHARACTERS,

    /**
     * The phone has no Bluetooth Low Energy support.
     */
    BLUETOOTH_UNAVAILABLE,

    /**
     * Bluetooth is turned off.
     */
    BLUETOOTH_DISABLED,

    /**
     * The Bluetooth permissions were not granted.
     */
    BLUETOOTH_PERMISSION_DENIED,

    /**
     * No dongle advertising the scanned id was found.
     */
    DONGLE_NOT_FOUND,

    /**
     * Connecting to the dongle or setting up the connection failed.
     */
    CONNECTION_FAILED,

    /**
     * The dongle did not report a status in time.
     */
    TIMEOUT,

    /**
     * The dongle could not decrypt the message, usually because its key changed.
     */
    DONGLE_DECRYPT_FAILED,

    /**
     * The dongle has already seen this message.
     */
    DONGLE_REPLAY,

    /**
     * The dongle rejected the text as too long.
     */
    DONGLE_TOO_LONG,

    /**
     * The dongle rejected a character in the text.
     */
    DONGLE_CHARSET,

    /**
     * The dongle is still typing a previous message.
     */
    DONGLE_BUSY,

    /**
     * The dongle sent a status the app does not know.
     */
    DONGLE_UNKNOWN_STATUS,
}
