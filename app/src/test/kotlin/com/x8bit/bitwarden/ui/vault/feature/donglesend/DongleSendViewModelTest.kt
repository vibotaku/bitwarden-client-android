package com.x8bit.bitwarden.ui.vault.feature.donglesend

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.bitwarden.core.data.manager.toast.ToastManager
import com.bitwarden.ui.platform.base.BaseViewModelTest
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.util.asText
import com.bitwarden.vault.CipherView
import com.x8bit.bitwarden.data.platform.manager.dongle.DongleSendManager
import com.x8bit.bitwarden.data.platform.manager.dongle.model.DongleField
import com.x8bit.bitwarden.data.platform.manager.dongle.model.DongleQrCode
import com.x8bit.bitwarden.data.platform.manager.dongle.model.DongleSendError
import com.x8bit.bitwarden.data.platform.manager.dongle.model.DongleSendResult
import com.x8bit.bitwarden.data.vault.manager.model.GetCipherResult
import com.x8bit.bitwarden.data.vault.repository.VaultRepository
import com.x8bit.bitwarden.ui.platform.feature.vaultunlocked.VaultUnlockedGraph
import com.x8bit.bitwarden.ui.vault.feature.donglesend.model.DongleCameraLens
import com.x8bit.bitwarden.ui.vault.feature.donglesend.util.toMessage
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class DongleSendViewModelTest : BaseViewModelTest() {

    private val vaultRepository: VaultRepository = mockk {
        coEvery { getCipher(CIPHER_ID) } returns GetCipherResult.Success(createCipherView())
    }
    private val dongleSendManager: DongleSendManager = mockk {
        coEvery { send(qrCode = any(), field = any(), text = any()) } returns
            DongleSendResult.Success
    }
    private val toastManager: ToastManager = mockk {
        every { show(messageId = any<Int>(), duration = any()) } just runs
    }

    @Test
    fun `initial state should be correct`() {
        val viewModel = createViewModel()

        assertEquals(DEFAULT_STATE, viewModel.stateFlow.value)
        assertEquals(BitwardenString.send_password.asText(), viewModel.stateFlow.value.title)
    }

    @Test
    fun `initial state should not restore a loading dialog`() {
        val viewModel = createViewModel(
            state = DEFAULT_STATE.copy(
                dialog = DongleSendState.DialogState.Loading(
                    message = BitwardenString.sending_to_dongle.asText(),
                ),
            ),
        )

        assertEquals(DEFAULT_STATE, viewModel.stateFlow.value)
    }

    @Test
    fun `CloseClick should emit NavigateBack`() = runTest {
        val viewModel = createViewModel()

        viewModel.eventFlow.test {
            viewModel.trySendAction(DongleSendAction.CloseClick)
            assertEquals(DongleSendEvent.NavigateBack, awaitItem())
        }
    }

    @Test
    fun `CameraPermissionResultReceive granted should enable the camera`() {
        val viewModel = createViewModel()

        viewModel.trySendAction(DongleSendAction.CameraPermissionResultReceive(isGranted = true))

        assertEquals(DEFAULT_STATE.copy(hasCameraPermission = true), viewModel.stateFlow.value)
    }

    @Test
    fun `CameraPermissionResultReceive denied should show the camera permission dialog`() {
        val viewModel = createViewModel()

        viewModel.trySendAction(DongleSendAction.CameraPermissionResultReceive(isGranted = false))

        assertEquals(
            DEFAULT_STATE.copy(dialog = DongleSendState.DialogState.CameraPermissionDenied),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `DismissDialogClick on the camera permission dialog should navigate back`() = runTest {
        val viewModel = createViewModel(
            state = DEFAULT_STATE.copy(dialog = DongleSendState.DialogState.CameraPermissionDenied),
        )

        viewModel.eventFlow.test {
            viewModel.trySendAction(DongleSendAction.DismissDialogClick)
            assertEquals(DongleSendEvent.NavigateBack, awaitItem())
        }
        assertEquals(DEFAULT_STATE, viewModel.stateFlow.value)
    }

    @Test
    fun `DismissDialogClick on an error dialog should clear it to scan again`() = runTest {
        val viewModel = createViewModel(
            state = DEFAULT_STATE.copy(
                dialog = DongleSendState.DialogState.Error(message = "error".asText()),
            ),
        )

        viewModel.eventFlow.test {
            viewModel.trySendAction(DongleSendAction.DismissDialogClick)
            expectNoEvents()
        }
        assertEquals(DEFAULT_STATE, viewModel.stateFlow.value)
    }

    @Test
    fun `AppSettingsClick on the camera dialog should open settings and navigate back`() =
        runTest {
            val viewModel = createViewModel(
                state = DEFAULT_STATE.copy(
                    dialog = DongleSendState.DialogState.CameraPermissionDenied,
                ),
            )

            viewModel.eventFlow.test {
                viewModel.trySendAction(DongleSendAction.AppSettingsClick)
                assertEquals(DongleSendEvent.NavigateToAppSettings, awaitItem())
                assertEquals(DongleSendEvent.NavigateBack, awaitItem())
            }
            assertEquals(DEFAULT_STATE, viewModel.stateFlow.value)
        }

    @Test
    fun `AppSettingsClick on the Bluetooth dialog should open settings`() = runTest {
        val viewModel = createViewModel(
            state = DEFAULT_STATE.copy(
                dialog = DongleSendState.DialogState.BluetoothPermissionDenied,
            ),
        )

        viewModel.eventFlow.test {
            viewModel.trySendAction(DongleSendAction.AppSettingsClick)
            assertEquals(DongleSendEvent.NavigateToAppSettings, awaitItem())
            expectNoEvents()
        }
        assertEquals(DEFAULT_STATE, viewModel.stateFlow.value)
    }

    @Test
    fun `CloseUpCameraAvailabilityReceive should show the camera toggle`() {
        val viewModel = createViewModel()

        viewModel.trySendAction(
            DongleSendAction.CloseUpCameraAvailabilityReceive(isAvailable = true),
        )

        assertEquals(
            DEFAULT_STATE.copy(isCloseUpCameraAvailable = true),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `CameraLensClick should switch between the close-up and normal cameras`() {
        val viewModel = createViewModel(
            state = DEFAULT_STATE.copy(isCloseUpCameraAvailable = true),
        )

        viewModel.trySendAction(DongleSendAction.CameraLensClick(DongleCameraLens.CLOSE_UP))
        assertEquals(
            DEFAULT_STATE.copy(
                isCloseUpCameraAvailable = true,
                cameraLens = DongleCameraLens.CLOSE_UP,
            ),
            viewModel.stateFlow.value,
        )

        viewModel.trySendAction(DongleSendAction.CameraLensClick(DongleCameraLens.NORMAL))
        assertEquals(
            DEFAULT_STATE.copy(isCloseUpCameraAvailable = true),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `CameraLensClick for close-up should be ignored without a close-up camera`() {
        val viewModel = createViewModel()

        viewModel.trySendAction(DongleSendAction.CameraLensClick(DongleCameraLens.CLOSE_UP))

        assertEquals(DEFAULT_STATE, viewModel.stateFlow.value)
    }

    @Test
    fun `CloseUpCameraAvailabilityReceive unavailable should fall back to the normal camera`() {
        val viewModel = createViewModel(
            state = DEFAULT_STATE.copy(
                isCloseUpCameraAvailable = true,
                cameraLens = DongleCameraLens.CLOSE_UP,
            ),
        )

        viewModel.trySendAction(
            DongleSendAction.CloseUpCameraAvailabilityReceive(isAvailable = false),
        )

        assertEquals(DEFAULT_STATE, viewModel.stateFlow.value)
    }

    @Test
    fun `CameraSetupErrorReceive should show an error`() {
        val viewModel = createViewModel()

        viewModel.trySendAction(DongleSendAction.CameraSetupErrorReceive)

        assertEquals(
            DEFAULT_STATE.copy(
                dialog = DongleSendState.DialogState.Error(
                    message = BitwardenString.could_not_start_the_camera.asText(),
                ),
            ),
            viewModel.stateFlow.value,
        )
    }

    @Test
    fun `QrCodeScanReceive with a code that is not a dongle code should show an error`() =
        runTest {
            val viewModel = createViewModel()

            viewModel.eventFlow.test {
                viewModel.trySendAction(
                    DongleSendAction.QrCodeScanReceive(qrCode = "otpauth://totp/x?secret=ABC"),
                )
                expectNoEvents()
            }
            assertEquals(
                DEFAULT_STATE.copy(
                    dialog = DongleSendState.DialogState.Error(
                        message = BitwardenString.this_is_not_a_dongle_qr_code.asText(),
                    ),
                ),
                viewModel.stateFlow.value,
            )
            coVerify(exactly = 0) { vaultRepository.getCipher(any()) }
        }

    @Test
    fun `QrCodeScanReceive with a dongle code should request the Bluetooth permissions`() =
        runTest {
            val viewModel = createViewModel()

            viewModel.eventFlow.test {
                viewModel.trySendAction(DongleSendAction.QrCodeScanReceive(qrCode = QR_CODE))
                assertEquals(DongleSendEvent.RequestBluetoothPermissions, awaitItem())
                // Further scans are ignored while the send is pending.
                viewModel.trySendAction(DongleSendAction.QrCodeScanReceive(qrCode = QR_CODE))
                expectNoEvents()
            }
            assertEquals(LOADING_STATE, viewModel.stateFlow.value)
            // Nothing is read or sent before the permissions are granted.
            coVerify(exactly = 0) { vaultRepository.getCipher(any()) }
            coVerify(exactly = 0) { dongleSendManager.send(any(), any(), any()) }
        }

    @Test
    fun `QrCodeScanReceive should be ignored while a dialog is showing`() = runTest {
        val viewModel = createViewModel(
            state = DEFAULT_STATE.copy(
                dialog = DongleSendState.DialogState.Error(message = "error".asText()),
            ),
        )

        viewModel.eventFlow.test {
            viewModel.trySendAction(DongleSendAction.QrCodeScanReceive(qrCode = QR_CODE))
            expectNoEvents()
        }
    }

    @Test
    fun `BluetoothPermissionResultReceive denied should show the Bluetooth dialog`() {
        val viewModel = createViewModel()
        viewModel.trySendAction(DongleSendAction.QrCodeScanReceive(qrCode = QR_CODE))

        viewModel.trySendAction(
            DongleSendAction.BluetoothPermissionResultReceive(isGranted = false),
        )

        assertEquals(
            DEFAULT_STATE.copy(dialog = DongleSendState.DialogState.BluetoothPermissionDenied),
            viewModel.stateFlow.value,
        )
        coVerify(exactly = 0) { dongleSendManager.send(any(), any(), any()) }
    }

    @Test
    fun `BluetoothPermissionResultReceive without a scanned code should do nothing`() {
        val viewModel = createViewModel()

        viewModel.trySendAction(
            DongleSendAction.BluetoothPermissionResultReceive(isGranted = true),
        )

        assertEquals(DEFAULT_STATE, viewModel.stateFlow.value)
        coVerify(exactly = 0) { dongleSendManager.send(any(), any(), any()) }
    }

    @Test
    fun `a successful password send should show Password sent and navigate back`() = runTest {
        var sentKey: ByteArray? = null
        coEvery { dongleSendManager.send(qrCode = any(), field = any(), text = any()) } answers {
            sentKey = firstArg<DongleQrCode>().sessionKey
            DongleSendResult.Success
        }
        val viewModel = createViewModel()

        viewModel.eventFlow.test {
            viewModel.trySendAction(DongleSendAction.QrCodeScanReceive(qrCode = QR_CODE))
            assertEquals(DongleSendEvent.RequestBluetoothPermissions, awaitItem())
            viewModel.trySendAction(
                DongleSendAction.BluetoothPermissionResultReceive(isGranted = true),
            )
            assertEquals(DongleSendEvent.NavigateBack, awaitItem())
        }
        assertEquals(DEFAULT_STATE, viewModel.stateFlow.value)
        coVerify(exactly = 1) {
            dongleSendManager.send(
                qrCode = match { it.dongleId == "A1B2C3" },
                field = DongleField.PASSWORD,
                text = PASSWORD,
            )
        }
        assertEquals(ByteArray(32) { it.toByte() }.toList(), sentKey?.toList())
        verify(exactly = 1) {
            toastManager.show(messageId = BitwardenString.password_sent, duration = any())
        }
    }

    @Test
    fun `a successful username send should show Username sent and navigate back`() = runTest {
        val viewModel = createViewModel(
            state = DEFAULT_STATE.copy(field = DongleField.USERNAME),
        )

        viewModel.eventFlow.test {
            viewModel.trySendAction(DongleSendAction.QrCodeScanReceive(qrCode = QR_CODE))
            assertEquals(DongleSendEvent.RequestBluetoothPermissions, awaitItem())
            viewModel.trySendAction(
                DongleSendAction.BluetoothPermissionResultReceive(isGranted = true),
            )
            assertEquals(DongleSendEvent.NavigateBack, awaitItem())
        }
        coVerify(exactly = 1) {
            dongleSendManager.send(qrCode = any(), field = DongleField.USERNAME, text = USERNAME)
        }
        verify(exactly = 1) {
            toastManager.show(messageId = BitwardenString.username_sent, duration = any())
        }
    }

    @Test
    fun `every send error should show its message and allow scanning again`() = runTest {
        DongleSendError.entries.forEach { error ->
            coEvery {
                dongleSendManager.send(qrCode = any(), field = any(), text = any())
            } returns DongleSendResult.Error(error)
            val viewModel = createViewModel()

            viewModel.eventFlow.test {
                viewModel.trySendAction(DongleSendAction.QrCodeScanReceive(qrCode = QR_CODE))
                assertEquals(DongleSendEvent.RequestBluetoothPermissions, awaitItem())
                viewModel.trySendAction(
                    DongleSendAction.BluetoothPermissionResultReceive(isGranted = true),
                )
                expectNoEvents()
            }

            assertEquals(
                DEFAULT_STATE.copy(
                    dialog = DongleSendState.DialogState.Error(message = error.toMessage()),
                ),
                viewModel.stateFlow.value,
            )

            // After the error is dismissed, a new scan starts a new send.
            viewModel.trySendAction(DongleSendAction.DismissDialogClick)
            viewModel.eventFlow.test {
                viewModel.trySendAction(DongleSendAction.QrCodeScanReceive(qrCode = QR_CODE))
                assertEquals(DongleSendEvent.RequestBluetoothPermissions, awaitItem())
            }
        }
        verify(exactly = 0) { toastManager.show(messageId = any<Int>(), duration = any()) }
    }

    @Test
    fun `send errors should map to the expected messages`() {
        mapOf(
            DongleSendError.DONGLE_DECRYPT_FAILED to
                BitwardenString.the_dongle_could_not_read_the_message,
            DongleSendError.DONGLE_REPLAY to
                BitwardenString.the_dongle_already_received_this_message,
            DongleSendError.DONGLE_TOO_LONG to
                BitwardenString.the_dongle_can_type_at_most_256_characters,
            DongleSendError.DONGLE_CHARSET to
                BitwardenString.the_dongle_can_only_type_printable_us_ascii_characters,
            DongleSendError.DONGLE_BUSY to BitwardenString.the_dongle_is_still_typing,
            DongleSendError.TIMEOUT to BitwardenString.the_dongle_did_not_respond_in_time,
            DongleSendError.DONGLE_NOT_FOUND to BitwardenString.could_not_find_the_dongle,
            DongleSendError.BLUETOOTH_DISABLED to
                BitwardenString.bluetooth_is_off_turn_it_on_and_try_again,
        ).forEach { (error, message) ->
            assertEquals(message.asText(), error.toMessage())
        }
    }

    @Test
    fun `a password the user may not view should not be sent`() = runTest {
        coEvery { vaultRepository.getCipher(CIPHER_ID) } returns GetCipherResult.Success(
            createCipherView(viewPassword = false),
        )
        val viewModel = createViewModel()

        viewModel.trySendAction(DongleSendAction.QrCodeScanReceive(qrCode = QR_CODE))
        viewModel.trySendAction(
            DongleSendAction.BluetoothPermissionResultReceive(isGranted = true),
        )

        assertEquals(
            DEFAULT_STATE.copy(
                dialog = DongleSendState.DialogState.Error(
                    message = DongleSendError.EMPTY_TEXT.toMessage(),
                ),
            ),
            viewModel.stateFlow.value,
        )
        coVerify(exactly = 0) { dongleSendManager.send(any(), any(), any()) }
    }

    @Test
    fun `a cipher that cannot be read should show a generic error`() = runTest {
        listOf(
            GetCipherResult.CipherNotFound,
            GetCipherResult.Failure(error = IllegalStateException()),
        ).forEach { result ->
            coEvery { vaultRepository.getCipher(CIPHER_ID) } returns result
            val viewModel = createViewModel()

            viewModel.trySendAction(DongleSendAction.QrCodeScanReceive(qrCode = QR_CODE))
            viewModel.trySendAction(
                DongleSendAction.BluetoothPermissionResultReceive(isGranted = true),
            )

            assertEquals(
                DEFAULT_STATE.copy(
                    dialog = DongleSendState.DialogState.Error(
                        message = BitwardenString.generic_error_message.asText(),
                    ),
                ),
                viewModel.stateFlow.value,
            )
        }
        coVerify(exactly = 0) { dongleSendManager.send(any(), any(), any()) }
    }

    @Test
    fun `QrCodeScanReceive toString should not reveal the QR code`() {
        assertEquals(
            "QrCodeScanReceive(qrCode=<redacted>)",
            DongleSendAction.QrCodeScanReceive(qrCode = QR_CODE).toString(),
        )
    }

    private fun createViewModel(
        state: DongleSendState? = null,
    ): DongleSendViewModel = DongleSendViewModel(
        route = VaultUnlockedGraph.DongleSendRoute(
            cipherId = CIPHER_ID,
            field = state?.field ?: DongleField.PASSWORD,
        ),
        savedStateHandle = SavedStateHandle().apply { set("state", state) },
        vaultRepository = vaultRepository,
        dongleSendManager = dongleSendManager,
        toastManager = toastManager,
    )

    private fun createCipherView(viewPassword: Boolean = true): CipherView = mockk {
        every { login } returns mockk {
            every { username } returns USERNAME
            every { password } returns PASSWORD
        }
        every { this@mockk.viewPassword } returns viewPassword
    }
}

private const val CIPHER_ID: String = "cipherId"
private const val USERNAME: String = "alice@example.com"
private const val PASSWORD: String = "correct horse battery staple"
private const val QR_CODE: String = "BWD1:A1B2C3:AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8"

private val DEFAULT_STATE: DongleSendState = DongleSendState(
    cipherId = CIPHER_ID,
    field = DongleField.PASSWORD,
    hasCameraPermission = false,
    dialog = null,
)

private val LOADING_STATE: DongleSendState = DEFAULT_STATE.copy(
    dialog = DongleSendState.DialogState.Loading(
        message = BitwardenString.sending_to_dongle.asText(),
    ),
)
