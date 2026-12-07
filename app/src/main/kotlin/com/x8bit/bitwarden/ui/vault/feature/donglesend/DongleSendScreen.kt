package com.x8bit.bitwarden.ui.vault.feature.donglesend

import android.Manifest
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bitwarden.ui.platform.base.util.ColorSchemeOverride
import com.bitwarden.ui.platform.base.util.EventsEffect
import com.bitwarden.ui.platform.base.util.StatusBarsAppearanceAffect
import com.bitwarden.ui.platform.components.appbar.BitwardenTopAppBar
import com.bitwarden.ui.platform.components.camera.CameraPreview
import com.bitwarden.ui.platform.components.camera.QrCodeSquare
import com.bitwarden.ui.platform.components.dialog.BitwardenBasicDialog
import com.bitwarden.ui.platform.components.dialog.BitwardenLoadingDialog
import com.bitwarden.ui.platform.components.dialog.BitwardenTwoButtonDialog
import com.bitwarden.ui.platform.components.scaffold.BitwardenScaffold
import com.bitwarden.ui.platform.components.util.rememberVectorPainter
import com.bitwarden.ui.platform.composition.LocalIntentManager
import com.bitwarden.ui.platform.composition.LocalQrCodeAnalyzer
import com.bitwarden.ui.platform.feature.qrcodescan.util.QrCodeAnalyzer
import com.bitwarden.ui.platform.feature.settings.appearance.model.AppTheme
import com.bitwarden.ui.platform.manager.IntentManager
import com.bitwarden.ui.platform.manager.util.startAppSettingsActivity
import com.bitwarden.ui.platform.resource.BitwardenDrawable
import com.bitwarden.ui.platform.resource.BitwardenString
import com.bitwarden.ui.platform.theme.BitwardenTheme
import com.x8bit.bitwarden.ui.platform.composition.LocalPermissionsManager
import com.x8bit.bitwarden.ui.platform.manager.permissions.PermissionsManager
import com.x8bit.bitwarden.ui.vault.feature.donglesend.util.dongleBluetoothPermissions

/**
 * The screen that scans a dongle's QR code and sends a login field to the dongle.
 */
@Suppress("LongMethod")
@Composable
fun DongleSendScreen(
    viewModel: DongleSendViewModel,
    onNavigateBack: () -> Unit,
    qrCodeAnalyzer: QrCodeAnalyzer = LocalQrCodeAnalyzer.current,
    permissionsManager: PermissionsManager = LocalPermissionsManager.current,
    intentManager: IntentManager = LocalIntentManager.current,
) {
    val state by viewModel.stateFlow.collectAsStateWithLifecycle()
    qrCodeAnalyzer.onQrCodeScanned = {
        viewModel.trySendAction(DongleSendAction.QrCodeScanReceive(qrCode = it))
    }
    val cameraPermissionLauncher = permissionsManager.getLauncher { isGranted ->
        viewModel.trySendAction(DongleSendAction.CameraPermissionResultReceive(isGranted))
    }
    val bluetoothPermissionsLauncher = permissionsManager.getPermissionsLauncher { results ->
        viewModel.trySendAction(
            DongleSendAction.BluetoothPermissionResultReceive(
                isGranted = results.isNotEmpty() && results.values.all { it },
            ),
        )
    }

    var hasRequestedCameraPermission by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (permissionsManager.checkPermission(Manifest.permission.CAMERA)) {
            viewModel.trySendAction(DongleSendAction.CameraPermissionResultReceive(true))
        } else if (!hasRequestedCameraPermission) {
            hasRequestedCameraPermission = true
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    EventsEffect(viewModel = viewModel) { event ->
        when (event) {
            DongleSendEvent.NavigateBack -> onNavigateBack()
            DongleSendEvent.NavigateToAppSettings -> intentManager.startAppSettingsActivity()
            DongleSendEvent.RequestBluetoothPermissions -> {
                val permissions = dongleBluetoothPermissions
                if (permissionsManager.checkPermissions(permissions)) {
                    viewModel.trySendAction(
                        DongleSendAction.BluetoothPermissionResultReceive(isGranted = true),
                    )
                } else {
                    bluetoothPermissionsLauncher.launch(permissions)
                }
            }
        }
    }

    DongleSendDialogs(
        dialog = state.dialog,
        onDismissRequest = { viewModel.trySendAction(DongleSendAction.DismissDialogClick) },
        onAppSettingsClick = { viewModel.trySendAction(DongleSendAction.AppSettingsClick) },
    )

    // This screen should always look like it's in dark mode, like the other QR code scanner.
    ColorSchemeOverride(appTheme = AppTheme.DARK) {
        StatusBarsAppearanceAffect()
        BitwardenScaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                BitwardenTopAppBar(
                    title = state.title(),
                    navigationIcon = rememberVectorPainter(id = BitwardenDrawable.ic_close),
                    navigationIconContentDescription = stringResource(id = BitwardenString.close),
                    onNavigationIconClick = {
                        viewModel.trySendAction(DongleSendAction.CloseClick)
                    },
                    scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior(
                        state = rememberTopAppBarState(),
                    ),
                )
            },
        ) {
            if (state.hasCameraPermission) {
                CameraPreview(
                    cameraErrorReceive = {
                        viewModel.trySendAction(DongleSendAction.CameraSetupErrorReceive)
                    },
                    analyzer = qrCodeAnalyzer,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            DongleSendContent()
        }
    }
}

@Composable
private fun DongleSendContent(
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier,
    ) {
        QrCodeSquare(
            squareOutlineSize = 250.dp,
            modifier = Modifier.weight(2f),
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxSize()
                .background(color = BitwardenTheme.colorScheme.background.scrim)
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState()),
        ) {
            Text(
                text = stringResource(
                    id = BitwardenString.point_your_camera_at_the_qr_code_on_your_dongle,
                ),
                textAlign = TextAlign.Center,
                color = BitwardenTheme.colorScheme.text.primary,
                style = BitwardenTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }
}

@Composable
private fun DongleSendDialogs(
    dialog: DongleSendState.DialogState?,
    onDismissRequest: () -> Unit,
    onAppSettingsClick: () -> Unit,
) {
    when (dialog) {
        is DongleSendState.DialogState.Loading -> {
            BitwardenLoadingDialog(text = dialog.message())
        }

        is DongleSendState.DialogState.Error -> {
            BitwardenBasicDialog(
                title = stringResource(id = BitwardenString.an_error_has_occurred),
                message = dialog.message(),
                onDismissRequest = onDismissRequest,
            )
        }

        DongleSendState.DialogState.CameraPermissionDenied -> {
            BitwardenTwoButtonDialog(
                title = stringResource(id = BitwardenString.allow_camera_access),
                message = stringResource(
                    id = BitwardenString.to_scan_your_dongle_qr_code_we_need_access_to_your_camera,
                ),
                confirmButtonText = stringResource(id = BitwardenString.go_to_settings),
                dismissButtonText = stringResource(id = BitwardenString.not_now),
                onConfirmClick = onAppSettingsClick,
                onDismissClick = onDismissRequest,
                onDismissRequest = onDismissRequest,
            )
        }

        DongleSendState.DialogState.BluetoothPermissionDenied -> {
            BitwardenTwoButtonDialog(
                title = stringResource(id = BitwardenString.allow_bluetooth_access),
                message = stringResource(
                    id = BitwardenString.to_send_to_your_dongle_we_need_bluetooth_access,
                ),
                confirmButtonText = stringResource(id = BitwardenString.go_to_settings),
                dismissButtonText = stringResource(id = BitwardenString.not_now),
                onConfirmClick = onAppSettingsClick,
                onDismissClick = onDismissRequest,
                onDismissRequest = onDismissRequest,
            )
        }

        null -> Unit
    }
}
