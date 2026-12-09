package com.x8bit.bitwarden.ui.vault.feature.donglesend

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.bitwarden.core.data.repository.util.bufferedMutableSharedFlow
import com.bitwarden.ui.platform.feature.qrcodescan.util.FakeQrCodeAnalyzer
import com.bitwarden.ui.platform.manager.IntentManager
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.util.asText
import com.bitwarden.ui.util.assertNoDialogExists
import com.x8bit.bitwarden.data.platform.manager.dongle.model.DongleField
import com.x8bit.bitwarden.ui.platform.base.BitwardenComposeTest
import com.x8bit.bitwarden.ui.platform.manager.permissions.FakePermissionManager
import com.x8bit.bitwarden.ui.vault.feature.donglesend.model.DongleCameraLens
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertTrue
import org.junit.Test

class DongleSendScreenTest : BitwardenComposeTest() {

    private var onNavigateBackCalled = false

    private val qrCodeAnalyzer = FakeQrCodeAnalyzer()
    private val permissionsManager = FakePermissionManager()
    private val intentManager: IntentManager = mockk(relaxed = true)
    private val mutableEventFlow = bufferedMutableSharedFlow<DongleSendEvent>()
    private val mutableStateFlow = MutableStateFlow(DEFAULT_STATE)
    private val viewModel = mockk<DongleSendViewModel>(relaxed = true) {
        every { eventFlow } returns mutableEventFlow
        every { stateFlow } returns mutableStateFlow
    }

    private fun setContent() {
        setContent(
            qrCodeAnalyzer = qrCodeAnalyzer,
            permissionsManager = permissionsManager,
            intentManager = intentManager,
        ) {
            DongleSendScreen(
                viewModel = viewModel,
                onNavigateBack = { onNavigateBackCalled = true },
            )
        }
    }

    @Test
    fun `title and instructions should be displayed for the field`() {
        setContent()

        composeTestRule.onNodeWithText("Send password").assertIsDisplayed()
        composeTestRule
            .onNodeWithText("Point your camera at the QR code on your dongle.")
            .assertIsDisplayed()

        mutableStateFlow.update { it.copy(field = DongleField.USERNAME) }
        composeTestRule.onNodeWithText("Send username").assertIsDisplayed()
    }

    @Test
    fun `close click should send CloseClick`() {
        setContent()

        composeTestRule.onNodeWithContentDescription("Close").performClick()

        verify { viewModel.trySendAction(DongleSendAction.CloseClick) }
    }

    @Test
    fun `NavigateBack event should call onNavigateBack`() {
        setContent()

        mutableEventFlow.tryEmit(DongleSendEvent.NavigateBack)

        assertTrue(onNavigateBackCalled)
    }

    @Test
    fun `NavigateToAppSettings event should open the app settings`() {
        setContent()

        mutableEventFlow.tryEmit(DongleSendEvent.NavigateToAppSettings)

        verify { intentManager.startActivity(any()) }
    }

    @Test
    fun `a granted camera permission should be reported without asking`() {
        permissionsManager.checkPermissionResult = true

        setContent()

        verify {
            viewModel.trySendAction(DongleSendAction.CameraPermissionResultReceive(true))
        }
    }

    @Test
    fun `a missing camera permission should be requested`() {
        permissionsManager.checkPermissionResult = false
        permissionsManager.getPermissionsResult = false

        setContent()

        verify {
            viewModel.trySendAction(DongleSendAction.CameraPermissionResultReceive(false))
        }
    }

    @Test
    fun `scanned QR codes should be sent to the view model`() {
        setContent()

        qrCodeAnalyzer.onQrCodeScanned("BWD1:A1B2C3:key")

        verify {
            viewModel.trySendAction(DongleSendAction.QrCodeScanReceive("BWD1:A1B2C3:key"))
        }
    }

    @Test
    fun `RequestBluetoothPermissions with granted permissions should report them`() {
        permissionsManager.checkPermissionResult = true
        setContent()

        mutableEventFlow.tryEmit(DongleSendEvent.RequestBluetoothPermissions)

        verify {
            viewModel.trySendAction(DongleSendAction.BluetoothPermissionResultReceive(true))
        }
    }

    @Test
    fun `RequestBluetoothPermissions should request the permissions and report the result`() {
        permissionsManager.checkPermissionResult = false
        permissionsManager.getMultiplePermissionsResult = mapOf(
            "android.permission.BLUETOOTH_SCAN" to true,
            "android.permission.BLUETOOTH_CONNECT" to false,
        )
        setContent()

        mutableEventFlow.tryEmit(DongleSendEvent.RequestBluetoothPermissions)

        verify {
            viewModel.trySendAction(DongleSendAction.BluetoothPermissionResultReceive(false))
        }
    }

    @Test
    fun `camera toggle should be hidden without a close-up camera`() {
        setContent()

        composeTestRule.onNodeWithText("Close-up").assertDoesNotExist()
        composeTestRule.onNodeWithText("Normal").assertDoesNotExist()
    }

    @Test
    fun `camera toggle should be displayed with a close-up camera`() {
        mutableStateFlow.update { it.copy(isCloseUpCameraAvailable = true) }
        setContent()

        composeTestRule.onNodeWithText("Close-up").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Normal").performScrollTo().assertIsSelected()
        composeTestRule.onNodeWithText("Close-up").assertIsNotSelected()

        mutableStateFlow.update { it.copy(cameraLens = DongleCameraLens.CLOSE_UP) }

        composeTestRule.onNodeWithText("Close-up").assertIsSelected()
        composeTestRule.onNodeWithText("Normal").assertIsNotSelected()
    }

    @Test
    fun `camera toggle clicks should send CameraLensClick`() {
        mutableStateFlow.update { it.copy(isCloseUpCameraAvailable = true) }
        setContent()

        composeTestRule.onNodeWithText("Close-up").performScrollTo().performClick()
        verify {
            viewModel.trySendAction(DongleSendAction.CameraLensClick(DongleCameraLens.CLOSE_UP))
        }

        composeTestRule.onNodeWithText("Normal").performScrollTo().performClick()
        verify {
            viewModel.trySendAction(DongleSendAction.CameraLensClick(DongleCameraLens.NORMAL))
        }
    }

    @Test
    fun `error dialog should be displayed and dismissed`() {
        setContent()
        composeTestRule.assertNoDialogExists()

        mutableStateFlow.update {
            it.copy(
                dialog = DongleSendState.DialogState.Error(
                    message = BitwardenString.this_is_not_a_dongle_qr_code.asText(),
                ),
            )
        }

        composeTestRule
            .onNodeWithText(
                "This isn’t a dongle QR code. Scan the code shown on your T-Dongle-S3.",
            )
            .assert(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText("Okay")
            .filterToOne(hasAnyAncestor(isDialog()))
            .performClick()
        verify { viewModel.trySendAction(DongleSendAction.DismissDialogClick) }
    }

    @Test
    fun `loading dialog should be displayed while sending`() {
        setContent()

        mutableStateFlow.update {
            it.copy(
                dialog = DongleSendState.DialogState.Loading(
                    message = BitwardenString.sending_to_dongle.asText(),
                ),
            )
        }

        composeTestRule
            .onNodeWithText("Sending to dongle…")
            .assert(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
    }

    @Test
    fun `Bluetooth permission dialog should offer the app settings`() {
        setContent()

        mutableStateFlow.update {
            it.copy(dialog = DongleSendState.DialogState.BluetoothPermissionDenied)
        }

        composeTestRule
            .onNodeWithText("Allow Bluetooth access")
            .assert(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText("Go to settings")
            .filterToOne(hasAnyAncestor(isDialog()))
            .performClick()
        verify { viewModel.trySendAction(DongleSendAction.AppSettingsClick) }
    }

    @Test
    fun `camera permission dialog should be dismissible`() {
        setContent()

        mutableStateFlow.update {
            it.copy(dialog = DongleSendState.DialogState.CameraPermissionDenied)
        }

        composeTestRule
            .onNodeWithText("Allow camera access")
            .assert(hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeTestRule
            .onAllNodesWithText("Not now")
            .filterToOne(hasAnyAncestor(isDialog()))
            .performClick()
        verify { viewModel.trySendAction(DongleSendAction.DismissDialogClick) }
    }
}

private val DEFAULT_STATE: DongleSendState = DongleSendState(
    cipherId = "cipherId",
    field = DongleField.PASSWORD,
    hasCameraPermission = false,
    dialog = null,
)
