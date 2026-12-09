package com.ftfiles.app.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ftfiles.app.data.AppGraph
import com.ftfiles.core.model.FileCategory
import com.ftfiles.storage.AccessSnapshot
import com.ftfiles.storage.MediaStoreCatalog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Real MediaStore counts for the Home category tiles. Null = not queried/available. */
class HomeViewModel(private val graph: AppGraph) : ViewModel() {

    private val _counts = MutableStateFlow<Map<FileCategory, Long?>>(emptyMap())
    val counts: StateFlow<Map<FileCategory, Long?>> = _counts.asStateFlow()

    val history = graph.historyRepository.state

    private var lastSnapshot: AccessSnapshot? = null

    fun refreshCounts(snapshot: AccessSnapshot?) {
        if (snapshot == null || snapshot == lastSnapshot) return
        lastSnapshot = snapshot
        viewModelScope.launch {
            val result = mutableMapOf<FileCategory, Long?>()
            val categories = listOf(
                FileCategory.IMAGES,
                FileCategory.VIDEOS,
                FileCategory.AUDIO,
                FileCategory.DOCUMENTS,
                FileCategory.ARCHIVES,
                FileCategory.APK,
            )
            // Only query the provider when Android would let the query see anything.
            val canQuery = snapshot.hasAllFilesAccess || snapshot.hasMediaAccess || snapshot.hasLegacyReadAccess
            for (category in categories) {
                result[category] = if (canQuery) {
                    MediaStoreCatalog.count(graph.context, category)
                } else {
                    null
                }
            }
            _counts.value = result
        }
    }
}
