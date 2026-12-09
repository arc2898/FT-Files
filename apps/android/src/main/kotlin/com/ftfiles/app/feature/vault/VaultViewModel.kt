package com.ftfiles.app.feature.vault

import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ftfiles.app.data.AppGraph
import com.ftfiles.app.data.vault.VaultEntry
import com.ftfiles.app.data.vault.VaultManager
import com.ftfiles.app.data.vault.VaultWrongPasswordException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class VaultUiState(
    val exists: Boolean = false,
    val unlocked: Boolean = false,
    val entries: List<VaultEntry> = emptyList(),
    val vaultSizeBytes: Long = 0,
    val busy: Boolean = false,
    val error: String? = null,
    val message: String? = null,
    val lastActivityMillis: Long = System.currentTimeMillis(),
)

/** Vault state machine over the real [VaultManager]. Passwords are never stored. */
class VaultViewModel(private val graph: AppGraph) : ViewModel() {

    private val manager: VaultManager get() = graph.vaultManager

    private val _state = MutableStateFlow(VaultUiState())
    val state: StateFlow<VaultUiState> = _state.asStateFlow()

    init {
        refreshInfo()
    }

    fun refreshInfo() {
        _state.value = _state.value.copy(
            exists = manager.vaultExists,
            unlocked = manager.isUnlocked,
            entries = if (manager.isUnlocked) manager.entries else emptyList(),
            vaultSizeBytes = manager.vaultSizeBytes,
        )
    }

    fun touch() {
        _state.value = _state.value.copy(lastActivityMillis = System.currentTimeMillis())
    }

    fun clearMessages() {
        _state.value = _state.value.copy(error = null, message = null)
    }

    fun create(password: String, confirmation: String) {
        when {
            password.length < 8 -> { _state.value = _state.value.copy(error = "Use at least 8 characters."); return }
            password != confirmation -> { _state.value = _state.value.copy(error = "Passwords do not match."); return }
        }
        val chars = password.toCharArray()
        _state.value = _state.value.copy(busy = true, error = null)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                manager.create(chars)
                withContext(Dispatchers.Main) {
                    _state.value = _state.value.copy(
                        busy = false, exists = true, unlocked = true, entries = manager.entries,
                        vaultSizeBytes = manager.vaultSizeBytes, message = "Vault created and unlocked",
                        lastActivityMillis = System.currentTimeMillis(),
                    )
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    _state.value = _state.value.copy(busy = false, error = e.message ?: "Could not create the vault")
                }
            } finally {
                chars.fill('\u0000')
            }
        }
    }

    fun unlock(password: String) {
        val chars = password.toCharArray()
        _state.value = _state.value.copy(busy = true, error = null)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                manager.unlock(chars)
                withContext(Dispatchers.Main) {
                    _state.value = _state.value.copy(
                        busy = false, unlocked = true, entries = manager.entries,
                        vaultSizeBytes = manager.vaultSizeBytes, message = "Vault unlocked",
                        lastActivityMillis = System.currentTimeMillis(),
                    )
                }
            } catch (e: VaultWrongPasswordException) {
                withContext(Dispatchers.Main) {
                    _state.value = _state.value.copy(busy = false, error = "Incorrect password. The vault stays locked.")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    _state.value = _state.value.copy(busy = false, error = e.message ?: "Could not unlock the vault")
                }
            } finally {
                chars.fill('\u0000')
            }
        }
    }

    fun lock() {
        manager.lock()
        _state.value = _state.value.copy(unlocked = false, entries = emptyList(), error = null)
    }

    fun importFromUri(uri: Uri) {
        _state.value = _state.value.copy(busy = true, error = null)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                var name: String? = null
                var size = 0L
                graph.context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        name = cursor.getString(0)
                        if (!cursor.isNull(1)) size = cursor.getLong(1)
                    }
                }
                val mime = graph.context.contentResolver.getType(uri)
                val input = graph.context.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Android could not open that file")
                input.use { stream ->
                    manager.importFile(name ?: uri.lastPathSegment ?: "Imported file", mime, stream, size)
                }
                withContext(Dispatchers.Main) {
                    _state.value = _state.value.copy(
                        busy = false, entries = manager.entries, vaultSizeBytes = manager.vaultSizeBytes,
                        message = "Encrypted into the Vault", lastActivityMillis = System.currentTimeMillis(),
                    )
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    _state.value = _state.value.copy(busy = false, error = e.message ?: "Import failed")
                }
            }
        }
    }

    fun exportEntry(entry: VaultEntry, destination: Uri) {
        _state.value = _state.value.copy(busy = true, error = null)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val output = graph.context.contentResolver.openOutputStream(destination, "wt")
                    ?: throw IllegalStateException("Android could not open the destination")
                output.use { out -> manager.exportEntry(entry, out) }
                withContext(Dispatchers.Main) {
                    _state.value = _state.value.copy(
                        busy = false, message = "“${entry.name}” decrypted to the chosen location",
                        lastActivityMillis = System.currentTimeMillis(),
                    )
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    _state.value = _state.value.copy(busy = false, error = e.message ?: "Export failed — the vault entry may be corrupt")
                }
            }
        }
    }

    fun deleteEntry(entry: VaultEntry) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                manager.deleteEntry(entry)
                withContext(Dispatchers.Main) {
                    _state.value = _state.value.copy(
                        entries = manager.entries, vaultSizeBytes = manager.vaultSizeBytes,
                        message = "Removed from the Vault", lastActivityMillis = System.currentTimeMillis(),
                    )
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    _state.value = _state.value.copy(error = e.message ?: "Delete failed")
                }
            }
        }
    }
}
