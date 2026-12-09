package com.x8bit.bitwarden.data.platform.manager.dongle.model

import kotlinx.serialization.Serializable

/**
 * The login field that is sent to a dongle.
 *
 * @property protocolValue The value of the `t` key in the message's JSON plaintext.
 */
@Serializable
enum class DongleField(val protocolValue: String) {
    /**
     * The login's username.
     */
    USERNAME(protocolValue = "u"),

    /**
     * The login's password.
     */
    PASSWORD(protocolValue = "p"),
}
