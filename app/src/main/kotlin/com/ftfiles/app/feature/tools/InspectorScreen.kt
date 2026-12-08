package com.ftfiles.app.feature.tools

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ftfiles.app.data.AppGraph
import com.ftfiles.app.feature.home.driveKindLabel
import com.ftfiles.app.ui.common.FtSubHeader
import com.ftfiles.app.ui.common.formatDateTime
import com.ftfiles.core.model.DriveInfo
import com.ftfiles.core.model.SizeFormat
import com.ftfiles.designsystem.components.FtCard
import com.ftfiles.designsystem.components.FtCircleIconButton
import com.ftfiles.designsystem.components.FtSectionHeader
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.storage.AccessSnapshot
import com.ftfiles.storage.UsbCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Real device/storage diagnostics. Every value is read live on this device. */
@Composable
fun InspectorScreen(
    graph: AppGraph,
    drives: List<DriveInfo>,
    snapshot: AccessSnapshot?,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var refreshTick by remember { mutableIntStateOf(0) }

    val usbCount by produceState<Int?>(initialValue = null, refreshTick) {
        value = withContext(Dispatchers.IO) { UsbCatalog.enumerate(context).size }
    }
    val appVersion by produceState<String?>(initialValue = null, refreshTick) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val info = context.packageManager.getPackageInfo(context.packageName, 0)
                val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()
                "${info.versionName ?: "?"} ($code)"
            }.getOrNull() ?: "Unknown"
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        FtSubHeader(
            title = "Storage Inspector",
            subtitle = "Live diagnostics from this device",
            onBack = onBack,
            actions = {
                FtCircleIconButton(icon = FtIcons.Refresh, contentDescription = "Refresh diagnostics", onClick = { refreshTick++ })
            },
        )
        LazyColumn(
            contentPadding = PaddingValues(FtSpacing.md),
            verticalArrangement = Arrangement.spacedBy(FtSpacing.lg),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                FtSectionHeader(title = "Device")
                Spacer(Modifier.height(FtSpacing.sm))
                FtCard(contentPadding = FtSpacing.xs) {
                    Column {
                        InfoRow("Manufacturer", Build.MANUFACTURER ?: "Unknown")
                        DividerLine()
                        InfoRow("Model", "${Build.BRAND} ${Build.MODEL}")
                        DividerLine()
                        InfoRow("Device codename", Build.DEVICE ?: "Unknown")
                        DividerLine()
                        InfoRow("Android", "${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}")
                        DividerLine()
                        InfoRow("Build ID", Build.ID ?: "Unknown")
                        DividerLine()
                        InfoRow("Supported ABIs", Build.SUPPORTED_ABIS.joinToString(", ").ifBlank { "Unknown" })
                        DividerLine()
                        InfoRow("CPU cores", Runtime.getRuntime().availableProcessors().toString())
                    }
                }
            }

            item {
                FtSectionHeader(title = "FT-Files")
                Spacer(Modifier.height(FtSpacing.sm))
                FtCard(contentPadding = FtSpacing.xs) {
                    Column {
                        InfoRow("App version", appVersion ?: "…")
                        DividerLine()
                        InfoRow("Package", context.packageName)
                        DividerLine()
                        InfoRow("Java runtime", System.getProperty("java.version") ?: "Unknown")
                        DividerLine()
                        InfoRow("Vault", if (graph.vaultManager.vaultExists) {
                            if (graph.vaultManager.isUnlocked) "Unlocked · ${graph.vaultManager.entries.size} entries" else "Exists · locked"
                        } else "Not created")
                    }
                }
            }

            item {
                FtSectionHeader(title = "Storage volumes")
                Spacer(Modifier.height(FtSpacing.sm))
                if (drives.isEmpty()) {
                    Text("No volumes reported by Android.", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                } else {
                    FtCard(contentPadding = FtSpacing.xs) {
                        Column {
                            drives.forEachIndexed { index, drive ->
                                Column(modifier = Modifier.padding(FtSpacing.md)) {
                                    Text(
                                        "${drive.letterLabel} ${drive.label}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = scheme.onSurface,
                                    )
                                    Text(
                                        "${driveKindLabel(drive.kind)} · ${drive.accessState.name}" +
                                            (drive.filesystem?.let { " · fs $it" } ?: "") +
                                            (if (drive.totalBytes != null) " · ${SizeFormat.format(drive.totalBytes)} total, ${SizeFormat.format(drive.freeBytes)} free" else ""),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                    Text(
                                        drive.rootLocator,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                                if (index < drives.lastIndex) DividerLine()
                            }
                        }
                    }
                }
            }

            item {
                FtSectionHeader(title = "Permissions")
                Spacer(Modifier.height(FtSpacing.sm))
                FtCard(contentPadding = FtSpacing.xs) {
                    Column {
                        InfoRow("All-files access", boolLabel(snapshot?.hasAllFilesAccess))
                        DividerLine()
                        InfoRow("Media access", boolLabel(snapshot?.hasMediaAccess))
                        DividerLine()
                        InfoRow("Legacy read access", boolLabel(snapshot?.hasLegacyReadAccess))
                        DividerLine()
                        InfoRow("SAF folder grant", if (snapshot?.safTreeUri != null) "Granted" else "None")
                    }
                }
            }

            item {
                FtSectionHeader(title = "USB host")
                Spacer(Modifier.height(FtSpacing.sm))
                FtCard(contentPadding = FtSpacing.xs) {
                    Column {
                        val host = remember(refreshTick) { UsbCatalog.isHostSupported(context) }
                        InfoRow("USB host API", if (host) "Available" else "Unavailable")
                        DividerLine()
                        InfoRow("USB devices detected", usbCount?.toString() ?: "…")
                        DividerLine()
                        InfoRow("Checked at", formatDateTime(System.currentTimeMillis()))
                    }
                }
            }
            item { Spacer(Modifier.height(FtSpacing.xl)) }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val scheme = MaterialTheme.colorScheme
    androidx.compose.foundation.layout.Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = FtSpacing.md, vertical = FtSpacing.sm),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant, modifier = Modifier.weight(0.42f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, modifier = Modifier.weight(0.58f))
    }
}

@Composable
private fun DividerLine() {
    MaterialTheme.colorScheme.let { scheme ->
        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
    }
}

private fun boolLabel(value: Boolean?): String = when (value) {
    true -> "Granted"
    false -> "Not granted"
    null -> "…"
}
