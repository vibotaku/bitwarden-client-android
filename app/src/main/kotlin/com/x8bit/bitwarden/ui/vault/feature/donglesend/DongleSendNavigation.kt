@file:OmitFromCoverage

package com.x8bit.bitwarden.ui.vault.feature.donglesend

import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation3.runtime.EntryProviderScope
import com.bitwarden.annotation.OmitFromCoverage
import com.bitwarden.ui.platform.navigation.NavigationController
import com.bitwarden.ui.platform.navigation.util.slideUpEntry
import com.x8bit.bitwarden.ui.platform.feature.vaultunlocked.VaultUnlockedGraph

/**
 * Add the dongle send screen to the navigation entries.
 */
fun EntryProviderScope<VaultUnlockedGraph>.dongleSendDestination(
    onNavigateBack: () -> Unit,
) {
    slideUpEntry<VaultUnlockedGraph.DongleSendRoute> { route ->
        DongleSendScreen(
            viewModel = hiltViewModel<DongleSendViewModel, DongleSendViewModel.Factory>(
                creationCallback = { factory -> factory.create(route = route) },
            ),
            onNavigateBack = onNavigateBack,
        )
    }
}

/**
 * Navigate to the dongle send screen.
 */
fun NavigationController<VaultUnlockedGraph>.navigateToDongleSend(
    route: VaultUnlockedGraph.DongleSendRoute,
) {
    this.navigate(route = route)
}
