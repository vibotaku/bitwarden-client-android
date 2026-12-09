package com.x8bit.bitwarden.ui.vault.feature.donglesend

import android.os.Parcelable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.bitwarden.core.data.manager.toast.ToastManager
import com.bitwarden.ui.platform.base.BaseViewModel
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.util.Text
import com.bitwarden.ui.util.asText
import com.bitwarden.vault.CipherView
import com.x8bit.bitwarden.data.platform.manager.dongle.DongleSendManager
import com.x8bit.bitwarden.data.platform.manager.dongle.model.DongleField
import com.x8bit.bitwarden.data.platform.manager.dongle.model.DongleQrCode
import com.x8bit.bitwarden.data.platform.manager.dongle.model.DongleSendError
import com.x8bit.bitwarden.data.platform.manager.dongle.model.DongleSendResult
import com.x8bit.bitwarden.data.platform.manager.dongle.util.toDongleQrCodeOrNull
import com.x8bit.bitwarden.data.vault.manager.model.GetCipherResult
import com.x8bit.bitwarden.data.vault.repository.VaultRepository
import com.x8bit.bitwarden.ui.platform.feature.vaultunlocked.VaultUnlockedGraph
import com.x8bit.bitwarden.ui.vault.feature.donglesend.model.DongleCameraLens
import com.x8bit.bitwarden.ui.vault.feature.donglesend.util.toMessage
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.parcelize.Parcelize
import timber.log.Timber

private const val KEY_STATE = "state"

/**
 * Handles [DongleSendAction] and launches [DongleSendEvent] for the [DongleSendScreen].
 *
 * The credential is only read from the vault after the user scanned a valid dongle QR code and
 * granted the Bluetooth permissions. The credential and the dongle's key are never stored in the
 * state and never logged.
 */
@Suppress("TooManyFunctions")
@HiltViewModel(assistedFactory = DongleSendViewModel.Factory::class)
class DongleSendViewModel @AssistedInject constructor(
    @Assisted route: VaultUnlockedGraph.DongleSendRoute,
    savedStateHandle: SavedStateHandle,
    private val vaultRepository: VaultRepository,
    private val dongleSendManager: DongleSendManager,
    private val toastManager: ToastManager,
) : BaseViewModel<DongleSendState, DongleSendEvent, DongleSendAction>(
    initialState = savedStateHandle[KEY_STATE]
        ?: DongleSendState(
            cipherId = route.cipherId,
            field = route.field,
            hasCameraPermission = false,
            dialog = null,
        ),
) {
    /**
     * The scanned QR code waiting for the Bluetooth permissions. It is kept out of the state so
     * the key is never written to the saved state.
     */
    private var pendingQrCode: DongleQrCode? = null

    /**
     * Factory for creating a [DongleSendViewModel] for a [VaultUnlockedGraph.DongleSendRoute].
     */
    @AssistedFactory
    interface Factory {
        /**
         * Creates a [DongleSendViewModel] for the given [route].
         */
        fun create(route: VaultUnlockedGraph.DongleSendRoute): DongleSendViewModel
    }

    init {
        // A send can't survive process death, so don't restore its loading dialog.
        if (state.dialog is DongleSendState.DialogState.Loading) {
            mutableStateFlow.update { it.copy(dialog = null) }
        }
        stateFlow
            .onEach { savedStateHandle[KEY_STATE] = it }
            .launchIn(viewModelScope)
    }

    override fun handleAction(action: DongleSendAction) {
        when (action) {
            DongleSendAction.CloseClick -> handleCloseClick()
            DongleSendAction.DismissDialogClick -> handleDismissDialogClick()
            DongleSendAction.AppSettingsClick -> handleAppSettingsClick()
            DongleSendAction.CameraSetupErrorReceive -> handleCameraSetupErrorReceive()
            is DongleSendAction.CameraPermissionResultReceive -> {
                handleCameraPermissionResultReceive(action)
            }

            is DongleSendAction.CameraLensClick -> handleCameraLensClick(action)
            is DongleSendAction.CloseUpCameraAvailabilityReceive -> {
                handleCloseUpCameraAvailabilityReceive(action)
            }

            is DongleSendAction.QrCodeScanReceive -> handleQrCodeScanReceive(action)
            is DongleSendAction.BluetoothPermissionResultReceive -> {
                handleBluetoothPermissionResultReceive(action)
            }

            is DongleSendAction.Internal.SendResultReceive -> handleSendResultReceive(action)
        }
    }

    override fun onCleared() {
        clearPendingQrCode()
    }

    private fun handleCloseClick() {
        sendEvent(DongleSendEvent.NavigateBack)
    }

    private fun handleDismissDialogClick() {
        when (state.dialog) {
            DongleSendState.DialogState.CameraPermissionDenied -> {
                sendEvent(DongleSendEvent.NavigateBack)
            }

            is DongleSendState.DialogState.Loading -> return
            else -> Unit
        }
        mutableStateFlow.update { it.copy(dialog = null) }
    }

    private fun handleAppSettingsClick() {
        val dialog = state.dialog
        mutableStateFlow.update { it.copy(dialog = null) }
        sendEvent(DongleSendEvent.NavigateToAppSettings)
        // Without the camera this screen can't do anything, so close it.
        if (dialog == DongleSendState.DialogState.CameraPermissionDenied) {
            sendEvent(DongleSendEvent.NavigateBack)
        }
    }

    private fun handleCameraSetupErrorReceive() {
        showError(BitwardenString.could_not_start_the_camera.asText())
    }

    private fun handleCameraPermissionResultReceive(
        action: DongleSendAction.CameraPermissionResultReceive,
    ) {
        mutableStateFlow.update {
            it.copy(
                hasCameraPermission = action.isGranted,
                dialog = if (action.isGranted) {
                    it.dialog
                } else {
                    DongleSendState.DialogState.CameraPermissionDenied
                },
            )
        }
    }

    private fun handleCameraLensClick(action: DongleSendAction.CameraLensClick) {
        if (action.lens == DongleCameraLens.CLOSE_UP && !state.isCloseUpCameraAvailable) return
        mutableStateFlow.update { it.copy(cameraLens = action.lens) }
    }

    private fun handleCloseUpCameraAvailabilityReceive(
        action: DongleSendAction.CloseUpCameraAvailabilityReceive,
    ) {
        mutableStateFlow.update {
            it.copy(
                isCloseUpCameraAvailable = action.isAvailable,
                cameraLens = if (action.isAvailable) it.cameraLens else DongleCameraLens.NORMAL,
            )
        }
    }

    private fun handleQrCodeScanReceive(action: DongleSendAction.QrCodeScanReceive) {
        // Ignore scans while a dialog is showing or a send is in progress.
        if (state.dialog != null || pendingQrCode != null) return
        val qrCode = action.qrCode.toDongleQrCodeOrNull()
        if (qrCode == null) {
            showError(BitwardenString.this_is_not_a_dongle_qr_code.asText())
            return
        }
        pendingQrCode = qrCode
        mutableStateFlow.update {
            it.copy(
                dialog = DongleSendState.DialogState.Loading(
                    message = BitwardenString.sending_to_dongle.asText(),
                ),
            )
        }
        sendEvent(DongleSendEvent.RequestBluetoothPermissions)
    }

    private fun handleBluetoothPermissionResultReceive(
        action: DongleSendAction.BluetoothPermissionResultReceive,
    ) {
        val qrCode = pendingQrCode ?: return
        if (!action.isGranted) {
            clearPendingQrCode()
            mutableStateFlow.update {
                it.copy(dialog = DongleSendState.DialogState.BluetoothPermissionDenied)
            }
            return
        }
        val field = state.field
        val cipherId = state.cipherId
        viewModelScope.launch {
            val result = try {
                sendField(qrCode = qrCode, cipherId = cipherId, field = field)
            } finally {
                clearPendingQrCode()
            }
            sendAction(DongleSendAction.Internal.SendResultReceive(result = result))
        }
    }

    private suspend fun sendField(
        qrCode: DongleQrCode,
        cipherId: String,
        field: DongleField,
    ): DongleSendOutcome {
        val cipherView = when (val result = vaultRepository.getCipher(cipherId = cipherId)) {
            is GetCipherResult.Success -> result.cipherView
            GetCipherResult.CipherNotFound -> {
                Timber.w("Cipher not found while sending to dongle")
                return DongleSendOutcome.CipherError
            }

            is GetCipherResult.Failure -> {
                Timber.w(result.error, "Failed to decrypt cipher while sending to dongle")
                return DongleSendOutcome.CipherError
            }
        }
        val text = cipherView.textFor(field = field)
            ?: return DongleSendOutcome.Sent(DongleSendResult.Error(DongleSendError.EMPTY_TEXT))
        return DongleSendOutcome.Sent(
            dongleSendManager.send(qrCode = qrCode, field = field, text = text),
        )
    }

    private fun handleSendResultReceive(action: DongleSendAction.Internal.SendResultReceive) {
        when (val outcome = action.result) {
            DongleSendOutcome.CipherError -> {
                showError(BitwardenString.generic_error_message.asText())
            }

            is DongleSendOutcome.Sent -> when (val result = outcome.result) {
                DongleSendResult.Success -> {
                    mutableStateFlow.update { it.copy(dialog = null) }
                    toastManager.show(
                        messageId = when (state.field) {
                            DongleField.USERNAME -> BitwardenString.username_sent
                            DongleField.PASSWORD -> BitwardenString.password_sent
                        },
                    )
                    sendEvent(DongleSendEvent.NavigateBack)
                }

                is DongleSendResult.Error -> showError(result.error.toMessage())
            }
        }
    }

    private fun showError(message: Text) {
        mutableStateFlow.update {
            it.copy(dialog = DongleSendState.DialogState.Error(message = message))
        }
    }

    private fun clearPendingQrCode() {
        pendingQrCode?.clear()
        pendingQrCode = null
    }
}

/**
 * Returns the text of the given [field], or `null` if it is missing or must not be revealed.
 */
private fun CipherView.textFor(field: DongleField): String? = when (field) {
    DongleField.USERNAME -> login?.username
    DongleField.PASSWORD -> login?.password?.takeIf { viewPassword }
}
    ?.takeIf { it.isNotEmpty() }

/**
 * Models the state of the [DongleSendScreen].
 *
 * @property cipherId The id of the cipher whose field is sent.
 * @property field The field that is sent.
 * @property hasCameraPermission Whether the camera permission has been granted.
 * @property dialog The dialog to show, if any.
 * @property cameraLens The back camera used to scan.
 * @property isCloseUpCameraAvailable Whether the phone has a close-up (ultra-wide or macro) back
 * camera, which shows the Close-up and Normal toggle.
 */
@Parcelize
data class DongleSendState(
    val cipherId: String,
    val field: DongleField,
    val hasCameraPermission: Boolean,
    val dialog: DialogState?,
    val cameraLens: DongleCameraLens = DongleCameraLens.NORMAL,
    val isCloseUpCameraAvailable: Boolean = false,
) : Parcelable {
    /**
     * The title of the screen.
     */
    val title: Text
        get() = when (this.field) {
            DongleField.USERNAME -> BitwardenString.send_username.asText()
            DongleField.PASSWORD -> BitwardenString.send_password.asText()
        }

    /**
     * The dialogs of the [DongleSendScreen].
     */
    sealed class DialogState : Parcelable {
        /**
         * A send is in progress.
         */
        @Parcelize
        data class Loading(val message: Text) : DialogState()

        /**
         * The send failed, or the QR code was not a dongle QR code.
         */
        @Parcelize
        data class Error(val message: Text) : DialogState()

        /**
         * The camera permission was denied.
         */
        @Parcelize
        data object CameraPermissionDenied : DialogState()

        /**
         * The Bluetooth permissions were denied.
         */
        @Parcelize
        data object BluetoothPermissionDenied : DialogState()
    }
}

/**
 * The outcome of a send, as seen by the [DongleSendViewModel].
 */
sealed class DongleSendOutcome {
    /**
     * The cipher could not be read.
     */
    data object CipherError : DongleSendOutcome()

    /**
     * The send ran with the given [result].
     */
    data class Sent(val result: DongleSendResult) : DongleSendOutcome()
}

/**
 * Models events for the [DongleSendScreen].
 */
sealed class DongleSendEvent {
    /**
     * Navigate back.
     */
    data object NavigateBack : DongleSendEvent()

    /**
     * Ask for the Bluetooth permissions, then send
     * [DongleSendAction.BluetoothPermissionResultReceive].
     */
    data object RequestBluetoothPermissions : DongleSendEvent()

    /**
     * Open the app's system settings.
     */
    data object NavigateToAppSettings : DongleSendEvent()
}

/**
 * Models actions for the [DongleSendScreen].
 */
sealed class DongleSendAction {
    /**
     * The user clicked close.
     */
    data object CloseClick : DongleSendAction()

    /**
     * The user dismissed the dialog.
     */
    data object DismissDialogClick : DongleSendAction()

    /**
     * The user chose to open the app settings from a permission dialog.
     */
    data object AppSettingsClick : DongleSendAction()

    /**
     * The camera could not be set up.
     */
    data object CameraSetupErrorReceive : DongleSendAction()

    /**
     * The camera permission request finished.
     */
    data class CameraPermissionResultReceive(val isGranted: Boolean) : DongleSendAction()

    /**
     * The user chose the back camera to scan with.
     */
    data class CameraLensClick(val lens: DongleCameraLens) : DongleSendAction()

    /**
     * The camera preview found whether the phone has a close-up back camera.
     */
    data class CloseUpCameraAvailabilityReceive(val isAvailable: Boolean) : DongleSendAction()

    /**
     * A QR code was scanned.
     */
    data class QrCodeScanReceive(val qrCode: String) : DongleSendAction() {
        // Never include the QR code (it holds the dongle's key) in logs.
        override fun toString(): String = "QrCodeScanReceive(qrCode=<redacted>)"
    }

    /**
     * The Bluetooth permission request finished.
     */
    data class BluetoothPermissionResultReceive(val isGranted: Boolean) : DongleSendAction()

    /**
     * Models actions the [DongleSendViewModel] sends itself.
     */
    sealed class Internal : DongleSendAction() {
        /**
         * The send finished.
         */
        data class SendResultReceive(val result: DongleSendOutcome) : Internal()
    }
}
