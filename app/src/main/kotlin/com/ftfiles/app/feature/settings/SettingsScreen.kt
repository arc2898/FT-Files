package com.ftfiles.app.feature.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ftfiles.app.data.AppGraph
import com.ftfiles.app.data.FtDefaultView
import com.ftfiles.app.data.FtSettings
import com.ftfiles.app.data.FtSortMode
import com.ftfiles.app.feature.onboarding.describeSafUri
import com.ftfiles.designsystem.components.FtCard
import com.ftfiles.designsystem.components.FtGroupCard
import com.ftfiles.designsystem.components.FtNavRow
import com.ftfiles.designsystem.components.FtSectionHeader
import com.ftfiles.designsystem.components.FtSwitchRow
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtAccent
import com.ftfiles.designsystem.theme.FtRadii
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.designsystem.theme.FtThemeMode
import com.ftfiles.storage.AccessChecker
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Every control here writes a persisted setting that changes real behaviour.
 * Rows without a control are honest status readouts, not decorative switches.
 */
@Composable
fun SettingsScreen(
    graph: AppGraph,
    onOpenPermissions: () -> Unit,
    onOpenPlugins: () -> Unit,
    onOpenInspector: () -> Unit,
    onOpenVaultTab: () -> Unit,
    onOpenSystemCare: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onOpenPrivacy: () -> Unit = {},
    onOpenTerms: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by graph.settingsRepository.settingsState.collectAsStateWithLifecycle()
    val history by graph.historyRepository.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var sortDialogOpen by remember { mutableStateOf(false) }
    var autoLockDialogOpen by remember { mutableStateOf(false) }
    var cacheBytes by remember { mutableLongStateOf(0L) }

    val scheme = MaterialTheme.colorScheme
    val current = settings ?: FtSettings()
    val snapshot = remember(settings?.safTreeUri) {
        AccessChecker.snapshot(context, settings?.safTreeUri)
    }

    LaunchedEffect(Unit) {
        cacheBytes = withContext(Dispatchers.IO) { cacheSize(context) }
    }

    fun update(block: (FtSettings) -> FtSettings) {
        scope.launch { graph.settingsRepository.update(block) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(FtSpacing.md),
            verticalArrangement = Arrangement.spacedBy(FtSpacing.lg),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                Text("Settings", style = MaterialTheme.typography.headlineLarge, color = scheme.onBackground)
                Spacer(Modifier.height(FtSpacing.xxs))
                Text("Appearance, files, storage, media, security and advanced", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            }

            item {
                FtSectionHeader(title = "Appearance")
                Spacer(Modifier.height(FtSpacing.sm))
                FtGroupCard {
                    Column(modifier = Modifier.padding(FtSpacing.md)) {
                        Text("Theme", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                        Spacer(Modifier.height(FtSpacing.sm))
                        SegmentedRow(
                            options = listOf("System", "Light", "Dark"),
                            selectedIndex = current.themeMode.ordinal,
                            onSelect = { index -> update { it.copy(themeMode = FtThemeMode.entries[index]) } },
                        )
                        Spacer(Modifier.height(FtSpacing.md))
                        Text("Accent", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                        Spacer(Modifier.height(FtSpacing.sm))
                        Row(horizontalArrangement = Arrangement.spacedBy(FtSpacing.sm)) {
                            FtAccent.entries.forEach { accent ->
                                val selected = current.accent == accent
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(
                                        modifier = Modifier.size(42.dp).clip(RoundedCornerShape(percent = 50)).background(accent.lightPrimary)
                                            .border(if (selected) 2.dp else 0.dp, scheme.onSurface.copy(alpha = 0.5f), RoundedCornerShape(percent = 50))
                                            .clickable { update { it.copy(accent = accent) } },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (selected) Icon(FtIcons.Check, contentDescription = "Selected", tint = Color.White, modifier = Modifier.size(20.dp))
                                    }
                                    Text(accent.label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    FtSwitchRow(icon = FtIcons.Sliders, title = "Full effects", detail = "Translucent glass dock and shadows (reduced = more opaque)", checked = current.fullEffects, onCheckedChange = { v -> update { it.copy(fullEffects = v) } })
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    Column(modifier = Modifier.padding(FtSpacing.md)) {
                        Text("Dock behaviour", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                        Spacer(Modifier.height(FtSpacing.xxs))
                        Text(
                            "On compact screens. Names are always hidden on the dock (icons only, with accessibility labels).",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(FtSpacing.sm))
                        SegmentedRow(
                            options = listOf("Dock", "Capsule", "Minimal"),
                            selectedIndex = current.dockBehaviour.ordinal,
                            onSelect = { index -> update { it.copy(dockBehaviour = com.ftfiles.app.data.FtDockBehaviour.entries[index]) } },
                        )
                        Spacer(Modifier.height(FtSpacing.xs))
                        Text(
                            when (current.dockBehaviour) {
                                com.ftfiles.app.data.FtDockBehaviour.DOCK -> "Dock: the full icon dock stays visible."
                                com.ftfiles.app.data.FtDockBehaviour.CAPSULE -> "Capsule: scroll up compresses it to a pill (current page + settings); scroll down expands it again."
                                com.ftfiles.app.data.FtDockBehaviour.MINIMAL -> "Minimal: two floating circles — left opens the page switcher for the current page, right opens Settings."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    FtSwitchRow(icon = FtIcons.Check, title = "Haptic feedback", detail = "Light taps when switching dock destinations", checked = current.haptics, onCheckedChange = { v -> update { it.copy(haptics = v) } })
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    FtNavRow(
                        icon = FtIcons.Folder,
                        title = "Icon pack",
                        detail = "FT Line (built-in) — declarative packs arrive in Milestone 7",
                        value = "FT Line",
                        onClick = onOpenPlugins,
                    )
                }
            }

            item {
                FtSectionHeader(title = "File Management")
                Spacer(Modifier.height(FtSpacing.sm))
                FtGroupCard {
                    Column(modifier = Modifier.padding(FtSpacing.md)) {
                        Text("Default view", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                        Spacer(Modifier.height(FtSpacing.sm))
                        SegmentedRow(
                            options = listOf("List", "Grid"),
                            selectedIndex = if (current.defaultView == FtDefaultView.GRID) 1 else 0,
                            onSelect = { index -> update { it.copy(defaultView = FtDefaultView.entries[index]) } },
                        )
                    }
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    FtNavRow(
                        icon = FtIcons.Sort,
                        title = "Default sorting",
                        value = current.defaultSort.label.substringBefore(" ·"),
                        onClick = { sortDialogOpen = true },
                    )
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    FtSwitchRow(icon = FtIcons.Document, title = "Show hidden files", detail = "Files and folders whose name starts with a dot", checked = current.showHiddenFiles, onCheckedChange = { v -> update { it.copy(showHiddenFiles = v) } })
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    FtSwitchRow(icon = FtIcons.Warning, title = "Confirm before deleting", checked = current.confirmDelete, onCheckedChange = { v -> update { it.copy(confirmDelete = v) } })
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    FtNavRow(
                        icon = FtIcons.Clock,
                        title = "Recent history",
                        detail = "${history.recent.size} file(s) recorded on this device",
                        value = if (history.recent.isEmpty()) "Empty" else "Clear",
                        onClick = if (history.recent.isEmpty()) null else {
                            {
                                scope.launch {
                                    graph.historyRepository.clearRecent()
                                    snackbarHostState.showSnackbar("Recent history cleared")
                                }
                            }
                        },
                    )
                }
            }

            item {
                FtSectionHeader(title = "Storage and USB")
                Spacer(Modifier.height(FtSpacing.sm))
                FtGroupCard {
                    FtNavRow(
                        icon = FtIcons.Lock,
                        title = "Storage access",
                        detail = accessSummary(snapshot),
                        value = if (snapshot?.canBrowseInternalFiles == true) "Granted" else "Review",
                        onClick = onOpenPermissions,
                    )
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    FtNavRow(
                        icon = FtIcons.Folder,
                        title = "Selected folder (SAF)",
                        detail = if (current.safTreeUri != null) describeSafUri(current.safTreeUri) else "No folder chosen",
                        onClick = onOpenPermissions,
                    )
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    FtNavRow(
                        icon = FtIcons.Usb,
                        title = "USB preferences",
                        detail = "OTG detection via Android USB host APIs",
                        onClick = onOpenInspector,
                    )
                }
                Spacer(Modifier.height(FtSpacing.xs))
                Text(
                    "Drive letters are display labels persisted per volume — change them from any drive's details page.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }

            item {
                FtSectionHeader(title = "Media")
                Spacer(Modifier.height(FtSpacing.sm))
                FtGroupCard {
                    FtNavRow(icon = FtIcons.Video, title = "Video player", detail = "System apps open videos today. Integrated LibVLC playback is Milestone 5.")
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    FtNavRow(icon = FtIcons.Music, title = "Audio playback", detail = "Background playback arrives with the media engine (Milestone 5).")
                }
            }

            item {
                FtSectionHeader(title = "Archives")
                Spacer(Modifier.height(FtSpacing.sm))
                FtGroupCard {
                    FtNavRow(icon = FtIcons.Archive, title = "Extraction", detail = "Creates a sibling folder next to the archive, with zip-slip protection")
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    FtNavRow(icon = FtIcons.Archive, title = "Compression", detail = "ZIP at the engine's standard level")
                }
            }

            item {
                FtSectionHeader(title = "Security")
                Spacer(Modifier.height(FtSpacing.sm))
                FtGroupCard {
                    FtNavRow(
                        icon = FtIcons.Shield,
                        title = "Shadow Vault",
                        detail = vaultStatusText(graph),
                        onClick = onOpenVaultTab,
                    )
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    FtNavRow(
                        icon = FtIcons.Lock,
                        title = "Vault auto-lock",
                        detail = "Locks the Vault after inactivity",
                        value = autoLockLabel(current.vaultAutoLockMinutes),
                        onClick = { autoLockDialogOpen = true },
                    )
                }
            }

            item {
                FtSectionHeader(title = "Plugins")
                Spacer(Modifier.height(FtSpacing.sm))
                FtGroupCard {
                    FtNavRow(
                        icon = FtIcons.Grid,
                        title = "Plugins & icon packs",
                        detail = "Manage extensions and appearance packs",
                        onClick = onOpenPlugins,
                    )
                }
            }

            item {
                FtSectionHeader(title = "About & legal")
                Spacer(Modifier.height(FtSpacing.sm))
                FtGroupCard {
                    FtNavRow(icon = FtIcons.Info, title = "About FT-Files", detail = "Publisher, version and repository", onClick = onOpenAbout)
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    FtNavRow(icon = FtIcons.Shield, title = "Privacy Policy", detail = "How FT-Files handles your data", onClick = onOpenPrivacy)
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    FtNavRow(icon = FtIcons.Document, title = "Terms & Conditions", detail = "Rules for using FT-Files", onClick = onOpenTerms)
                }
            }

            item {
                FtSectionHeader(title = "Advanced")
                Spacer(Modifier.height(FtSpacing.sm))
                val versionLabel = remember(context) {
                    runCatching {
                        val info = context.packageManager.getPackageInfo(context.packageName, 0)
                        info.versionName ?: "?"
                    }.getOrDefault("?")
                }
                FtGroupCard {
                    FtNavRow(icon = FtIcons.Info, title = "Version", value = versionLabel)
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    FtNavRow(icon = FtIcons.Cpu, title = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})", detail = "${Build.MANUFACTURER} ${Build.MODEL}", onClick = onOpenInspector)
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    FtNavRow(icon = FtIcons.Refresh, title = "Device Care", detail = "Cache cleaning, RAM and processor usage", onClick = onOpenSystemCare)
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    FtNavRow(
                        icon = FtIcons.Trash,
                        title = "Clear cache",
                        detail = "Temporary files used for thumbnails and compression staging",
                        value = com.ftfiles.core.model.SizeFormat.format(cacheBytes),
                        onClick = {
                            scope.launch {
                                val freed = withContext(Dispatchers.IO) { clearCache(context) }
                                cacheBytes = withContext(Dispatchers.IO) { cacheSize(context) }
                                snackbarHostState.showSnackbar("Cache cleared · ${com.ftfiles.core.model.SizeFormat.format(freed)} freed")
                            }
                        },
                    )
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    FtNavRow(
                        icon = FtIcons.Copy,
                        title = "Copy diagnostics",
                        detail = "Device, storage and permission summary for bug reports",
                        onClick = {
                            val text = buildDiagnostics(context, current)
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("FT-Files diagnostics", text))
                            scope.launch { snackbarHostState.showSnackbar("Diagnostics copied to clipboard") }
                        },
                    )
                }
                Spacer(Modifier.height(FtSpacing.xl))
            }
        }
        SnackbarHost(hostState = snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = FtSpacing.xxl))
    }

    if (sortDialogOpen) {
        AlertDialog(
            onDismissRequest = { sortDialogOpen = false },
            title = { Text("Default sorting") },
            text = {
                Column {
                    FtSortMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(FtRadii.control))
                                .clickable {
                                    update { it.copy(defaultSort = mode) }
                                    sortDialogOpen = false
                                }
                                .padding(FtSpacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(mode.label, style = MaterialTheme.typography.bodyLarge, color = if (mode == current.defaultSort) scheme.primary else scheme.onSurface, modifier = Modifier.weight(1f))
                            if (mode == current.defaultSort) {
                                Icon(FtIcons.Check, contentDescription = "Selected", tint = scheme.primary, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { sortDialogOpen = false }) { Text("Close") } },
        )
    }

    if (autoLockDialogOpen) {
        val options = listOf(1, 5, 15, 30, 0)
        AlertDialog(
            onDismissRequest = { autoLockDialogOpen = false },
            title = { Text("Vault auto-lock") },
            text = {
                Column {
                    options.forEach { minutes ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(FtRadii.control))
                                .clickable {
                                    update { it.copy(vaultAutoLockMinutes = minutes) }
                                    autoLockDialogOpen = false
                                }
                                .padding(FtSpacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(autoLockLabel(minutes), style = MaterialTheme.typography.bodyLarge, color = if (minutes == current.vaultAutoLockMinutes) scheme.primary else scheme.onSurface, modifier = Modifier.weight(1f))
                            if (minutes == current.vaultAutoLockMinutes) {
                                Icon(FtIcons.Check, contentDescription = "Selected", tint = scheme.primary, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { autoLockDialogOpen = false }) { Text("Close") } },
        )
    }
}

@Composable
private fun SegmentedRow(options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(FtRadii.control)).background(scheme.surfaceVariant.copy(alpha = 0.6f)).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(9.dp))
                    .background(if (selected) scheme.surface else Color.Transparent)
                    .clickable { onSelect(index) }
                    .padding(vertical = FtSpacing.sm),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) scheme.onSurface else scheme.onSurfaceVariant)
            }
        }
    }
}

private fun accessSummary(snapshot: com.ftfiles.storage.AccessSnapshot?): String = when {
    snapshot == null -> "Checking…"
    snapshot.hasAllFilesAccess -> "All-files access is granted"
    snapshot.safTreeUri != null -> "A selected folder is available"
    snapshot.hasMediaAccess -> "Media library access only"
    else -> "No broad access granted yet"
}

private fun autoLockLabel(minutes: Int): String = when (minutes) {
    0 -> "Never"
    1 -> "After 1 minute"
    else -> "After $minutes minutes"
}

private fun vaultStatusText(graph: AppGraph): String = when {
    !graph.vaultManager.vaultExists -> "No vault created yet"
    graph.vaultManager.isUnlocked -> "Unlocked · ${graph.vaultManager.entries.size} entr${if (graph.vaultManager.entries.size == 1) "y" else "ies"}"
    else -> "Locked"
}

private fun cacheSize(context: Context): Long = try {
    context.cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
} catch (_: Exception) {
    0L
}

private fun clearCache(context: Context): Long {
    val before = cacheSize(context)
    try {
        context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
    } catch (_: Exception) {
        // partial clear is still reported by the resulting size
    }
    return before
}

private fun buildDiagnostics(context: Context, settings: FtSettings): String {
    val snap = AccessChecker.snapshot(context, settings.safTreeUri)
    val version = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
    }.getOrDefault("?")
    // Real volumes only — same registry the Browse screen uses.
    val drives = com.ftfiles.storage.DriveRegistry.enumerate(context, snap)
    val sb = StringBuilder()
    sb.appendLine("FT-Files diagnostics")
    sb.appendLine("App version: $version")
    sb.appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})")
    sb.appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
    sb.appendLine("ABIs: ${Build.SUPPORTED_ABIS.joinToString(", ")}")
    sb.appendLine("All-files access: ${snap.hasAllFilesAccess}")
    sb.appendLine("Media access: ${snap.hasMediaAccess}")
    sb.appendLine("SAF tree: ${if (settings.safTreeUri != null) describeSafUri(settings.safTreeUri) else "none"}")
    sb.appendLine("Drives:")
    drives.forEach { drive ->
        sb.appendLine("  ${drive.letterLabel} ${drive.label} · ${drive.kind} · total=${drive.totalBytes} free=${drive.freeBytes} fs=${drive.filesystem ?: "unknown"} access=${drive.accessState}")
    }
    return sb.toString()
}


