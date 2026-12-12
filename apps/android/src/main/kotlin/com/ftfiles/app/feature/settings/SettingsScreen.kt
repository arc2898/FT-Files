package com.ftfiles.app.feature.settings

import android.app.Activity
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.runtime.DisposableEffect
import android.app.LocaleManager
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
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
import com.ftfiles.app.data.FtSettings
import com.ftfiles.app.data.FtSortMode
import com.ftfiles.app.data.googledrive.parseGoogleOAuthRedirect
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
    val driveAccounts by graph.googleDriveAccounts.accounts.collectAsStateWithLifecycle()
    var shizukuLabel by remember { mutableStateOf(com.ftfiles.storage.ShizukuSupport.stateLabel(context)) }
    DisposableEffect(Unit) {
        val listener = com.ftfiles.storage.ShizukuSupport.addPermissionListener {
            scope.launch(Dispatchers.Main) {
                shizukuLabel = com.ftfiles.storage.ShizukuSupport.stateLabel(context)
            }
        }
        onDispose { com.ftfiles.storage.ShizukuSupport.removePermissionListener(listener) }
    }
    var showDriveAdd by remember { mutableStateOf(false) }
    var driveSyncDialogOpen by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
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
                        Text("Choose any hue from the full rainbow.", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                        Spacer(Modifier.height(FtSpacing.sm))
                        val hueChoices = remember { (0 until 36).map { index -> index * 10f } }
                        val customHue = if (current.customAccentHue.isFinite()) current.customAccentHue.mod(360f) else 218f
                        hueChoices.chunked(6).forEach { hueRow ->
                            Row(horizontalArrangement = Arrangement.spacedBy(FtSpacing.xs), modifier = Modifier.fillMaxWidth()) {
                                hueRow.forEach { hue ->
                                    val selected = current.accent == FtAccent.CUSTOM && kotlin.math.abs(customHue - hue) < 5f
                                    val swatchColor = androidx.compose.ui.graphics.Color.hsv(hue, 0.78f, 0.92f)
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(percent = 50))
                                            .background(swatchColor)
                                            .border(if (selected) 2.dp else 0.dp, scheme.onSurface.copy(alpha = 0.65f), RoundedCornerShape(percent = 50))
                                            .clickable {
                                                update { it.copy(accent = FtAccent.CUSTOM, customAccentHue = hue) }
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (selected) Icon(FtIcons.Check, contentDescription = "Selected", tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                            Spacer(Modifier.height(FtSpacing.xs))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(FtSpacing.sm)) {
                            FtAccent.entries.filter { it != FtAccent.CUSTOM }.forEach { accent ->
                                val selected = current.accent == accent
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(
                                        modifier = Modifier.size(34.dp).clip(RoundedCornerShape(percent = 50)).background(accent.lightPrimary)
                                            .border(if (selected) 2.dp else 0.dp, scheme.onSurface.copy(alpha = 0.5f), RoundedCornerShape(percent = 50))
                                            .clickable { update { it.copy(accent = accent) } },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (selected) Icon(FtIcons.Check, contentDescription = "Selected", tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                    Text(accent.label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1)
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    FtSwitchRow(icon = FtIcons.Sliders, title = "Full effects", detail = "Animated shadows and highlights; dock opacity has its own slider", checked = current.fullEffects, onCheckedChange = { v -> update { it.copy(fullEffects = v) } })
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
                    Column(modifier = Modifier.padding(FtSpacing.md)) {
                        Text("Animations", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                        Spacer(Modifier.height(FtSpacing.xxs))
                        Text(
                            "Controls entrances, category motion and page transitions across the app.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(FtSpacing.sm))
                        SegmentedRow(
                            options = listOf("Full", "Reduced", "Off"),
                            selectedIndex = current.animationLevel.ordinal,
                            onSelect = { index -> update { it.copy(animationLevel = com.ftfiles.app.data.FtAnimationLevel.entries[index]) } },
                        )
                    }
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    FtSwitchRow(
                        icon = FtIcons.Grid,
                        title = "Page transitions",
                        detail = "Animate screen changes (ignored when Animations is Off)",
                        checked = current.pageTransitions,
                        onCheckedChange = { v -> update { it.copy(pageTransitions = v) } },
                    )
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    Column(modifier = Modifier.padding(FtSpacing.md)) {
                        Text("Transition style", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                        Spacer(Modifier.height(FtSpacing.sm))
                        SegmentedRow(
                            options = com.ftfiles.app.data.FtTransitionStyle.entries.map { it.label },
                            selectedIndex = current.transitionStyle.ordinal,
                            onSelect = { index ->
                                val style = com.ftfiles.app.data.FtTransitionStyle.entries[index]
                                update { it.copy(transitionStyle = style) }
                            },
                        )
                    }
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    Column(modifier = Modifier.padding(FtSpacing.md)) {
                        Text("Dock style", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                        Spacer(Modifier.height(FtSpacing.xxs))
                        Text(
                            "Changes hairline, highlight and shadow treatment. Backdrop blur is not claimed on standard Compose.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(FtSpacing.sm))
                        SegmentedRow(
                            options = com.ftfiles.app.data.FtDockStyle.entries.map { it.label },
                            selectedIndex = current.dockStyle.ordinal,
                            onSelect = { index ->
                                val style = com.ftfiles.app.data.FtDockStyle.entries[index]
                                update { it.copy(dockStyle = style) }
                            },
                        )
                    }
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    Column(modifier = Modifier.padding(FtSpacing.md)) {
                        Text("Language", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                        Spacer(Modifier.height(FtSpacing.xxs))
                        Text(
                            "System follows Android's language. ES is partial for now (system surfaces + app name); more translations arrive with community language packs.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(FtSpacing.sm))
                        SegmentedRow(
                            options = listOf("System", "English", "Español"),
                            selectedIndex = listOf("", "en", "es").indexOf(current.appLanguage).coerceAtLeast(0),
                            onSelect = { index ->
                                val tag = listOf("", "en", "es")[index]
                                update { it.copy(appLanguage = tag) }
                                applyAppLanguage(context, tag)
                            },
                        )
                    }
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    FtSwitchRow(icon = FtIcons.Check, title = "Haptic feedback", detail = "Light taps when switching dock destinations", checked = current.haptics, onCheckedChange = { v -> update { it.copy(haptics = v) } })
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    FtNavRow(
                        icon = FtIcons.Folder,
                        title = "Icon pack",
                        detail = "FT Line + verified online packs · FT Classic available",
                        value = if (current.activeIconPackId.isBlank()) "FT Line" else current.activeIconPackId,
                        onClick = onOpenPlugins,
                    )
                }
            }

            item {
                FtSectionHeader(title = "Safety")
                Spacer(Modifier.height(FtSpacing.sm))
                FtGroupCard {
                    FtSwitchRow(icon = FtIcons.Warning, title = "Confirm before deleting", checked = current.confirmDelete, onCheckedChange = { v -> update { it.copy(confirmDelete = v) } })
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
                    // Google Drive accounts (each mounts as its own drive)
                    driveAccounts.forEach { account ->
                        FtNavRow(
                            icon = FtIcons.Globe,
                            title = "Google Drive · ${account.email}",
                            detail = "Mounted as a drive · last synced " + com.ftfiles.app.ui.common.formatDateTime(account.lastSyncMillis),
                            value = "Remove",
                            onClick = {
                                scope.launch {
                                    graph.googleDriveAccounts.removeAccount(account.id)
                                    snackbarHostState.showSnackbar("Google Drive account removed")
                                }
                            },
                        )
                        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    }
                    FtNavRow(
                        icon = FtIcons.Plus,
                        title = "Add Google Drive account",
                        detail = if (driveAccounts.isEmpty()) "Mounts as its own drive (G:) with polling sync" else "Each account mounts as a separate drive",
                        onClick = { showDriveAdd = true },
                    )
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    FtNavRow(
                        icon = FtIcons.Refresh,
                        title = "Drive sync interval",
                        detail = "Near-real-time polling (Google push webhooks need a server)",
                        value = driveSyncLabel(current.driveSyncMinutes),
                        onClick = { driveSyncDialogOpen = true },
                    )
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    FtNavRow(
                        icon = com.ftfiles.designsystem.icons.FtIcons.Cpu,
                        title = "Shizuku (Android/data & obb)",
                        detail = shizukuLabel,
                        value = when {
                            !com.ftfiles.storage.ShizukuSupport.isInstalled(context) -> "Get"
                            !com.ftfiles.storage.ShizukuSupport.isRunning() -> "Open"
                            !com.ftfiles.storage.ShizukuSupport.hasPermission() -> "Allow"
                            else -> "Ready"
                        },
                        onClick = {
                            when {
                                !com.ftfiles.storage.ShizukuSupport.isInstalled(context) -> {
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app"))) }
                                }
                                !com.ftfiles.storage.ShizukuSupport.isRunning() -> {
                                    val launch = context.packageManager.getLaunchIntentForPackage(com.ftfiles.storage.ShizukuSupport.SHIZUKU_PACKAGE)
                                    if (launch != null) context.startActivity(launch)
                                    else runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app"))) }
                                }
                                !com.ftfiles.storage.ShizukuSupport.hasPermission() -> {
                                    val requested = com.ftfiles.storage.ShizukuSupport.requestPermissionNow()
                                    if (!requested) {
                                        scope.launch { snackbarHostState.showSnackbar("Shizuku server is not reachable — start Shizuku first") }
                                    }
                                }
                                else -> scope.launch { snackbarHostState.showSnackbar("Shizuku is ready — Android/data and obb are unlocked") }
                            }
                            shizukuLabel = com.ftfiles.storage.ShizukuSupport.stateLabel(context)
                        },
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
                    "Drive letters and names are display labels persisted per volume — change them from any drive's details page.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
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
                    FtSwitchRow(
                        icon = FtIcons.Sliders,
                        title = "Advanced tools",
                        detail = "Show rarely-used tools (USB Center, Image Writer, Partitions, Inspector, Plugins) in Tools, Home and the sidebar",
                        checked = current.advancedToolsVisible,
                        onCheckedChange = { v -> update { it.copy(advancedToolsVisible = v) } },
                    )
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    FtNavRow(icon = FtIcons.Info, title = "Version", value = versionLabel)
                    if (current.advancedToolsVisible) {
                        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                        SmartUpdaterRow(graph = graph, snackbarHostState = snackbarHostState)
                        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                        FtNavRow(icon = FtIcons.Cpu, title = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})", detail = "${Build.MANUFACTURER} ${Build.MODEL}", onClick = onOpenInspector)
                    }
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
                    if (current.advancedToolsVisible) {
                        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                        FtNavRow(
                            icon = FtIcons.Copy,
                            title = "Copy diagnostics",
                        detail = "Device, storage and permission summary for bug reports",
                        onClick = {
                            val text = buildDiagnostics(context, current, graph.googleDriveAccounts.summaries())
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("FT-Files diagnostics", text))
                            scope.launch { snackbarHostState.showSnackbar("Diagnostics copied to clipboard") }
                        },
                        )
                    }
                }
                Spacer(Modifier.height(FtSpacing.xl))
            }
        }
        SnackbarHost(hostState = snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = FtSpacing.xxl))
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

    if (driveSyncDialogOpen) {
        val options = listOf(0, 1, 5, 15, 30)
        AlertDialog(
            onDismissRequest = { driveSyncDialogOpen = false },
            title = { Text("Google Drive sync interval") },
            text = {
                Column {
                    Text(
                        "FT-Files polls Drive changes.list on this interval and records what changed. True push webhooks need a server, so this is near-real-time.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(FtSpacing.sm))
                    options.forEach { minutes ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(FtRadii.control))
                                .clickable {
                                    update { it.copy(driveSyncMinutes = minutes) }
                                    driveSyncDialogOpen = false
                                }
                                .padding(FtSpacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                driveSyncLabel(minutes),
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (minutes == current.driveSyncMinutes) scheme.primary else scheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            if (minutes == current.driveSyncMinutes) {
                                Icon(FtIcons.Check, contentDescription = "Selected", tint = scheme.primary, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { driveSyncDialogOpen = false }) { Text("Close") } },
        )
    }

    if (showDriveAdd) {
        var clientIdText by remember { mutableStateOf(current.googleOAuthClientId) }
        var secretText by remember { mutableStateOf(current.googleOAuthClientSecret) }
        var redirectText by remember { mutableStateOf("") }
        var driveError by remember { mutableStateOf<String?>(null) }
        var signingIn by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showDriveAdd = false },
            title = { Text("Add Google Drive account") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(androidx.compose.foundation.rememberScrollState()),
                ) {
                    Text(
                        "1) In Google Cloud Console create an OAuth 2.0 client of type Android, and paste its Client ID (the client secret is only needed for Web-type clients).\n" +
                            "2) Tap Open Google sign-in and approve the drive scope.\n" +
                            "3) Your browser may show a redirect page that fails to load — copy the entire redirect URL from the address bar and paste it below. FT-Files checks the returned state before exchanging the code.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(FtSpacing.sm))
                    androidx.compose.material3.OutlinedTextField(
                        value = clientIdText,
                        onValueChange = { clientIdText = it },
                        label = { Text("OAuth Client ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(FtSpacing.xs))
                    androidx.compose.material3.OutlinedTextField(
                        value = secretText,
                        onValueChange = { secretText = it },
                        label = { Text("Client secret (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(FtSpacing.sm))
                    Button(
                        onClick = {
                            val clientId = clientIdText.trim()
                            if (clientId.isBlank()) {
                                driveError = "Paste your OAuth Client ID first."
                            } else {
                                scope.launch { graph.settingsRepository.update { it.copy(googleOAuthClientId = clientId, googleOAuthClientSecret = secretText.trim()) } }
                                val authUrl = graph.googleDriveAccounts.buildAuthUrl(clientId)
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(authUrl)))
                                }.onFailure { driveError = "No browser available: ${it.message}" }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Open Google sign-in") }
                    Spacer(Modifier.height(FtSpacing.sm))
                    androidx.compose.material3.OutlinedTextField(
                        value = redirectText,
                        onValueChange = { redirectText = it },
                        label = { Text("Paste full redirect URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (driveError != null) {
                        Spacer(Modifier.height(FtSpacing.xs))
                        Text(driveError ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (signingIn) return@Button
                        val redirect = runCatching { parseGoogleOAuthRedirect(redirectText) }
                            .getOrElse {
                                driveError = it.message ?: "Paste the complete Google redirect URL."
                                return@Button
                            }
                        signingIn = true
                        driveError = null
                        scope.launch(Dispatchers.IO) {
                            val result = graph.googleDriveAccounts.completeAuth(
                                clientId = clientIdText.trim(),
                                clientSecret = secretText.trim(),
                                code = redirect.code,
                                state = redirect.state,
                            )
                            withContext(Dispatchers.Main) {
                                signingIn = false
                                result.fold(
                                    onSuccess = { account ->
                                        graph.googleDriveAccounts.addAccount(account)
                                        showDriveAdd = false
                                        snackbarHostState.showSnackbar("Google Drive connected · ${account.email}")
                                    },
                                    onFailure = { driveError = it.message ?: "Sign-in failed" },
                                )
                            }
                        }
                    },
                    enabled = !signingIn,
                ) { Text(if (signingIn) "Connecting…" else "Complete sign-in") }
            },
            dismissButton = { TextButton(onClick = { showDriveAdd = false }) { Text("Cancel") } },
        )
    }
}

private fun driveSyncLabel(minutes: Int): String = when (minutes) {
    0 -> "Manual only"
    1 -> "Every 1 minute"
    else -> "Every $minutes minutes"
}

private fun applyAppLanguage(context: Context, tag: String) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        runCatching {
            val manager = context.getSystemService(LocaleManager::class.java)
            manager?.applicationLocales = LocaleList.forLanguageTags(tag)
        }
    }
    (context as? Activity)?.recreate()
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

@Composable
private fun SmartUpdaterRow(
    graph: AppGraph,
    snackbarHostState: SnackbarHostState,
) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val updaterState by graph.smartUpdater.state.collectAsStateWithLifecycle()
    var sourceRootText by remember { mutableStateOf(updaterState.sourceRoot ?: "") }
    var showSourceDialog by remember { mutableStateOf(false) }

    FtNavRow(
        icon = FtIcons.Refresh,
        title = "Smart updater",
        detail = buildString {
            append("Auto-clone changed project files into app data")
            updaterState.lastResult?.let { result ->
                append(" · last: ${result.copied + result.replaced} updated, ${result.unchanged} unchanged")
                if (result.failed.isNotEmpty()) append(", ${result.failed.size} failed")
            }
            if (updaterState.error != null) append(" · error")
        },
        value = if (updaterState.running) "Syncing…" else "Run",
        onClick = {
            scope.launch {
                runCatching {
                    val result = graph.smartUpdater.scanAndSync(sourceRootText.takeIf { it.isNotBlank() })
                    snackbarHostState.showSnackbar(
                        "Smart update: ${result.copied} new + ${result.replaced} replaced · ${result.unchanged} unchanged · ${result.skipped} skipped" +
                            (if (result.failed.isNotEmpty()) " · ${result.failed.size} failed" else ""),
                    )
                }.onFailure { e ->
                    snackbarHostState.showSnackbar("Smart update failed: ${e.message ?: "unknown error"}")
                }
            }
        },
    )
    FtNavRow(
        icon = FtIcons.Folder,
        title = "Source repository folder",
        detail = sourceRootText.ifBlank { "Not chosen — e.g. /sdcard/FT-Files" },
        value = "Change",
        onClick = {
            sourceRootText = updaterState.sourceRoot ?: sourceRootText
            showSourceDialog = true
        },
    )

    if (showSourceDialog) {
        AlertDialog(
            onDismissRequest = { showSourceDialog = false },
            title = { Text("Source repository folder") },
            text = {
                Column {
                    Text(
                        "FT-Files scans this folder for changed important files (Kotlin, XML, docs, images, native sources, build files…) and clones/replaces them in app-private storage. Build/.git folders are skipped. Requires access to that location.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(FtSpacing.sm))
                    androidx.compose.material3.OutlinedTextField(
                        value = sourceRootText,
                        onValueChange = { sourceRootText = it },
                        label = { Text("Absolute folder path") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    graph.smartUpdater.setSourceRoot(sourceRootText.trim())
                    showSourceDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showSourceDialog = false }) { Text("Cancel") } },
        )
    }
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

private fun buildDiagnostics(
    context: Context,
    settings: FtSettings,
    accounts: List<Pair<String, String>> = emptyList(),
): String {
    val snap = AccessChecker.snapshot(context, settings.safTreeUri)
    val version = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
    }.getOrDefault("?")
    // Real volumes only — same registry the Browse screen uses.
    val drives = com.ftfiles.storage.DriveRegistry.enumerate(context, snap, accounts)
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



