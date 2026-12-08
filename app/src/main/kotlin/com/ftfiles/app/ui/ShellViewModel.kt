package com.ftfiles.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ftfiles.app.data.AppGraph
import com.ftfiles.app.data.FtSettings
import com.ftfiles.core.model.DriveInfo
import com.ftfiles.storage.AccessChecker
import com.ftfiles.storage.AccessSnapshot
import com.ftfiles.storage.DriveRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * App-shell state: real drives + real permission snapshot.
 * Recomputed on start, when settings change (SAF grant / letter overrides),
 * and whenever the UI reports ON_RESUME.
 */
class ShellViewModel(private val graph: AppGraph) : ViewModel() {

    val settings: StateFlow<FtSettings?> = graph.settingsRepository.settingsState

    private val _drives = MutableStateFlow<List<DriveInfo>>(emptyList())
    val drives: StateFlow<List<DriveInfo>> = _drives.asStateFlow()

    private val _snapshot = MutableStateFlow<AccessSnapshot?>(null)
    val snapshot: StateFlow<AccessSnapshot?> = _snapshot.asStateFlow()

    init {
        viewModelScope.launch {
            settings.collect { current ->
                if (current != null) refreshInternal(current)
            }
        }
        viewModelScope.launch {
            graph.googleDriveAccounts.accounts.collect {
                settings.value?.let { current -> refreshInternal(current) }
            }
        }
    }

    fun refresh() {
        val current = settings.value ?: return
        viewModelScope.launch { refreshInternal(current) }
    }

    private suspend fun refreshInternal(settings: FtSettings) {
        withContext(Dispatchers.IO) {
            val snap = AccessChecker.snapshot(graph.context, settings.safTreeUri)
            val enumerated = DriveRegistry.enumerate(graph.context, snap, graph.googleDriveAccounts.summaries())
            _snapshot.value = snap
            _drives.value = applyLetters(enumerated, settings)
        }
    }

    /** Applies persisted letter + label overrides, resolving letter collisions deterministically. */
    private fun applyLetters(drives: List<DriveInfo>, settings: FtSettings): List<DriveInfo> {
        val used = mutableSetOf<Char>()
        val result = drives.map { drive ->
            val desired = settings.letterOverrideFor(drive.id) ?: drive.letter
            var letter = desired
            if (letter in used) {
                letter = ('A'..'Z').firstOrNull { it !in used } ?: letter
            }
            used += letter
            drive.copy(
                letter = letter,
                label = settings.driveLabelFor(drive.id) ?: drive.label,
            )
        }
        return result
    }
}
