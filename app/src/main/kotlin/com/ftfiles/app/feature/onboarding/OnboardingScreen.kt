package com.ftfiles.app.feature.onboarding

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ftfiles.app.data.AppGraph
import com.ftfiles.app.ui.common.FtSubHeader
import com.ftfiles.app.ui.common.PermissionActions
import com.ftfiles.designsystem.components.FtCard
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtAccent
import com.ftfiles.designsystem.theme.FtRadii
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.designsystem.theme.FtThemeMode
import com.ftfiles.storage.AccessChecker
import com.ftfiles.storage.AccessSnapshot
import kotlinx.coroutines.launch

/**
 * First-launch flow. Permission choices are real: all-files opens the system
 * settings screen, SAF opens the system folder picker, media asks the runtime
 * permission. State is re-checked live — nothing here is assumed granted.
 */
@Composable
fun OnboardingScreen(graph: AppGraph) {
    val settings by graph.settingsRepository.settingsState.collectAsStateWithLifecycle()
    val pagerState = rememberPagerState(pageCount = { 4 })
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme

    Column(modifier = Modifier.fillMaxSize()) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) { page ->
            when (page) {
                0 -> OnboardingPageWelcome()
                1 -> Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(FtSpacing.lg),
                ) {
                    OnboardingHeader(icon = FtIcons.Folder, title = "Storage access", subtitle = "FT-Files needs a way to reach your files. Pick whichever you are comfortable with — you can change this later in Settings.")
                    Spacer(Modifier.height(FtSpacing.md))
                    StorageAccessSection(graph = graph)
                }
                2 -> Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(FtSpacing.lg),
                ) {
                    OnboardingHeader(icon = FtIcons.Sliders, title = "Appearance", subtitle = "Choose a theme now. Accent, effects and layout can all be changed later in Settings.")
                    Spacer(Modifier.height(FtSpacing.xl))
                    AppearancePickers(graph = graph, settings = settings)
                }
                else -> Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(FtSpacing.lg),
                ) {
                    OnboardingHeader(icon = FtIcons.Check, title = "Ready", subtitle = "Here is what FT-Files can reach on this device right now:")
                    Spacer(Modifier.height(FtSpacing.md))
                    FinishSummary(graph = graph)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = FtSpacing.lg, vertical = FtSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(FtSpacing.xxs)) {
                repeat(4) { index ->
                    Box(
                        modifier = Modifier
                            .size(if (index == pagerState.currentPage) 22.dp else 7.dp, 7.dp)
                            .clip(RoundedCornerShape(percent = 50))
                            .background(if (index == pagerState.currentPage) scheme.primary else scheme.outlineVariant),
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            if (pagerState.currentPage > 0) {
                TextButton(onClick = { scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) } }) {
                    Text("Back")
                }
                Spacer(Modifier.width(FtSpacing.xs))
            }
            Button(
                onClick = {
                    if (pagerState.currentPage < 3) {
                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                    } else {
                        scope.launch { graph.settingsRepository.completeOnboarding() }
                    }
                },
            ) {
                Text(if (pagerState.currentPage == 3) "Enter FT-Files" else "Continue")
            }
        }
    }
}

@Composable
private fun OnboardingPageWelcome() {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxSize().padding(FtSpacing.lg),
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier.size(84.dp).clip(RoundedCornerShape(24.dp)).background(scheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(FtIcons.Folder, contentDescription = null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(44.dp))
        }
        Spacer(Modifier.height(FtSpacing.xl))
        Text("Welcome to FT-Files", style = MaterialTheme.typography.headlineLarge, color = scheme.onBackground)
        Spacer(Modifier.height(FtSpacing.sm))
        Text(
            "A storage workstation for Android: browse files across drives, inspect storage and disk images, work with archives, and keep private files encrypted — with nothing shown unless Android reports it on your device.",
            style = MaterialTheme.typography.bodyLarge,
            color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(FtSpacing.xl))
        listOf(
            "Browse internal storage, SD cards and folders you choose",
            "Open, copy, move, rename and organise real files",
            "Extract ZIP archives and inspect GPT/MBR disk images",
            "Encrypt private files in the Shadow Vault",
        ).forEach { bullet ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = FtSpacing.xxs)) {
                Icon(FtIcons.Check, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(FtSpacing.sm))
                Text(bullet, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface)
            }
        }
    }
}

@Composable
private fun OnboardingHeader(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier.size(64.dp).clip(RoundedCornerShape(FtRadii.large)).background(scheme.primary.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(32.dp))
    }
    Spacer(Modifier.height(FtSpacing.lg))
    Text(title, style = MaterialTheme.typography.headlineMedium, color = scheme.onBackground)
    Spacer(Modifier.height(FtSpacing.xs))
    Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
}

@Composable
fun AppearancePickers(graph: AppGraph, settings: com.ftfiles.app.data.FtSettings?) {
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    Text("Theme", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
    Spacer(Modifier.height(FtSpacing.sm))
    Row(horizontalArrangement = Arrangement.spacedBy(FtSpacing.sm)) {
        FtThemeMode.entries.forEach { mode ->
            val selected = (settings?.themeMode ?: FtThemeMode.SYSTEM) == mode
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(FtRadii.control))
                    .background(if (selected) scheme.primary.copy(alpha = 0.16f) else scheme.surface)
                    .border(1.dp, if (selected) scheme.primary else scheme.outlineVariant, RoundedCornerShape(FtRadii.control))
                    .clickable { scope.launch { graph.settingsRepository.update { it.copy(themeMode = mode) } } }
                    .padding(vertical = FtSpacing.md),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    when (mode) {
                        FtThemeMode.SYSTEM -> "System"
                        FtThemeMode.LIGHT -> "Light"
                        FtThemeMode.DARK -> "Dark"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) scheme.primary else scheme.onSurface,
                )
            }
        }
    }
    Spacer(Modifier.height(FtSpacing.xl))
    Text("Accent", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
    Spacer(Modifier.height(FtSpacing.sm))
    Row(horizontalArrangement = Arrangement.spacedBy(FtSpacing.sm)) {
        FtAccent.entries.forEach { accent ->
            val selected = (settings?.accent ?: FtAccent.PORCELAIN) == accent
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(accent.lightPrimary)
                        .clickable { scope.launch { graph.settingsRepository.update { it.copy(accent = accent) } } },
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Icon(FtIcons.Check, contentDescription = "Selected", tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(22.dp))
                    }
                }
                Spacer(Modifier.height(FtSpacing.xxs))
                Text(accent.label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            }
        }
    }
}

/** Live access controls shared by onboarding and the Permissions screen. */
@Composable
fun StorageAccessSection(graph: AppGraph) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by graph.settingsRepository.settingsState.collectAsStateWithLifecycle()
    var snapshot by remember { mutableStateOf<AccessSnapshot?>(null) }

    fun refresh() {
        snapshot = AccessChecker.snapshot(context, settings?.safTreeUri)
    }

    LaunchedEffect(settings?.safTreeUri) { refresh() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh() }

    val safLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            val granted = PermissionActions.grantSafTree(context, uri)
            if (granted) {
                scope.launch { graph.settingsRepository.setSafTreeUri(uri.toString()) }
            }
        }
        refresh()
    }
    val mediaLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        refresh()
    }

    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(FtSpacing.sm)) {
        AccessOptionCard(
            icon = FtIcons.Folder,
            title = "All-files access",
            status = when (snapshot?.hasAllFilesAccess) {
                true -> "Granted — FT-Files can browse shared storage"
                false -> "Not granted"
                null -> "Checking…"
            },
            granted = snapshot?.hasAllFilesAccess == true,
            actionLabel = if (snapshot?.hasAllFilesAccess == true) "Open system settings" else "Grant in Settings",
            onAction = { PermissionActions.openAllFilesSettings(context) },
        )
        AccessOptionCard(
            icon = FtIcons.Document,
            title = "Choose a folder (SAF)",
            status = if (settings?.safTreeUri != null) {
                "A folder grant is active: ${describeSafUri(settings?.safTreeUri)}"
            } else {
                "No folder chosen yet"
            },
            granted = settings?.safTreeUri != null,
            actionLabel = if (settings?.safTreeUri != null) "Change folder" else "Choose folder",
            onAction = { safLauncher.launch(null) },
            secondaryActionLabel = if (settings?.safTreeUri != null) "Remove" else null,
            onSecondaryAction = {
                settings?.safTreeUri?.let { PermissionActions.releaseSafTree(context, it) }
                scope.launch { graph.settingsRepository.setSafTreeUri(null) }
            },
        )
        AccessOptionCard(
            icon = FtIcons.Image,
            title = "Photos, videos & music",
            status = when (snapshot?.hasMediaAccess) {
                true -> "Granted — media library is visible"
                false -> "Not granted — media categories stay empty"
                null -> "Checking…"
            },
            granted = snapshot?.hasMediaAccess == true,
            actionLabel = "Allow media access",
            onAction = { mediaLauncher.launch(PermissionActions.mediaPermissions()) },
        )
        AccessOptionCard(
            icon = FtIcons.Lock,
            title = "Android/data, media & obb",
            status = if (snapshot?.hasAllFilesAccess == true) {
                "All-files access can open Android folders directly where Android permits it"
            } else {
                "Needs all-files access — the SAF picker cannot grant Android/data or obb (Android refuses them there)"
            },
            granted = snapshot?.hasAllFilesAccess == true,
            actionLabel = "Grant all-files access",
            onAction = { PermissionActions.openAllFilesSettings(context) },
        )
        Text(
            "Android scoped storage means FT-Files only ever sees what you grant here. Revoking a grant in system Settings takes effect immediately.",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AccessOptionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    status: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    FtCard {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                modifier = Modifier.size(42.dp).clip(RoundedCornerShape(FtRadii.control))
                    .background((if (granted) scheme.primary else scheme.onSurfaceVariant).copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = if (granted) scheme.primary else scheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(FtSpacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface, modifier = Modifier.weight(1f))
                    if (granted) {
                        Icon(FtIcons.Check, contentDescription = "Granted", tint = scheme.primary, modifier = Modifier.size(18.dp))
                    }
                }
                Text(status, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                Spacer(Modifier.height(FtSpacing.sm))
                Row {
                    TextButton(onClick = onAction) { Text(actionLabel) }
                    if (secondaryActionLabel != null && onSecondaryAction != null) {
                        TextButton(onClick = onSecondaryAction) { Text(secondaryActionLabel, color = scheme.error) }
                    }
                }
            }
        }
    }
}

@Composable
private fun FinishSummary(graph: AppGraph) {
    val context = LocalContext.current
    val settings by graph.settingsRepository.settingsState.collectAsStateWithLifecycle()
    var snapshot by remember { mutableStateOf<AccessSnapshot?>(null) }
    LaunchedEffect(settings?.safTreeUri) {
        snapshot = AccessChecker.snapshot(context, settings?.safTreeUri)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        snapshot = AccessChecker.snapshot(context, settings?.safTreeUri)
    }
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(FtSpacing.sm)) {
        SummaryRow("All-files access", snapshot?.hasAllFilesAccess == true)
        SummaryRow("Chosen folder (SAF)", settings?.safTreeUri != null)
        SummaryRow("Media library", snapshot?.hasMediaAccess == true)
        Text(
            "You can continue with limited access and grant more later in Settings → Storage & USB. FT-Files will never show drives or files it cannot actually reach.",
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SummaryRow(label: String, granted: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(FtRadii.control)).background(scheme.surface)
            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(FtRadii.control))
            .padding(FtSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (granted) FtIcons.Check else FtIcons.Close,
            contentDescription = null,
            tint = if (granted) scheme.primary else scheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(FtSpacing.sm))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface, modifier = Modifier.weight(1f))
        Text(if (granted) "Granted" else "Not granted", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
    }
}

fun describeSafUri(uriString: String?): String {
    if (uriString == null) return ""
    return runCatching {
        val uri: Uri = Uri.parse(uriString)
        val docId = android.provider.DocumentsContract.getTreeDocumentId(uri)
        docId.substringAfterLast('/').substringAfterLast(':').ifBlank { "selected folder" }
    }.getOrDefault("selected folder")
}

/** Standalone permissions destination (reachable after onboarding). */
@Composable
fun PermissionsScreen(graph: AppGraph, onBack: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        FtSubHeader(title = "Storage access", subtitle = "What FT-Files can reach on this device", onBack = onBack)
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(FtSpacing.md),
            verticalArrangement = Arrangement.spacedBy(FtSpacing.sm),
        ) {
            StorageAccessSection(graph = graph)
            Spacer(Modifier.height(FtSpacing.xl))
        }
    }
}
