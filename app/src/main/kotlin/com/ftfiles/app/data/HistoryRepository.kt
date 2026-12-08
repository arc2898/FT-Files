package com.ftfiles.app.data

import android.content.Context
import com.ftfiles.core.model.FileEntry
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** One real file the user opened through FT-Files. Recorded only on actual opens. */
data class HistoryEntry(
    val name: String,
    val locator: String,
    val providerId: String,
    val isDirectory: Boolean,
    val sizeBytes: Long?,
    val mimeType: String?,
    val accessedAtMillis: Long,
)

/** One real user-favourited file or folder. */
data class FavoriteEntry(
    val name: String,
    val locator: String,
    val providerId: String,
    val isDirectory: Boolean,
    val sizeBytes: Long?,
    val mimeType: String?,
    val addedAtMillis: Long,
)

/** One real recorded tool event (USB permission result, archive extraction, …). */
data class ToolEvent(
    val text: String,
    val atMillis: Long,
    val isError: Boolean = false,
)

data class HistoryState(
    val recent: List<HistoryEntry> = emptyList(),
    val favorites: List<FavoriteEntry> = emptyList(),
    val toolEvents: List<ToolEvent> = emptyList(),
    val loaded: Boolean = false,
)

/**
 * App-private JSON-backed history/favourites store.
 * Entries are only ever created by real user actions inside the app —
 * the production runtime contains no sample or fabricated entries.
 */
class HistoryRepository(
    private val context: Context,
    scope: CoroutineScope,
) {
    private val storeFile: File get() = File(context.filesDir, "ftfiles_history.json")
    private val lock = Any()

    private val _state = MutableStateFlow(HistoryState())
    val state: StateFlow<HistoryState> = _state.asStateFlow()

    init {
        scope.launch(Dispatchers.IO) { reload() }
    }

    suspend fun reload() = withContext(Dispatchers.IO) {
        synchronized(lock) {
            _state.value = loadFromDisk()
        }
    }

    fun isFavorite(locator: String, providerId: String): Boolean =
        _state.value.favorites.any { it.locator == locator && it.providerId == providerId }

    suspend fun recordOpen(entry: FileEntry) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val current = _state.value
            val record = HistoryEntry(
                name = entry.name,
                locator = entry.locator,
                providerId = entry.providerId,
                isDirectory = entry.isDirectory,
                sizeBytes = entry.sizeBytes,
                mimeType = entry.mimeType,
                accessedAtMillis = System.currentTimeMillis(),
            )
            val deduped = current.recent.filterNot { it.locator == record.locator && it.providerId == record.providerId }
            val next = current.copy(
                recent = (listOf(record) + deduped).take(MAX_RECENT),
                loaded = true,
            )
            _state.value = next
            saveToDisk(next)
        }
    }

    /** Returns true when the entry is now favourited, false when removed. */
    suspend fun toggleFavorite(entry: FileEntry): Boolean = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val current = _state.value
            val exists = current.favorites.any { it.locator == entry.locator && it.providerId == entry.providerId }
            val nextFavorites = if (exists) {
                current.favorites.filterNot { it.locator == entry.locator && it.providerId == entry.providerId }
            } else {
                listOf(
                    FavoriteEntry(
                        name = entry.name,
                        locator = entry.locator,
                        providerId = entry.providerId,
                        isDirectory = entry.isDirectory,
                        sizeBytes = entry.sizeBytes,
                        mimeType = entry.mimeType,
                        addedAtMillis = System.currentTimeMillis(),
                    ),
                ) + current.favorites
            }
            val next = current.copy(favorites = nextFavorites, loaded = true)
            _state.value = next
            saveToDisk(next)
            !exists
        }
    }

    suspend fun removeFavorite(locator: String, providerId: String) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val next = _state.value.copy(
                favorites = _state.value.favorites.filterNot { it.locator == locator && it.providerId == providerId },
            )
            _state.value = next
            saveToDisk(next)
        }
    }

    suspend fun clearRecent() = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val next = _state.value.copy(recent = emptyList())
            _state.value = next
            saveToDisk(next)
        }
    }

    suspend fun recordToolEvent(text: String, isError: Boolean = false) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val event = ToolEvent(text = text, atMillis = System.currentTimeMillis(), isError = isError)
            val next = _state.value.copy(
                toolEvents = (listOf(event) + _state.value.toolEvents).take(MAX_EVENTS),
                loaded = true,
            )
            _state.value = next
            saveToDisk(next)
        }
    }

    private fun loadFromDisk(): HistoryState {
        val file = storeFile
        if (!file.exists()) return HistoryState(loaded = true)
        return try {
            val root = JSONObject(file.readText())
            val recent = mutableListOf<HistoryEntry>()
            root.optJSONArray("recent")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    recent += HistoryEntry(
                        name = o.optString("name"),
                        locator = o.optString("locator"),
                        providerId = o.optString("providerId"),
                        isDirectory = o.optBoolean("isDirectory"),
                        sizeBytes = if (o.has("sizeBytes") && !o.isNull("sizeBytes")) o.optLong("sizeBytes") else null,
                        mimeType = if (o.has("mimeType") && !o.isNull("mimeType")) o.optString("mimeType") else null,
                        accessedAtMillis = o.optLong("accessedAtMillis"),
                    )
                }
            }
            val favorites = mutableListOf<FavoriteEntry>()
            root.optJSONArray("favorites")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    favorites += FavoriteEntry(
                        name = o.optString("name"),
                        locator = o.optString("locator"),
                        providerId = o.optString("providerId"),
                        isDirectory = o.optBoolean("isDirectory"),
                        sizeBytes = if (o.has("sizeBytes") && !o.isNull("sizeBytes")) o.optLong("sizeBytes") else null,
                        mimeType = if (o.has("mimeType") && !o.isNull("mimeType")) o.optString("mimeType") else null,
                        addedAtMillis = o.optLong("addedAtMillis"),
                    )
                }
            }
            val events = mutableListOf<ToolEvent>()
            root.optJSONArray("toolEvents")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    events += ToolEvent(
                        text = o.optString("text"),
                        atMillis = o.optLong("atMillis"),
                        isError = o.optBoolean("isError"),
                    )
                }
            }
            HistoryState(recent = recent, favorites = favorites, toolEvents = events, loaded = true)
        } catch (_: Exception) {
            // Corrupt local store must never crash the app; start clean and overwrite on next save.
            HistoryState(loaded = true)
        }
    }

    private fun saveToDisk(state: HistoryState) {
        try {
            val root = JSONObject()
            val recentArr = JSONArray()
            state.recent.forEach { e ->
                recentArr.put(
                    JSONObject()
                        .put("name", e.name)
                        .put("locator", e.locator)
                        .put("providerId", e.providerId)
                        .put("isDirectory", e.isDirectory)
                        .put("sizeBytes", e.sizeBytes ?: JSONObject.NULL)
                        .put("mimeType", e.mimeType ?: JSONObject.NULL)
                        .put("accessedAtMillis", e.accessedAtMillis),
                )
            }
            root.put("recent", recentArr)
            val favArr = JSONArray()
            state.favorites.forEach { e ->
                favArr.put(
                    JSONObject()
                        .put("name", e.name)
                        .put("locator", e.locator)
                        .put("providerId", e.providerId)
                        .put("isDirectory", e.isDirectory)
                        .put("sizeBytes", e.sizeBytes ?: JSONObject.NULL)
                        .put("mimeType", e.mimeType ?: JSONObject.NULL)
                        .put("addedAtMillis", e.addedAtMillis),
                )
            }
            root.put("favorites", favArr)
            val eventArr = JSONArray()
            state.toolEvents.forEach { ev ->
                eventArr.put(
                    JSONObject()
                        .put("text", ev.text)
                        .put("atMillis", ev.atMillis)
                        .put("isError", ev.isError),
                )
            }
            root.put("toolEvents", eventArr)
            val tmp = File(storeFile.parentFile, "ftfiles_history.json.tmp")
            tmp.writeText(root.toString())
            if (!tmp.renameTo(storeFile)) {
                storeFile.writeText(root.toString())
                tmp.delete()
            }
        } catch (_: Exception) {
            // Persistence failure is surfaced by the in-memory state still updating;
            // a failed disk write must not crash file operations.
        }
    }

    private companion object {
        const val MAX_RECENT = 200
        const val MAX_EVENTS = 100
    }
}
