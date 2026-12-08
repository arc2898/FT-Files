package com.ftfiles.app.feature.vault

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ftfiles.app.data.AppGraph
import com.ftfiles.app.data.GraphViewModelFactory
import com.ftfiles.app.data.vault.VaultEntry
import com.ftfiles.app.ui.common.FtSubHeader
import com.ftfiles.app.ui.common.formatDateTime
import com.ftfiles.core.model.FileTypes
import com.ftfiles.core.model.SizeFormat
import com.ftfiles.designsystem.components.FtCard
import com.ftfiles.designsystem.components.FtCircleIconButton
import com.ftfiles.designsystem.components.FtEmptyState
import com.ftfiles.designsystem.components.FtSectionHeader
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtRadii
import com.ftfiles.designsystem.theme.FtSpacing
import kotlinx.coroutines.delay

/**
 * Shadow Vault experience over real AES-256-GCM storage.
 * There is intentionally no password recovery: a forgotten password means
 * the vault contents are unrecoverable — the UI says so plainly.
 */
@Composable
fun VaultScreen(graph: AppGraph) {
    val context = LocalContext.current
    val vm: VaultViewModel = viewModel(factory = GraphViewModelFactory(graph))
    val state by vm.state.collectAsStateWithLifecycle()
    val settings by graph.settingsRepository.settingsState.collectAsStateWithLifecycle()

    var pendingExport by remember { mutableStateOf<VaultEntry?>(null) }
    var deleteTarget by remember { mutableStateOf<VaultEntry?>(null) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            vm.importFromUri(uri)
        }
        vm.touch()
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val entry = pendingExport
        if (uri != null && entry != null) {
            vm.exportEntry(entry, uri)
        }
        pendingExport = null
        vm.touch()
    }

    // Auto-lock after inactivity (0 = never).
    LaunchedEffect(state.unlocked, settings?.vaultAutoLockMinutes) {
        val minutes = settings?.vaultAutoLockMinutes ?: 5
        if (state.unlocked && minutes > 0) {
            while (true) {
                delay(2_000)
                val idleMillis = System.currentTimeMillis() - vm.state.value.lastActivityMillis
                if (idleMillis > minutes * 60_000L) {
                    vm.lock()
                    break
                }
            }
        }
    }

    val scheme = MaterialTheme.colorScheme

    Column(modifier = Modifier.fillMaxSize()) {
        FtSubHeader(
            title = "Shadow Vault",
            subtitle = when {
                !state.exists -> "Encrypted private storage"
                state.unlocked -> "Unlocked · ${state.entries.size} entr${if (state.entries.size == 1) "y" else "ies"}"
                else -> "Locked"
            },
            actions = {
                if (state.unlocked) {
                    FtCircleIconButton(icon = FtIcons.Lock, contentDescription = "Lock vault", onClick = { vm.lock() })
                }
            },
        )

        LazyColumn(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(FtSpacing.md),
            verticalArrangement = Arrangement.spacedBy(FtSpacing.lg),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                VaultStatusCard(state = state)
            }

            if (state.error != null) {
                item {
                    FtCard {
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(FtIcons.Warning, contentDescription = null, tint = scheme.error, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(FtSpacing.md))
                            Text(state.error ?: "", style = MaterialTheme.typography.bodyMedium, color = scheme.error)
                        }
                    }
                }
            }
            if (state.message != null) {
                item {
                    FtCard {
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(FtIcons.Check, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(FtSpacing.md))
                            Text(state.message ?: "", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
                        }
                    }
                }
            }

            when {
                !state.exists -> item {
                    CreateVaultForm(state = state, onCreate = { password, confirmation ->
                        vm.create(password, confirmation)
                        vm.touch()
                    })
                }
                !state.unlocked -> item {
                    UnlockVaultForm(state = state, onUnlock = { password ->
                        vm.unlock(password)
                        vm.touch()
                    })
                }
                else -> {
                    item {
                        FtSectionHeader(title = "Encrypted files")
                        Spacer(Modifier.height(FtSpacing.sm))
                        Button(
                            onClick = { importLauncher.launch(arrayOf("*/*")) },
                            enabled = !state.busy,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(FtIcons.Plus, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(FtSpacing.xs))
                            Text(if (state.busy) "Encrypting…" else "Import files")
                        }
                        if (state.entries.isEmpty()) {
                            Spacer(Modifier.height(FtSpacing.md))
                            FtEmptyState(
                                icon = FtIcons.Shield,
                                title = "The Vault is empty",
                                message = "Import files to encrypt them into the Vault. Originals stay where they are unless you delete them yourself in the file explorer.",
                            )
                        }
                    }
                    items(state.entries, key = { it.id }) { entry ->
                        FtCard(contentPadding = FtSpacing.md) {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(FtRadii.control)).background(scheme.primary.copy(alpha = 0.13f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            when (FileTypes.categoryFor(entry.name, entry.mimeType)) {
                                                com.ftfiles.core.model.FileCategory.IMAGES -> FtIcons.Image
                                                com.ftfiles.core.model.FileCategory.VIDEOS -> FtIcons.Video
                                                com.ftfiles.core.model.FileCategory.AUDIO -> FtIcons.Music
                                                com.ftfiles.core.model.FileCategory.ARCHIVES -> FtIcons.Archive
                                                else -> FtIcons.Document
                                            },
                                            contentDescription = null,
                                            tint = scheme.primary,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                    Spacer(Modifier.width(FtSpacing.md))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(entry.name, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                                        Text(
                                            "${SizeFormat.format(entry.sizeBytes)} · added ${formatDateTime(entry.addedAtMillis)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Spacer(Modifier.height(FtSpacing.sm))
                                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                                Spacer(Modifier.height(FtSpacing.sm))
                                Row {
                                    OutlinedButton(
                                        onClick = {
                                            pendingExport = entry
                                            exportLauncher.launch(entry.name)
                                        },
                                        enabled = !state.busy,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text("Export decrypted")
                                    }
                                    Spacer(Modifier.width(FtSpacing.sm))
                                    OutlinedButton(
                                        onClick = { deleteTarget = entry },
                                        enabled = !state.busy,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text("Remove", color = scheme.error)
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Text(
                            "Exports are written only to the location you pick in Android's save dialog. Removing an entry permanently deletes its encrypted copy.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item {
                FtCard {
                    Column {
                        Text("How the Vault protects files", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                        Spacer(Modifier.height(FtSpacing.xs))
                        Text(
                            "AES-256-GCM encryption with a fresh random IV per file, keys derived from your password with PBKDF2-HMAC-SHA256 (600,000 iterations) and a random per-vault salt. File names live only inside the encrypted manifest. The key exists in memory only while unlocked and is wiped on lock.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(FtSpacing.sm))
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(FtIcons.Warning, contentDescription = null, tint = scheme.error, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(FtSpacing.sm))
                            Text(
                                "There is no password recovery. If you forget the password, the Vault contents cannot be recovered by FT-Files or anyone else.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(FtSpacing.xl))
            }
        }
    }

    deleteTarget?.let { entry ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            icon = { Icon(FtIcons.Trash, contentDescription = null, tint = scheme.error) },
            title = { Text("Remove from Vault?") },
            text = { Text("“${entry.name}” and its encrypted copy will be permanently deleted. This cannot be undone.") },
            confirmButton = {
                Button(onClick = {
                    deleteTarget = null
                    vm.deleteEntry(entry)
                }) { Text("Remove permanently") }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } },
        )
    }

    @Suppress("UNUSED_EXPRESSION")
    context
}

@Composable
private fun VaultStatusCard(state: VaultUiState) {
    val scheme = MaterialTheme.colorScheme
    FtCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(52.dp).clip(RoundedCornerShape(FtRadii.large)).background(scheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (state.unlocked) FtIcons.Shield else FtIcons.Lock,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(28.dp),
                )
            }
            Spacer(Modifier.width(FtSpacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    when {
                        !state.exists -> "No vault yet"
                        state.unlocked -> "Vault unlocked"
                        else -> "Vault locked"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                )
                Text(
                    when {
                        !state.exists -> "Create one to encrypt files on this device"
                        state.unlocked -> "${state.entries.size} entr${if (state.entries.size == 1) "y" else "ies"} · ${SizeFormat.format(state.vaultSizeBytes)} on disk"
                        else -> "${SizeFormat.format(state.vaultSizeBytes)} encrypted on this device"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            if (state.busy) {
                androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(22.dp), color = scheme.primary)
            }
        }
    }
}

@Composable
private fun CreateVaultForm(state: VaultUiState, onCreate: (String, String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    val matches = password.isNotEmpty() && password == confirmation
    val longEnough = password.length >= 8
    FtCard {
        Column {
            Text("Create your vault", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
            Spacer(Modifier.height(FtSpacing.xs))
            Text(
                "Choose a strong password you will remember. It is never stored — only a key derived from it protects your files.",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(FtSpacing.md))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("New password") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(FtSpacing.sm))
            OutlinedTextField(
                value = confirmation,
                onValueChange = { confirmation = it },
                label = { Text("Confirm password") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
                isError = confirmation.isNotEmpty() && confirmation != password,
                supportingText = {
                    if (confirmation.isNotEmpty() && confirmation != password) Text("Passwords do not match yet")
                },
            )
            Spacer(Modifier.height(FtSpacing.xs))
            Text(
                when {
                    password.isEmpty() -> "Minimum 8 characters."
                    !longEnough -> "Use at least 8 characters."
                    password.length < 14 -> "Good start — longer passphrases are stronger."
                    matches -> "Passwords match."
                    else -> "Confirm your password above."
                },
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(FtSpacing.md))
            Button(
                onClick = { onCreate(password, confirmation) },
                enabled = matches && longEnough && !state.busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (state.busy) "Creating…" else "Create vault")
            }
            LaunchedEffect(state.unlocked) {
                if (state.unlocked) {
                    password = ""
                    confirmation = ""
                }
            }
        }
    }
}

@Composable
private fun UnlockVaultForm(state: VaultUiState, onUnlock: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var password by remember { mutableStateOf("") }
    FtCard {
        Column {
            Text("Unlock the Vault", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
            Spacer(Modifier.height(FtSpacing.md))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Vault password") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(FtSpacing.md))
            Button(
                onClick = {
                    onUnlock(password)
                    password = ""
                },
                enabled = password.isNotEmpty() && !state.busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (state.busy) "Unlocking…" else "Unlock")
            }
        }
    }
}
