package com.ftfiles.desktop.feature.tools

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.unit.dp
import com.ftfiles.core.model.SizeFormat
import com.ftfiles.designsystem.components.FtCard
import com.ftfiles.designsystem.components.FtEmptyState
import com.ftfiles.designsystem.components.FtSectionHeader
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtRadii
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.desktop.storage.EfiBoot
import com.ftfiles.desktop.storage.EfiSystemPartition
import com.ftfiles.desktop.storage.RawDisk
import com.ftfiles.desktop.storage.ShellIntegration
import com.ftfiles.desktop.ui.AppState
import com.ftfiles.desktop.ui.common.chooseDirectory
import java.io.File
import kotlinx.coroutines.launch

/**
 * EFI System Partition maintenance for multi-boot machines.
 *
 * Windows can mount the ESP with a drive letter when elevated; after that the
 * full explorer read/write surface applies (GRUB configs, kernels, initrds,
 * rEFInd, systemd-boot). A backup is offered before any editing.
 */
@Composable
fun EfiBootScreen(app: AppState) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var partitions by remember { mutableStateOf<List<EfiSystemPartition>?>(null) }
    var queryError by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var statusError by remember { mutableStateOf(false) }

    fun refresh() {
        scope.launch {
            partitions = null
            val (list, error) = EfiBoot.findPartitions()
            partitions = list
            queryError = error
        }
    }

    LaunchedEffect(Unit) { refresh() }

    fun mount(esp: EfiSystemPartition) {
        val letter = EfiBoot.suggestLetter(app.drives.map { it.letter }.toSet())
        scope.launch {
            busy = true
            EfiBoot.mount(esp, letter)
                .onSuccess { status = "$it. Open it, edit boot files, then unmount when done."; statusError = false; refresh(); app.refreshDrives(); app.refreshEfi() }
                .onFailure { status = it.message ?: "Mount failed"; statusError = true }
            busy = false
        }
    }

    fun unmount(esp: EfiSystemPartition) {
        val letter = esp.driveLetter ?: return
        scope.launch {
            busy = true
            EfiBoot.unmount(esp, letter)
                .onSuccess { status = it; statusError = false; refresh(); app.refreshDrives(); app.refreshEfi() }
                .onFailure { status = it.message ?: "Unmount failed"; statusError = true }
            busy = false
        }
    }

    fun backup(esp: EfiSystemPartition) {
        val root = esp.root ?: return
        val destination = chooseDirectory("Choose where to store the ESP backup") ?: return
        scope.launch {
            busy = true
            runCatching { EfiBoot.backupTo(destination, root) }
                .onSuccess { status = "Backup written to ${it.absolutePath}"; statusError = false }
                .onFailure { status = it.message ?: "Backup failed"; statusError = true }
            busy = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = FtSpacing.xxl, vertical = FtSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(FtSpacing.md),
    ) {
        Text("EFI / Linux Boot", style = MaterialTheme.typography.headlineLarge, color = scheme.onBackground)
        Text(
            "Maintain boot files on the EFI System Partition (GRUB, rEFInd, systemd-boot, kernels, initrds). Mounting needs administrator rights.",
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
        )

        if (app.rawAccess == RawDisk.RawAccess.DENIED) {
            FtCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Windows denied elevated access to this process. Restart FT-Files as administrator to mount or unmount the ESP. Already-mounted partitions remain browsable.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.error,
                )
            }
        }

        FtSectionHeader(title = "EFI System Partitions")
        when {
            partitions == null && queryError == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(FtSpacing.xs))
                Text("Querying partitions…", style = MaterialTheme.typography.bodySmall)
            }
            else -> {
                val list = partitions.orEmpty()
                if (list.isEmpty()) {
                    FtEmptyState(
                        icon = FtIcons.Drive,
                        title = "No EFI System Partition found",
                        message = queryError ?: "Windows reported no GPT partition of type EFI System. This may be an MBR-only machine.",
                    )
                }
                list.forEach { esp ->
                    EspCard(esp, busy, onMount = { mount(esp) }, onUnmount = { unmount(esp) }, onBackup = { backup(esp) }, app = app)
                }
            }
        }

        status?.let { message ->
            FtCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (statusError) FtIcons.Warning else FtIcons.Check,
                        contentDescription = null,
                        tint = if (statusError) scheme.error else scheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(FtSpacing.xs))
                    Text(message, style = MaterialTheme.typography.bodySmall, color = if (statusError) scheme.error else scheme.onSurface)
                }
            }
        }

        FtCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(FtSpacing.xxs)) {
                Text("Before editing boot files", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                Text("• Back up the ESP first (button above).", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                Text("• FAT32 ignores case; Linux boot paths are case-sensitive. Keep exact names (grub.cfg, vmlinuz-linux…).", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                Text("• Do not edit from the other OS while it is hibernated.", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                Text("• Keep at least one known-good boot entry until the new one boots.", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(FtSpacing.xl))
    }
}

@Composable
private fun EspCard(
    esp: EfiSystemPartition,
    busy: Boolean,
    onMount: () -> Unit,
    onUnmount: () -> Unit,
    onBackup: () -> Unit,
    app: AppState,
) {
    val scheme = MaterialTheme.colorScheme
    val root = esp.root
    val entries = remember(esp.driveLetter, esp) { root?.let { EfiBoot.bootEntries(it) }.orEmpty() }
    FtCard(modifier = Modifier.fillMaxWidth()) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(FtIcons.Shield, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(FtSpacing.xs))
                Column(Modifier.weight(1f)) {
                    Text(
                        "ESP · disk ${esp.diskNumber}, partition ${esp.partitionNumber}",
                        style = MaterialTheme.typography.titleSmall,
                        color = scheme.onSurface,
                    )
                    Text(
                        listOfNotNull(
                            SizeFormat.format(esp.sizeBytes),
                            esp.filesystem,
                            esp.label,
                            esp.driveLetter?.let { "mounted at $it:" } ?: "not mounted",
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                if (esp.isMounted) {
                    TextButton(onClick = { root?.let { app.openLocation(it.absolutePath) } }) { Text("Browse") }
                    TextButton(onClick = { root?.let { ShellIntegration.openInExplorer(it) } }) { Text("Explorer") }
                }
                TextButton(onClick = if (esp.isMounted) onUnmount else onMount, enabled = !busy) {
                    Text(if (esp.isMounted) "Unmount" else "Mount")
                }
            }
            if (esp.isMounted) {
                Spacer(Modifier.height(FtSpacing.xxs))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        entries.joinToString("  ") { it.name } .ifBlank { "No boot directories found at the ESP root." },
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onBackup, enabled = !busy) { Text("Back up ESP…") }
                }
            }
        }
    }
}
