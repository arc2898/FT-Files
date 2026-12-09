package com.ftfiles.desktop.data

import com.ftfiles.designsystem.theme.FtAccent
import com.ftfiles.designsystem.theme.FtThemeMode
import java.io.File
import java.util.Properties
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Persisted desktop preferences. Stored as a plain properties file in the real
 * per-user application-data directory (%APPDATA%\FT-Files on Windows) — a verified
 * local record, never invented defaults pretending to be user choices.
 */
data class DesktopSettingsState(
    val themeMode: FtThemeMode = FtThemeMode.SYSTEM,
    val accent: FtAccent = FtAccent.PORCELAIN,
    val fullEffects: Boolean = true,
    val showHiddenFiles: Boolean = false,
    val confirmDelete: Boolean = true,
    val compactRows: Boolean = false,
    val animationsEnabled: Boolean = true,
)

class DesktopSettingsStore(
    private val file: File = defaultFile(),
) {
    private val _state = MutableStateFlow(load())
    val state: StateFlow<DesktopSettingsState> = _state.asStateFlow()

    fun update(transform: (DesktopSettingsState) -> DesktopSettingsState) {
        val next = transform(_state.value)
        _state.value = next
        save(next)
    }

    private fun load(): DesktopSettingsState {
        if (!file.isFile) return DesktopSettingsState()
        return try {
            val props = Properties().apply { file.inputStream().use { load(it) } }
            DesktopSettingsState(
                themeMode = props.getProperty("themeMode")?.let { runCatching { FtThemeMode.valueOf(it) }.getOrNull() } ?: FtThemeMode.SYSTEM,
                accent = props.getProperty("accent")?.let { runCatching { FtAccent.valueOf(it) }.getOrNull() } ?: FtAccent.PORCELAIN,
                fullEffects = props.getProperty("fullEffects")?.toBooleanStrictOrNull() ?: true,
                showHiddenFiles = props.getProperty("showHiddenFiles")?.toBooleanStrictOrNull() ?: false,
                confirmDelete = props.getProperty("confirmDelete")?.toBooleanStrictOrNull() ?: true,
                compactRows = props.getProperty("compactRows")?.toBooleanStrictOrNull() ?: false,
                animationsEnabled = props.getProperty("animationsEnabled")?.toBooleanStrictOrNull() ?: true,
            )
        } catch (_: Exception) {
            DesktopSettingsState()
        }
    }

    private fun save(state: DesktopSettingsState) {
        try {
            file.parentFile?.mkdirs()
            val props = Properties().apply {
                setProperty("themeMode", state.themeMode.name)
                setProperty("accent", state.accent.name)
                setProperty("fullEffects", state.fullEffects.toString())
                setProperty("showHiddenFiles", state.showHiddenFiles.toString())
                setProperty("confirmDelete", state.confirmDelete.toString())
                setProperty("compactRows", state.compactRows.toString())
                setProperty("animationsEnabled", state.animationsEnabled.toString())
            }
            file.outputStream().use { props.store(it, "FT-Files desktop settings") }
        } catch (_: Exception) {
            // Settings stay in memory for this session; the UI never claims they were saved.
        }
    }

    companion object {
        fun appDataDir(): File {
            val base = System.getenv("APPDATA")?.takeIf { it.isNotBlank() }
            return if (base != null) File(base, "FT-Files") else File(System.getProperty("user.home"), ".ft-files")
        }

        fun defaultFile(): File = File(appDataDir(), "settings.properties")
    }
}

/** Recent locations and pinned favorites, persisted as one path per line. */
class DesktopPlacesStore(
    private val recentFile: File = File(DesktopSettingsStore.appDataDir(), "recent-locations.txt"),
    private val favoritesFile: File = File(DesktopSettingsStore.appDataDir(), "favorite-locations.txt"),
    private val maxRecent: Int = 24,
) {
    private val _recent = MutableStateFlow(readList(recentFile))
    val recent: StateFlow<List<String>> = _recent.asStateFlow()

    private val _favorites = MutableStateFlow(readList(favoritesFile))
    val favorites: StateFlow<List<String>> = _favorites.asStateFlow()

    fun recordVisit(path: String) {
        if (path.isBlank()) return
        val next = (listOf(path) + _recent.value.filter { it != path }).take(maxRecent)
        _recent.value = next
        writeList(recentFile, next)
    }

    fun toggleFavorite(path: String) {
        val next = if (path in _favorites.value) _favorites.value - path else _favorites.value + path
        _favorites.value = next
        writeList(favoritesFile, next)
    }

    private fun readList(file: File): List<String> {
        if (!file.isFile) return emptyList()
        return runCatching { file.readLines().map { it.trim() }.filter { it.isNotEmpty() } }.getOrDefault(emptyList())
    }

    private fun writeList(file: File, lines: List<String>) {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(lines.joinToString(System.lineSeparator()))
        }
    }
}
