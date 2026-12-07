package com.x8bit.bitwarden.data.platform.manager.dongle.util

import com.x8bit.bitwarden.data.platform.manager.dongle.DongleProtocol
import com.x8bit.bitwarden.data.platform.manager.dongle.model.DongleQrCode
import java.util.Base64

private const val QR_CODE_PART_COUNT: Int = 3
private const val BASE64URL_KEY_LENGTH: Int = 43
private val DONGLE_ID_REGEX: Regex = Regex("^[0-9A-F]{${DongleProtocol.DONGLE_ID_LENGTH}}$")
private val BASE64URL_NO_PADDING_REGEX: Regex = Regex("^[A-Za-z0-9_-]{$BASE64URL_KEY_LENGTH}$")

/**
 * Parses a dongle QR code (`BWD1:<id>:<key>`), or returns `null` if the text is not a valid v1
 * dongle QR code.
 */
fun String.toDongleQrCodeOrNull(): DongleQrCode? {
    val parts = this.trim().split(":")
    if (parts.size != QR_CODE_PART_COUNT) return null
    val (prefix, dongleId, encodedKey) = parts
    if (prefix != DongleProtocol.QR_CODE_PREFIX) return null
    if (!DONGLE_ID_REGEX.matches(dongleId)) return null
    if (!BASE64URL_NO_PADDING_REGEX.matches(encodedKey)) return null
    val key = try {
        Base64.getUrlDecoder().decode(encodedKey)
    } catch (_: IllegalArgumentException) {
        return null
    }
    if (key.size != DongleProtocol.KEY_LENGTH_BYTES) {
        key.fill(0)
        return null
    }
    return DongleQrCode(dongleId = dongleId, sessionKey = key).also { key.fill(0) }
}
