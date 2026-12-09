package com.x8bit.bitwarden.ui.vault.feature.donglesend

import android.Manifest
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bitwarden.ui.platform.base.util.ColorSchemeOverride
import com.bitwarden.ui.platform.base.util.EventsEffect
import com.bitwarden.ui.platform.base.util.StatusBarsAppearanceAffect
import com.bitwarden.ui.platform.components.appbar.BitwardenTopAppBar
import com.bitwarden.ui.platform.components.camera.QrCodeSquare
import com.bitwarden.ui.platform.components.dialog.BitwardenBasicDialog
import com.bitwarden.ui.platform.components.dialog.BitwardenLoadingDialog
import com.bitwarden.ui.platform.components.dialog.BitwardenTwoButtonDialog
import com.bitwarden.ui.platform.components.scaffold.BitwardenScaffold
import com.bitwarden.ui.platform.components.segment.BitwardenSegmentedButton
import com.bitwarden.ui.platform.components.segment.SegmentedButtonState
import com.bitwarden.ui.platform.components.slider.color.bitwardenSliderColors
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
import com.x8bit.bitwarden.ui.vault.feature.donglesend.camera.DongleCameraController
import com.x8bit.bitwarden.ui.vault.feature.donglesend.camera.DongleCameraPreview
import com.x8bit.bitwarden.ui.vault.feature.donglesend.model.DongleCameraLens
import com.x8bit.bitwarden.ui.vault.feature.donglesend.util.dongleBluetoothPermissions
import kotlinx.collections.immutable.persistentListOf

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
            val cameraController = remember { DongleCameraController() }
            if (state.hasCameraPermission) {
                DongleCameraPreview(
                    lens = state.cameraLens,
                    controller = cameraController,
                    analyzer = qrCodeAnalyzer,
                    onCloseUpCameraAvailabilityReceive = {
                        viewModel.trySendAction(
                            DongleSendAction.CloseUpCameraAvailabilityReceive(isAvailable = it),
                        )
                    },
                    cameraErrorReceive = {
                        viewModel.trySendAction(DongleSendAction.CameraSetupErrorReceive)
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            DongleSendContent(
                cameraLens = state.cameraLens,
                isCloseUpCameraAvailable = state.isCloseUpCameraAvailable,
                cameraController = cameraController,
                onCameraLensClick = {
                    viewModel.trySendAction(DongleSendAction.CameraLensClick(lens = it))
                },
            )
        }
    }
}

@Suppress("LongMethod")
@Composable
private fun DongleSendContent(
    cameraLens: DongleCameraLens,
    isCloseUpCameraAvailable: Boolean,
    cameraController: DongleCameraController,
    onCameraLensClick: (DongleCameraLens) -> Unit,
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
            Spacer(modifier = Modifier.height(height = 4.dp))
            Text(
                text = stringResource(
                    id = BitwardenString.tap_the_code_to_focus_pinch_or_drag_the_slider_to_zoom,
                ),
                textAlign = TextAlign.Center,
                color = BitwardenTheme.colorScheme.text.secondary,
                style = BitwardenTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            if (isCloseUpCameraAvailable) {
                Spacer(modifier = Modifier.height(height = 12.dp))
                BitwardenSegmentedButton(
                    options = persistentListOf(
                        SegmentedButtonState(
                            text = stringResource(id = BitwardenString.close_up),
                            onClick = { onCameraLensClick(DongleCameraLens.CLOSE_UP) },
                            isChecked = cameraLens == DongleCameraLens.CLOSE_UP,
                            testTag = "CloseUpCameraButton",
                        ),
                        SegmentedButtonState(
                            text = stringResource(id = BitwardenString.normal),
                            onClick = { onCameraLensClick(DongleCameraLens.NORMAL) },
                            isChecked = cameraLens == DongleCameraLens.NORMAL,
                            testTag = "NormalCameraButton",
                        ),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (cameraController.isZoomAdjustable) {
                Spacer(modifier = Modifier.height(height = 8.dp))
                DongleZoomSlider(
                    controller = cameraController,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun DongleZoomSlider(
    controller: DongleCameraController,
    modifier: Modifier = Modifier,
) {
    val zoomLabel = stringResource(id = BitwardenString.zoom)
    val zoomValue = stringResource(
        id = BitwardenString.zoom_ratio_times,
        String.format(LocalConfiguration.current.locales[0], "%.1f", controller.zoomRatio),
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.padding(horizontal = 16.dp),
    ) {
        Text(
            text = zoomLabel,
            color = BitwardenTheme.colorScheme.text.primary,
            style = BitwardenTheme.typography.bodyMedium,
        )
        Slider(
            value = controller.zoomRatio,
            onValueChange = { controller.changeZoomRatio(it) },
            valueRange = controller.minZoomRatio..controller.maxZoomRatio,
            colors = bitwardenSliderColors(),
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp)
                .semantics {
                    contentDescription = zoomLabel
                    stateDescription = zoomValue
                },
        )
        Text(
            text = zoomValue,
            color = BitwardenTheme.colorScheme.text.primary,
            style = BitwardenTheme.typography.bodyMedium,
        )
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
