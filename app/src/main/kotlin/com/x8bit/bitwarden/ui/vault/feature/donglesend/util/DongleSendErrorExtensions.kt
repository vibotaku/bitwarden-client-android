package com.x8bit.bitwarden.ui.vault.feature.donglesend.util

import android.Manifest
import android.os.Build
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.util.Text
import com.bitwarden.ui.util.asText
import com.x8bit.bitwarden.data.platform.manager.dongle.model.DongleSendError

/**
 * The message shown to the user for a [DongleSendError].
 */
fun DongleSendError.toMessage(): Text = when (this) {
    DongleSendError.EMPTY_TEXT -> BitwardenString.this_field_is_empty_so_there_is_nothing_to_send
    DongleSendError.TEXT_TOO_LONG,
    DongleSendError.DONGLE_TOO_LONG,
        -> BitwardenString.the_dongle_can_type_at_most_256_characters

    DongleSendError.UNSUPPORTED_CHARACTERS,
    DongleSendError.DONGLE_CHARSET,
        -> BitwardenString.the_dongle_can_only_type_printable_us_ascii_characters

    DongleSendError.BLUETOOTH_UNAVAILABLE -> {
        BitwardenString.this_device_does_not_support_bluetooth_low_energy
    }

    DongleSendError.BLUETOOTH_DISABLED -> BitwardenString.bluetooth_is_off_turn_it_on_and_try_again
    DongleSendError.BLUETOOTH_PERMISSION_DENIED -> {
        BitwardenString.to_send_to_your_dongle_we_need_bluetooth_access
    }

    DongleSendError.DONGLE_NOT_FOUND -> BitwardenString.could_not_find_the_dongle
    DongleSendError.CONNECTION_FAILED -> BitwardenString.could_not_connect_to_the_dongle
    DongleSendError.TIMEOUT -> BitwardenString.the_dongle_did_not_respond_in_time
    DongleSendError.DONGLE_DECRYPT_FAILED -> BitwardenString.the_dongle_could_not_read_the_message
    DongleSendError.DONGLE_REPLAY -> BitwardenString.the_dongle_already_received_this_message
    DongleSendError.DONGLE_BUSY -> BitwardenString.the_dongle_is_still_typing
    DongleSendError.DONGLE_UNKNOWN_STATUS -> {
        BitwardenString.the_dongle_sent_an_unexpected_response
    }
}
    .asText()

/**
 * The runtime permissions needed to find and connect to a dongle over Bluetooth Low Energy:
 * `BLUETOOTH_SCAN` and `BLUETOOTH_CONNECT` on Android 12 and later, and fine location before
 * that, because older versions only return BLE scan results with it.
 */
val dongleBluetoothPermissions: Array<String>
    get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }
