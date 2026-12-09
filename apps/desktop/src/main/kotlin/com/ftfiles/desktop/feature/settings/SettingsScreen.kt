package com.ftfiles.desktop.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.ftfiles.designsystem.components.FtCard
import com.ftfiles.designsystem.components.FtSectionHeader
import com.ftfiles.designsystem.components.FtSwitchRow
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtAccent
import com.ftfiles.designsystem.theme.FtRadii
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.designsystem.theme.FtThemeMode
import com.ftfiles.desktop.data.DesktopSettingsStore
import com.ftfiles.desktop.storage.ShellIntegration
import com.ftfiles.desktop.ui.AppState

@Composable
fun SettingsScreen(app: AppState) {
    val scheme = MaterialTheme.colorScheme
    val settings = app.settings

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = FtSpacing.xxl, vertical = FtSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(FtSpacing.sm),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineLarge, color = scheme.onBackground)
        Text(
            "Preferences persist to %APPDATA%\\FT-Files\\settings.properties.",
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
        )

        FtSectionHeader(title = "Appearance")
        FtCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                Text("Theme", style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface)
                Spacer(Modifier.height(FtSpacing.xs))
                Row(horizontalArrangement = Arrangement.spacedBy(FtSpacing.xs)) {
                    FtThemeMode.entries.forEach { mode ->
                        ChoiceChip(
                            label = mode.name.lowercase().replaceFirstChar { it.uppercase() },
                            selected = settings.themeMode == mode,
                        ) { app.updateSettings { it.copy(themeMode = mode) } }
                    }
                }
                Spacer(Modifier.height(FtSpacing.md))
                Text("Accent", style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface)
                Spacer(Modifier.height(FtSpacing.xs))
                Row(horizontalArrangement = Arrangement.spacedBy(FtSpacing.xs)) {
                    FtAccent.entries.forEach { accent ->
                        val selected = settings.accent == accent
                        val color = if (scheme.background.luminance() > 0.5f) accent.lightPrimary else accent.darkPrimary
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(50))
                                .background(color)
                                .then(if (selected) Modifier.border(2.dp, scheme.onSurface, RoundedCornerShape(50)) else Modifier)
                                .clickable { app.updateSettings { it.copy(accent = accent) } },
                            contentAlignment = Alignment.Center,
                        ) {                            if (selected) {
                                Icon(FtIcons.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }
        }

        FtCard(modifier = Modifier.fillMaxWidth(), contentPadding = FtSpacing.xxs) {
            Column {
                FtSwitchRow(FtIcons.Grid, "Glass effects", settings.fullEffects, { value ->
                    app.updateSettings { it.copy(fullEffects = value) }
                }, detail = "Translucent surfaces; off raises opacity.")
                FtSwitchRow(FtIcons.Play, "Animations", settings.animationsEnabled, { value ->
                    app.updateSettings { it.copy(animationsEnabled = value) }
                }, detail = "Page and press transitions.")
            }
        }

        FtSectionHeader(title = "Files")
        FtCard(modifier = Modifier.fillMaxWidth(), contentPadding = FtSpacing.xxs) {
            Column {
                FtSwitchRow(FtIcons.Folder, "Show hidden files", settings.showHiddenFiles, { value ->
                    app.updateSettings { it.copy(showHiddenFiles = value) }
                }, detail = "Includes Windows hidden and system entries.")
                FtSwitchRow(FtIcons.Trash, "Confirm before delete", settings.confirmDelete, { value ->
                    app.updateSettings { it.copy(confirmDelete = value) }
                }, detail = "Deletes are permanent on Windows for now.")
                FtSwitchRow(FtIcons.List, "Compact rows", settings.compactRows, { value ->
                    app.updateSettings { it.copy(compactRows = value) }
                })
            }
        }

        FtSectionHeader(title = "Data")
        FtCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(FtSpacing.xs)) {
                DataRow("Application data", DesktopSettingsStore.appDataDir().absolutePath)
                DataRow("Settings file", DesktopSettingsStore.defaultFile().absolutePath)
                TextButton(onClick = { ShellIntegration.openInExplorer(DesktopSettingsStore.appDataDir().apply { mkdirs() }) }) {
                    Text("Open data folder")
                }
            }
        }

        FtSectionHeader(title = "About")
        FtCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(FtSpacing.xs)) {
                DataRow("Product", "FT-Files for Windows")
                DataRow("Version", "0.4.0")
                DataRow("License", "Apache License 2.0")
                DataRow("Developer", "arc2898")
                TextButton(onClick = { java.awt.Desktop.getDesktop().browse(java.net.URI("https://github.com/arc2898/FT-Files")) }) {
                    Text("github.com/arc2898/FT-Files")
                }
            }
        }
        Spacer(Modifier.height(FtSpacing.xl))
    }
}

@Composable
private fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
        modifier = Modifier
            .clip(RoundedCornerShape(FtRadii.small))
            .background(if (selected) scheme.primary else scheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = FtSpacing.sm, vertical = 6.dp),
    )
}

@Composable
private fun DataRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}
