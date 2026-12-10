package com.ftfiles.desktop.feature.drives

import com.ftfiles.desktop.storage.DesktopDrives
import com.ftfiles.desktop.storage.DesktopPlatform
import com.ftfiles.desktop.storage.DesktopOs

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ftfiles.designsystem.components.FtCard
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.desktop.feature.home.DriveUsageBar
import com.ftfiles.desktop.storage.ShellIntegration
import com.ftfiles.desktop.ui.AppState
import com.ftfiles.desktop.ui.Page
import java.io.File

/** All real Windows volumes with capacity, filesystem and access state. */
@Composable
fun DrivesScreen(app: AppState) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = FtSpacing.xxl, vertical = FtSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(FtSpacing.md),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Drives", style = MaterialTheme.typography.headlineLarge, color = scheme.onBackground)
                Text(
                    "Volumes as Windows reports them. Drive letters are the real ones.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = { app.refreshDrives() }) { Text("Refresh") }
        }

        if (app.drivesLoading && app.drives.isEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(FtSpacing.xs))
                Text("Reading volumes…", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            }
        }
        if (app.drives.isEmpty() && !app.drivesLoading) {
            Text("Windows reported no volumes.", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        }

        app.drives.forEach { drive ->
            FtCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(FtIcons.Drive, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(FtSpacing.xs))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "${DesktopDrives.displayIdentifier(drive)} ${drive.label}",
                                style = MaterialTheme.typography.titleSmall,
                                color = scheme.onSurface,
                            )
                            Text(
                                listOfNotNull(
                                    drive.filesystem,
                                    drive.kind.name.lowercase().replace('_', ' '),
                                    if (drive.isRemovable) "removable" else null,
                                    drive.accessState.name.lowercase().replace('_', ' '),
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        TextButton(onClick = { app.openLocation(drive.rootLocator) }) { Text("Browse") }
                        TextButton(onClick = { ShellIntegration.openInExplorer(File(drive.rootLocator)) }) { Text("Explorer") }
                    }
                    Spacer(Modifier.height(FtSpacing.sm))
                    DriveUsageBar(drive)
                    Spacer(Modifier.height(FtSpacing.xxs))
                    Text(
                        drive.rootLocator,
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        }

        TextButton(onClick = { app.navigate(Page.Home) }) { Text("Back to Home") }
    }
}
