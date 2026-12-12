package com.ftfiles.app.feature.plugins

import androidx.compose.foundation.background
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ftfiles.app.data.AppGraph
import com.ftfiles.app.data.plugins.PluginDefaults
import com.ftfiles.app.data.plugins.RemotePlugin
import com.ftfiles.app.ui.common.FtSubHeader
import com.ftfiles.core.model.SizeFormat
import com.ftfiles.designsystem.components.FtCard
import com.ftfiles.designsystem.components.FtCircleIconButton
import com.ftfiles.designsystem.components.FtGroupCard
import com.ftfiles.designsystem.components.FtNavRow
import com.ftfiles.designsystem.components.FtSectionHeader
import com.ftfiles.designsystem.icons.FtIconRegistry
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtRadii
import com.ftfiles.designsystem.theme.FtSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Plugins & icon packs: built-in FT Line pack plus online discovery from
 * the project's GitHub plugin index. Downloads are HTTPS + SHA-256 verified;
 * packs are declarative — no downloaded code executes.
 */
@Composable
fun PluginsScreen(graph: AppGraph, onBack: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val settings by graph.settingsRepository.settingsState.collectAsStateWithLifecycle()
    val repo = graph.pluginRepository

    var refreshTick by remember { mutableIntStateOf(0) }
    var installingId by remember { mutableStateOf<String?>(null) }
    var editUrlOpen by remember { mutableStateOf(false) }
    var activePackId by remember { mutableStateOf(settings?.activeIconPackId ?: "") }

    val configuredUrl = settings?.pluginIndexUrl ?: ""
    val effectiveUrl = repo.indexUrl(configuredUrl)

    // Re-apply the persisted online icon pack on entry (registry is in-memory).
    LaunchedEffect(settings?.activeIconPackId) {
        val activeId = settings?.activeIconPackId.orEmpty()
        activePackId = activeId
        if (activeId.isNotBlank()) {
            withContext(Dispatchers.IO) {
                val installed = repo.listInstalled().firstOrNull { it.id == activeId }
                if (installed != null) {
                    val mappings = repo.loadIconMappings(installed.dir)
                    withContext(Dispatchers.Main) {
                        if (mappings.isNotEmpty()) FtIconRegistry.registerPack(mappings)
                    }
                }
            }
        }
    }

    val remoteState = produceState<Result<List<RemotePlugin>>?>(initialValue = null, effectiveUrl, refreshTick) {
        value = repo.fetchIndex(configuredUrl)
    }
    val installedState = produceState(initialValue = emptyList<com.ftfiles.app.data.plugins.InstalledPlugin>(), refreshTick) {
        value = withContext(Dispatchers.IO) { repo.listInstalled() }
    }
    val installed = installedState.value

    fun activateBuiltin() {
        FtIconRegistry.resetToBuiltin()
        activePackId = ""
        scope.launch { graph.settingsRepository.update { it.copy(activeIconPackId = "") } }
        val launcherRestored = com.ftfiles.app.ui.LauncherIconSwitcher.useClassic(context, enabled = false)
        scope.launch {
            snackbarHostState.showSnackbar(
                if (launcherRestored) "FT Line (built-in) is now active"
                else "FT Line is active in FT-Files; Android refused the launcher icon change",
            )
        }
    }

    fun activateOnline(pluginId: String, dir: java.io.File) {
        scope.launch(Dispatchers.IO) {
            val mappings = repo.loadIconMappings(dir)
            withContext(Dispatchers.Main) {
                if (mappings.isEmpty()) {
                    scope.launch { snackbarHostState.showSnackbar("That pack contains no usable icon mappings") }
                } else {
                    FtIconRegistry.registerPack(mappings)
                    activePackId = pluginId
                    scope.launch { graph.settingsRepository.update { it.copy(activeIconPackId = pluginId) } }
                    val launcherUpdated = com.ftfiles.app.ui.LauncherIconSwitcher.useClassic(
                        context,
                        enabled = pluginId == "ft-classic",
                    )
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            if (launcherUpdated) "Icon pack activated in FT-Files + system launcher"
                            else "Icon pack active in FT-Files; Android refused the launcher icon change",
                        )
                    }
                }
            }
        }
    }

    fun install(remote: RemotePlugin) {
        installingId = remote.id
        scope.launch(Dispatchers.IO) {
            val result = repo.install(remote)
            withContext(Dispatchers.Main) {
                installingId = null
                refreshTick++
                val message = result.fold(
                    onSuccess = { "Installed ${it.name} (not yet active — tap Activate)" },
                    onFailure = { "Install failed: ${it.message ?: "unknown error"}" },
                )
                snackbarHostState.showSnackbar(message)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            FtSubHeader(title = "Plugins & icon packs", subtitle = "Extensions, safely sandboxed", onBack = onBack)
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(FtSpacing.md),
                verticalArrangement = Arrangement.spacedBy(FtSpacing.lg),
            ) {
                Column {
                    FtSectionHeader(title = "Plugin repository")
                    Spacer(Modifier.height(FtSpacing.sm))
                    FtCard {
                        Column {
                            Row(verticalAlignment = Alignment.Top) {
                                Icon(FtIcons.Globe, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(24.dp))
                                Spacer(Modifier.width(FtSpacing.md))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Online index", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                                    Text(
                                        effectiveUrl,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                    Text(
                                        "Packs are verified by SHA-256 before install and are declarative (icons/manifests) — no downloaded code runs.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Spacer(Modifier.height(FtSpacing.sm))
                            Row {
                                OutlinedButton(onClick = { refreshTick++ }) {
                                    Icon(FtIcons.Refresh, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(FtSpacing.xs))
                                    Text("Check for updates")
                                }
                                Spacer(Modifier.width(FtSpacing.xs))
                                TextButton(onClick = { editUrlOpen = true }) { Text("Change URL") }
                            }
                        }
                    }
                }

                Column {
                    FtSectionHeader(title = "Discover")
                    Spacer(Modifier.height(FtSpacing.sm))
                    val remoteResult = remoteState.value
                    when {
                        remoteResult == null -> FtCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = scheme.primary)
                                Spacer(Modifier.width(FtSpacing.md))
                                Text("Fetching plugin index…", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                            }
                        }
                        remoteResult.isFailure -> FtCard {
                            Column {
                                Row(verticalAlignment = Alignment.Top) {
                                    Icon(FtIcons.Warning, contentDescription = null, tint = scheme.error, modifier = Modifier.size(22.dp))
                                    Spacer(Modifier.width(FtSpacing.md))
                                    Text(
                                        "Couldn't reach the plugin index. ${remoteResult.exceptionOrNull()?.message ?: ""}\nCheck your connection, or set a different index URL below.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.height(FtSpacing.sm))
                                OutlinedButton(onClick = { refreshTick++ }) { Text("Retry") }
                            }
                        }
                        remoteResult.getOrNull().isNullOrEmpty() -> FtCard {
                            Text(
                                "No plugins are published in this index yet. When the FT-Files repository gains a plugins/ index with entries, they will appear here with verified installs.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        else -> {
                            val remotes = remoteResult.getOrNull().orEmpty()
                            Column(verticalArrangement = Arrangement.spacedBy(FtSpacing.sm)) {
                                remotes.forEach { remote ->
                                    val alreadyInstalled = installed.any { it.id == remote.id }
                                    FtCard(contentPadding = FtSpacing.md) {
                                        Column {
                                            Row(verticalAlignment = Alignment.Top) {
                                                Box(
                                                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(FtRadii.control)).background(scheme.primary.copy(alpha = 0.13f)),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(FtIcons.Grid, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(23.dp))
                                                }
                                                Spacer(Modifier.width(FtSpacing.md))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(remote.name, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                                                    Text(
                                                        "${remote.kind} · v${remote.version}" + (remote.author.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = scheme.onSurfaceVariant,
                                                    )
                                                    if (remote.description.isNotBlank()) {
                                                        Text(remote.description, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                                                    }
                                                    Text(
                                                        "SHA-256 ${remote.sha256.take(12)}…" +
                                                            (remote.sizeBytes.takeIf { it > 0 }?.let { " · ${SizeFormat.format(it)}" } ?: ""),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = scheme.onSurfaceVariant.copy(alpha = 0.75f),
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.height(FtSpacing.sm))
                                            Button(
                                                onClick = { install(remote) },
                                                enabled = installingId == null && !alreadyInstalled,
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Text(
                                                    when {
                                                        installingId == remote.id -> "Downloading & verifying…"
                                                        alreadyInstalled -> "Installed"
                                                        else -> "Install"
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Column {
                    FtSectionHeader(title = "Installed")
                    Spacer(Modifier.height(FtSpacing.sm))
                    FtGroupCard {
                        Column {
                            FtNavRow(
                                icon = FtIcons.Grid,
                                title = "FT Line",
                                detail = "Built-in icon pack · version 1.0.0",
                                value = if (activePackId.isBlank()) "Active" else "Activate",
                                onClick = if (activePackId.isBlank()) null else ({ activateBuiltin() }),
                            )
                            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                            Column(modifier = Modifier.padding(FtSpacing.md)) {
                                Text("Pack preview", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                                Spacer(Modifier.height(FtSpacing.sm))
                                Row(horizontalArrangement = Arrangement.spacedBy(FtSpacing.sm)) {
                                    listOf(
                                        FtIcons.Home, FtIcons.Folder, FtIcons.Search, FtIcons.Image,
                                        FtIcons.Music, FtIcons.Lock, FtIcons.Usb, FtIcons.Archive,
                                    ).forEach { icon -> IconPreviewTile(icon = icon) }
                                }
                                Spacer(Modifier.height(FtSpacing.sm))
                                Text(
                                    "Every screen in FT-Files resolves icons through the same registry, so activating a pack remaps the whole app at once. Unknown ids fall back to the folder glyph.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            installed.forEach { plugin ->
                                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                                Column(modifier = Modifier.padding(horizontal = FtSpacing.md, vertical = FtSpacing.sm)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(plugin.name, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                                            Text(
                                                "${plugin.kind} · v${plugin.version}" + (plugin.author.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = scheme.onSurfaceVariant,
                                            )
                                        }
                                        Text(
                                            if (activePackId == plugin.id) "Active" else plugin.id,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (activePackId == plugin.id) scheme.primary else scheme.onSurfaceVariant,
                                        )
                                    }
                                    Spacer(Modifier.height(FtSpacing.xs))
                                    Row {
                                        if (plugin.kind == "icon-pack" && activePackId != plugin.id) {
                                            Button(onClick = { activateOnline(plugin.id, plugin.dir) }, modifier = Modifier.weight(1f)) {
                                                Text("Activate icons")
                                            }
                                            Spacer(Modifier.width(FtSpacing.xs))
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                scope.launch {
                                                    val wasActive = activePackId == plugin.id
                                                    if (wasActive) {
                                                        FtIconRegistry.resetToBuiltin()
                                                        activePackId = ""
                                                        graph.settingsRepository.update { it.copy(activeIconPackId = "") }
                                                    }
                                                    val removed = withContext(Dispatchers.IO) { repo.removeInstalled(plugin.id) }
                                                    val launcherRestored = if (wasActive) {
                                                        com.ftfiles.app.ui.LauncherIconSwitcher.useClassic(context, enabled = false)
                                                    } else true
                                                    refreshTick++
                                                    val message = when {
                                                        !removed -> "${plugin.name} could not be removed"
                                                        !launcherRestored -> "${plugin.name} removed; Android refused the launcher icon reset"
                                                        else -> "${plugin.name} removed"
                                                    }
                                                    snackbarHostState.showSnackbar(message)
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text("Remove", color = scheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Column {
                    FtSectionHeader(title = "Security rules")
                    Spacer(Modifier.height(FtSpacing.sm))
                    FtGroupCard {
                        Column(modifier = Modifier.padding(FtSpacing.md), verticalArrangement = Arrangement.spacedBy(FtSpacing.xs)) {
                            SecurityBullet("Packs are declarative manifests + resources — no arbitrary code runs inside FT-Files.")
                            SecurityBullet("Downloads are HTTPS-only and SHA-256-verified against the index before extraction.")
                            SecurityBullet("Extraction is zip-slip safe with size limits; corrupt packs fail loudly, never partially activate.")
                            SecurityBullet("Removing a pack restores the built-in FT Line mapping everywhere immediately.")
                            SecurityBullet("Default index: ${PluginDefaults.DEFAULT_INDEX_URL}")
                        }
                    }
                }
                Spacer(Modifier.height(FtSpacing.xl))
            }
        }
        SnackbarHost(hostState = snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = FtSpacing.xxl))
    }

    if (editUrlOpen) {
        var urlText by remember(configuredUrl) { mutableStateOf(configuredUrl) }
        AlertDialog(
            onDismissRequest = { editUrlOpen = false },
            title = { Text("Plugin index URL") },
            text = {
                Column {
                    OutlinedTextField(
                        value = urlText,
                        onValueChange = { urlText = it },
                        label = { Text("HTTPS index.json URL") },
                        singleLine = false,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(FtSpacing.xs))
                    Text(
                        "Leave empty to use the default FT-Files repository index. Only HTTPS URLs are accepted.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch { graph.settingsRepository.update { it.copy(pluginIndexUrl = urlText.trim()) } }
                    editUrlOpen = false
                    refreshTick++
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editUrlOpen = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun IconPreviewTile(icon: ImageVector) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(FtRadii.small)).background(scheme.primary.copy(alpha = 0.13f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(21.dp))
    }
}

@Composable
private fun SecurityBullet(text: String) {
    val scheme = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.Top) {
        Icon(FtIcons.Shield, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(FtSpacing.sm))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
    }
}
