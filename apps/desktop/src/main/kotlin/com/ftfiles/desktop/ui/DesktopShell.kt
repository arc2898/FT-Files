package com.ftfiles.desktop.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ftfiles.desktop.feature.drives.DrivesScreen
import com.ftfiles.desktop.feature.explorer.ExplorerScreen
import com.ftfiles.desktop.feature.home.HomeScreen
import com.ftfiles.desktop.feature.settings.PortsScreen
import com.ftfiles.desktop.feature.settings.SettingsScreen
import com.ftfiles.desktop.feature.tools.EfiBootScreen
import com.ftfiles.desktop.feature.tools.PartitionInspectorScreen
import com.ftfiles.desktop.feature.tools.ToolsScreen
import com.ftfiles.desktop.feature.tools.UsbCenterScreen
import com.ftfiles.desktop.feature.vault.VaultScreen

/** Permanent-sidebar desktop shell: Finder-style navigation on the left, content on the right. */
@Composable
fun DesktopShell(app: AppState) {
    Row(Modifier.fillMaxSize()) {
        DesktopSidebar(app, Modifier.width(248.dp))
        Box(
            Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        )
        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.55f)),
        ) {
            when (val page = app.page) {
                Page.Home -> HomeScreen(app)
                Page.Explorer -> ExplorerScreen(app)
                Page.Drives -> DrivesScreen(app)
                Page.Tools -> ToolsScreen(app)
                is Page.Tool -> when (page.tool) {
                    ToolPage.USB_CENTER -> UsbCenterScreen(app)
                    ToolPage.PARTITIONS -> PartitionInspectorScreen(app)
                    ToolPage.EFI_BOOT -> EfiBootScreen(app)
                }
                Page.Vault -> VaultScreen(app)
                Page.Settings -> SettingsScreen(app)
                Page.Ports -> PortsScreen(app)
            }
        }
    }
}
