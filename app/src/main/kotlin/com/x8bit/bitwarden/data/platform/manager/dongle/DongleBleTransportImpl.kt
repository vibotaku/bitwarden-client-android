package com.x8bit.bitwarden.data.platform.manager.dongle

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import com.bitwarden.annotation.OmitFromCoverage
import com.x8bit.bitwarden.data.platform.manager.dongle.model.DongleSendError
import com.x8bit.bitwarden.data.platform.manager.dongle.model.DongleSendResult
import com.x8bit.bitwarden.data.platform.manager.dongle.model.DongleStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber

/**
 * The Android implementation of [DongleBleTransport].
 *
 * It never logs the message or any part of it; only the names of protocol events are logged.
 */
@OmitFromCoverage
class DongleBleTransportImpl(
    private val context: Context,
) : DongleBleTransport {

    override suspend fun send(advertisedName: String, message: ByteArray): DongleSendResult {
        val adapter = context
            .getSystemService(BluetoothManager::class.java)
            ?.adapter
            ?: return DongleSendError.BLUETOOTH_UNAVAILABLE.asResult()
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)) {
            return DongleSendError.BLUETOOTH_UNAVAILABLE.asResult()
        }
        if (!hasBluetoothPermissions()) {
            return DongleSendError.BLUETOOTH_PERMISSION_DENIED.asResult()
        }
        if (!adapter.isEnabled) return DongleSendError.BLUETOOTH_DISABLED.asResult()

        return try {
            val device = scanForDongle(adapter = adapter, advertisedName = advertisedName)
                ?: return DongleSendError.DONGLE_NOT_FOUND.asResult()
            GattSession(context = context, device = device).use { it.send(message) }
        } catch (_: SecurityException) {
            Timber.w("Dongle send failed: missing Bluetooth permission")
            DongleSendError.BLUETOOTH_PERMISSION_DENIED.asResult()
        }
    }

    private fun hasBluetoothPermissions(): Boolean {
        val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            listOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        return permissions.all {
            context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun scanForDongle(
        adapter: BluetoothAdapter,
        advertisedName: String,
    ): BluetoothDevice? {
        val scanner = adapter.bluetoothLeScanner ?: return null
        val found = CompletableDeferred<BluetoothDevice?>()
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                if (result.scanRecord?.deviceName == advertisedName) {
                    found.complete(result.device)
                }
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                results.forEach { onScanResult(ScanSettings.CALLBACK_TYPE_ALL_MATCHES, it) }
            }

            override fun onScanFailed(errorCode: Int) {
                Timber.w("Dongle scan failed: $errorCode")
                found.complete(null)
            }
        }
        val filters = listOf(
            ScanFilter
                .Builder()
                .setServiceUuid(ParcelUuid(DongleProtocol.SERVICE_UUID))
                .build(),
        )
        val settings = ScanSettings
            .Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        Timber.d("Dongle scan started")
        scanner.startScan(filters, settings, callback)
        return try {
            withTimeoutOrNull(DongleProtocol.SCAN_TIMEOUT_MS) { found.await() }
        } finally {
            scanner.stopScan(callback)
            Timber.d("Dongle scan stopped")
        }
    }
}

/**
 * The GATT callbacks the [GattSession] waits for.
 */
private sealed class GattEvent {
    data class ConnectionStateChange(val status: Int, val newState: Int) : GattEvent()
    data class MtuChanged(val mtu: Int, val status: Int) : GattEvent()
    data class ServicesDiscovered(val status: Int) : GattEvent()
    data class DescriptorWrite(val status: Int) : GattEvent()
    data class CharacteristicWrite(val status: Int) : GattEvent()
    class StatusNotification(val value: ByteArray) : GattEvent()
}

/**
 * Thrown inside a [GattSession] to end the send early with the given [result].
 */
private class GattSessionEndException(val result: DongleSendResult) : Exception()

private fun fail(error: DongleSendError): Nothing =
    throw GattSessionEndException(DongleSendResult.Error(error))

/**
 * One connection to a dongle, from connecting to closing.
 */
@SuppressLint("MissingPermission")
@Suppress("TooManyFunctions")
private class GattSession(
    private val context: Context,
    private val device: BluetoothDevice,
) : AutoCloseable {
    private val events = Channel<GattEvent>(capacity = Channel.UNLIMITED)
    private var gatt: BluetoothGatt? = null

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            events.trySend(GattEvent.ConnectionStateChange(status = status, newState = newState))
        }

        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            events.trySend(GattEvent.MtuChanged(mtu = mtu, status = status))
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            events.trySend(GattEvent.ServicesDiscovered(status = status))
        }

        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int,
        ) {
            events.trySend(GattEvent.DescriptorWrite(status = status))
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            events.trySend(GattEvent.CharacteristicWrite(status = status))
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
        ) {
            if (characteristic.uuid == DongleProtocol.STATUS_CHARACTERISTIC_UUID) {
                events.trySend(GattEvent.StatusNotification(value = value.copyOf()))
            }
        }

        @Deprecated("Deprecated in Java")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
        ) {
            // Only called before Android 13.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                onCharacteristicChanged(gatt, characteristic, characteristic.value ?: ByteArray(0))
            }
        }
    }

    suspend fun send(message: ByteArray): DongleSendResult = try {
        connect()
        val mtu = negotiateMtu()
        val (rx, status) = discoverCharacteristics()
        subscribe(status)
        val chunks = DongleMessageCodec.frame(
            message = message,
            maxChunkSize = mtu - DongleProtocol.ATT_WRITE_OVERHEAD,
        )
        Timber.d("Dongle write started (${chunks.size} chunks)")
        chunks.forEach { chunk -> write(rx, chunk) }
        Timber.d("Dongle write finished, waiting for status")
        awaitStatus()
    } catch (e: GattSessionEndException) {
        e.result
    }

    // The 4-argument connectGatt is the overload available on every supported API level.
    @Suppress("DEPRECATION")
    private suspend fun connect() {
        Timber.d("Dongle connecting")
        gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
            ?: fail(DongleSendError.CONNECTION_FAILED)
        val event = awaitEvent<GattEvent.ConnectionStateChange>(DongleProtocol.CONNECT_TIMEOUT_MS)
        if (event.status != BluetoothGatt.GATT_SUCCESS ||
            event.newState != BluetoothProfile.STATE_CONNECTED
        ) {
            fail(DongleSendError.CONNECTION_FAILED)
        }
        Timber.d("Dongle connected")
    }

    private suspend fun negotiateMtu(): Int {
        if (requireGatt().requestMtu(DongleProtocol.REQUESTED_MTU)) {
            val event = awaitEvent<GattEvent.MtuChanged>(DongleProtocol.CONNECT_TIMEOUT_MS)
            if (event.status == BluetoothGatt.GATT_SUCCESS) {
                Timber.d("Dongle MTU ${event.mtu}")
                return event.mtu.coerceIn(DongleProtocol.DEFAULT_MTU, DongleProtocol.REQUESTED_MTU)
            }
        }
        Timber.d("Dongle MTU request failed, using the default")
        return DongleProtocol.DEFAULT_MTU
    }

    private suspend fun discoverCharacteristics(): Pair<
        BluetoothGattCharacteristic,
        BluetoothGattCharacteristic,
        > {
        if (!requireGatt().discoverServices()) {
            fail(DongleSendError.CONNECTION_FAILED)
        }
        val event = awaitEvent<GattEvent.ServicesDiscovered>(DongleProtocol.CONNECT_TIMEOUT_MS)
        if (event.status != BluetoothGatt.GATT_SUCCESS) {
            fail(DongleSendError.CONNECTION_FAILED)
        }
        val service = requireGatt().getService(DongleProtocol.SERVICE_UUID)
            ?: fail(DongleSendError.CONNECTION_FAILED)
        val rx = service.getCharacteristic(DongleProtocol.RX_CHARACTERISTIC_UUID)
            ?: fail(DongleSendError.CONNECTION_FAILED)
        val status = service.getCharacteristic(DongleProtocol.STATUS_CHARACTERISTIC_UUID)
            ?: fail(DongleSendError.CONNECTION_FAILED)
        return rx to status
    }

    @Suppress("DEPRECATION")
    private suspend fun subscribe(status: BluetoothGattCharacteristic) {
        val gatt = requireGatt()
        if (!gatt.setCharacteristicNotification(status, true)) {
            fail(DongleSendError.CONNECTION_FAILED)
        }
        val descriptor = status.getDescriptor(DongleProtocol.CLIENT_CHARACTERISTIC_CONFIG_UUID)
            ?: fail(DongleSendError.CONNECTION_FAILED)
        val value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        val started = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeDescriptor(descriptor, value) == BluetoothStatusCodes.SUCCESS
        } else {
            descriptor.value = value
            gatt.writeDescriptor(descriptor)
        }
        if (!started) fail(DongleSendError.CONNECTION_FAILED)
        val event = awaitEvent<GattEvent.DescriptorWrite>(DongleProtocol.CONNECT_TIMEOUT_MS)
        if (event.status != BluetoothGatt.GATT_SUCCESS) {
            fail(DongleSendError.CONNECTION_FAILED)
        }
        Timber.d("Dongle status subscribed")
    }

    @Suppress("DEPRECATION")
    private suspend fun write(rx: BluetoothGattCharacteristic, chunk: ByteArray) {
        val gatt = requireGatt()
        val writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        val started = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeCharacteristic(rx, chunk, writeType) == BluetoothStatusCodes.SUCCESS
        } else {
            rx.writeType = writeType
            rx.value = chunk
            gatt.writeCharacteristic(rx)
        }
        if (!started) fail(DongleSendError.CONNECTION_FAILED)
        val event = awaitEvent<GattEvent.CharacteristicWrite>(DongleProtocol.CONNECT_TIMEOUT_MS)
        if (event.status != BluetoothGatt.GATT_SUCCESS) {
            fail(DongleSendError.CONNECTION_FAILED)
        }
    }

    private suspend fun awaitStatus(): DongleSendResult {
        val event = awaitEvent<GattEvent.StatusNotification>(DongleProtocol.STATUS_TIMEOUT_MS)
        return event.toResult()
    }

    /**
     * Waits for the next event of type [T]. A disconnect stops the send, and a status
     * notification that arrives early (the dongle can reject a message before all of it is
     * written) ends it with that status.
     */
    private suspend inline fun <reified T : GattEvent> awaitEvent(timeoutMs: Long): T =
        withTimeoutOrNull(timeoutMs) {
            var result: T? = null
            while (result == null) {
                when (val event = events.receive()) {
                    is T -> result = event
                    is GattEvent.StatusNotification -> {
                        throw GattSessionEndException(event.toResult())
                    }
                    is GattEvent.ConnectionStateChange -> {
                        if (event.newState == BluetoothProfile.STATE_DISCONNECTED) {
                            fail(DongleSendError.CONNECTION_FAILED)
                        }
                    }

                    else -> Unit
                }
            }
            result
        }
            ?: fail(DongleSendError.TIMEOUT)

    private fun requireGatt(): BluetoothGatt =
        gatt ?: fail(DongleSendError.CONNECTION_FAILED)

    override fun close() {
        gatt?.let {
            it.disconnect()
            it.close()
            Timber.d("Dongle disconnected")
        }
        gatt = null
        events.close()
    }

    private fun GattEvent.StatusNotification.toResult(): DongleSendResult {
        val status = DongleStatus.fromBytes(value)
        Timber.d("Dongle status ${status?.name ?: "unknown"}")
        val result = status?.toSendResult()
            ?: DongleSendResult.Error(DongleSendError.DONGLE_UNKNOWN_STATUS)
        if (result is DongleSendResult.Error) Timber.w("Dongle send failed: ${result.error}")
        return result
    }
}

private fun DongleSendError.asResult(): DongleSendResult = DongleSendResult.Error(this)
