package com.ftfiles.app.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ftfiles.designsystem.theme.FtAccent
import com.ftfiles.designsystem.theme.FtThemeMode
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

enum class FtSortMode(val label: String) {
    NAME_ASC("Name · A to Z"),
    NAME_DESC("Name · Z to A"),
    SIZE_DESC("Size · Largest first"),
    SIZE_ASC("Size · Smallest first"),
    MODIFIED_DESC("Date · Newest first"),
    MODIFIED_ASC("Date · Oldest first"),
}

enum class FtDefaultView(val label: String) {
    LIST("List"),
    GRID("Grid"),
}

/**
 * Phone dock behaviour (compact screens):
 * - DOCK: always-expanded icon dock (the original design).
 * - CAPSULE: dock compresses to a small pill (current page + settings)
 *   when scrolling up, and expands with animation on scroll down.
 * - MINIMAL: two floating circles — left shows/opens the page switcher for
 *   the current page, right opens Settings.
 */
enum class FtDockBehaviour(val label: String) {
    DOCK("Dock"),
    CAPSULE("Capsule"),
    MINIMAL("Minimal"),
}

/** Global motion behaviour: FULL = entrances/float/transitions, REDUCED = instant UI, OFF = no animation. */
enum class FtTransitionStyle(val label: String) {
    SLIDE("Slide"),
    FADE("Fade"),
    SCALE("Scale"),
    SPRING("Spring"),
}
/** Floating-dock glass rendering style. */
enum class FtDockStyle(val label: String) {
    GLASS("Glass"),
    FROSTED("Frosted"),
    GLOW("Glow"),
    BUBBLE("Bubble"),
}

enum class FtAnimationLevel(val label: String) {
    FULL("Full"),
    REDUCED("Reduced"),
    OFF("Off"),
}

/** Every field here changes real app behaviour and is persisted (spec §5.6). */
data class FtSettings(
    val onboardingCompleted: Boolean = false,
    val themeMode: FtThemeMode = FtThemeMode.SYSTEM,
    val accent: FtAccent = FtAccent.PORCELAIN,
    /** Hue in degrees for FtAccent.CUSTOM, chosen from the full rainbow palette. */
    val customAccentHue: Float = 218f,
    val fullEffects: Boolean = true,
    val haptics: Boolean = true,
    /** Kept for migration compatibility; dock names are now always hidden (icon-only dock). */
    val dockLabels: Boolean = false,
    val dockBehaviour: FtDockBehaviour = FtDockBehaviour.DOCK,
    /** HTTPS URL of the online plugin index JSON. Empty = built-in default (see PluginRepository). */
    val pluginIndexUrl: String = "",
    /** Id of the active online icon pack, or "" for the built-in FT Line pack. */
    val activeIconPackId: String = "",
    val animationLevel: FtAnimationLevel = FtAnimationLevel.FULL,
    val pageTransitions: Boolean = true,
    /** Page transition style when [pageTransitions] is on. */
    val transitionStyle: FtTransitionStyle = FtTransitionStyle.SLIDE,
    val dockStyle: FtDockStyle = FtDockStyle.GLASS,
    /** App language tag: "" = system, "en", "es". Applied via LocaleManager (API 33+). */
    val appLanguage: String = "",
    /** When false, rarely-used advanced tools are hidden from Tools/Home/sidebar. */
    val advancedToolsVisible: Boolean = false,
    /** Google OAuth Android client id for Drive sign-in (user-provided, per Google Console). */
    val googleOAuthClientId: String = "",
    val googleOAuthClientSecret: String = "",
    /** Google Drive polling interval in minutes (0 = manual/refresh-only). */
    val driveSyncMinutes: Int = 5,
    val defaultView: FtDefaultView = FtDefaultView.LIST,
    val defaultSort: FtSortMode = FtSortMode.NAME_ASC,
    val showHiddenFiles: Boolean = false,
    val confirmDelete: Boolean = true,
    val vaultAutoLockMinutes: Int = 5,
    /** Persisted SAF tree URI granted by the user, or null. */
    val safTreeUri: String? = null,
    /** Persisted virtual-letter overrides: driveId=letter pairs separated by ';'. */
    val letterOverrides: String = "",
    /** Persisted custom drive labels: driveId=uriEncodedLabel pairs separated by ';'. */
    val driveLabels: String = "",
) {
    fun letterOverrideFor(driveId: String): Char? =
        letterOverrides.split(';').firstOrNull { it.startsWith("$driveId=") }?.substringAfter('=', "")?.firstOrNull()

    fun withLetterOverride(driveId: String, letter: Char): FtSettings {
        val kept = letterOverrides.split(';').filter { it.isNotBlank() && !it.startsWith("$driveId=") }
        return copy(letterOverrides = (kept + "$driveId=$letter").joinToString(";"))
    }

    fun driveLabelFor(driveId: String): String? =
        driveLabels.split(';').firstOrNull { it.startsWith("$driveId=") }
            ?.substringAfter('=', "")
            ?.takeIf { it.isNotBlank() }
            ?.let { runCatching { android.net.Uri.decode(it) }.getOrDefault(it) }

    fun withDriveLabel(driveId: String, label: String): FtSettings {
        val encoded = android.net.Uri.encode(label.trim())
        val kept = driveLabels.split(';').filter { it.isNotBlank() && !it.startsWith("$driveId=") }
        val next = if (encoded.isBlank()) kept else kept + "$driveId=$encoded"
        return copy(driveLabels = next.joinToString(";"))
    }
}

private val Context.settingsDataStore by preferencesDataStore(name = "ftfiles_settings")

class SettingsRepository(
    private val context: Context,
    scope: CoroutineScope,
) {
    private object Keys {
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_completed")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT = stringPreferencesKey("accent")
        val CUSTOM_ACCENT_HUE = floatPreferencesKey("custom_accent_hue")
        val FULL_EFFECTS = booleanPreferencesKey("full_effects")
        val HAPTICS = booleanPreferencesKey("haptics")
        val DOCK_LABELS = booleanPreferencesKey("dock_labels")
        val DOCK_BEHAVIOUR = stringPreferencesKey("dock_behaviour")
        val PLUGIN_INDEX_URL = stringPreferencesKey("plugin_index_url")
        val ACTIVE_ICON_PACK = stringPreferencesKey("active_icon_pack_id")
        val ANIMATION_LEVEL = stringPreferencesKey("animation_level")
        val PAGE_TRANSITIONS = booleanPreferencesKey("page_transitions")
        val TRANSITION_STYLE = stringPreferencesKey("transition_style")
        val DOCK_STYLE = stringPreferencesKey("dock_style")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val ADVANCED_TOOLS = booleanPreferencesKey("advanced_tools_visible")
        val GOOGLE_CLIENT_ID = stringPreferencesKey("google_oauth_client_id")
        val GOOGLE_CLIENT_SECRET = stringPreferencesKey("google_oauth_client_secret")
        val DRIVE_SYNC_MINUTES = intPreferencesKey("drive_sync_minutes")
        val DEFAULT_VIEW = stringPreferencesKey("default_view")
        val DEFAULT_SORT = stringPreferencesKey("default_sort")
        val SHOW_HIDDEN = booleanPreferencesKey("show_hidden_files")
        val CONFIRM_DELETE = booleanPreferencesKey("confirm_delete")
        val VAULT_AUTO_LOCK = intPreferencesKey("vault_auto_lock_minutes")
        val SAF_TREE_URI = stringPreferencesKey("saf_tree_uri")
        val LETTER_OVERRIDES = stringPreferencesKey("letter_overrides")
        val DRIVE_LABELS = stringPreferencesKey("drive_labels")
    }

    private val _settings = MutableStateFlow<FtSettings?>(null)

    /** Null until the first DataStore emission arrives (UI shows a brief brand splash). */
    val settingsState: StateFlow<FtSettings?> = _settings.asStateFlow()

    val settings: Flow<FtSettings> = context.settingsDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { prefs -> preferencesToSettings(prefs) }

    private fun preferencesToSettings(prefs: androidx.datastore.preferences.core.Preferences): FtSettings {
        return FtSettings(
            onboardingCompleted = prefs[Keys.ONBOARDING_DONE] ?: false,
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { FtThemeMode.valueOf(it) }.getOrNull() } ?: FtThemeMode.SYSTEM,
            accent = prefs[Keys.ACCENT]?.let { runCatching { FtAccent.valueOf(it) }.getOrNull() } ?: FtAccent.PORCELAIN,
            customAccentHue = prefs[Keys.CUSTOM_ACCENT_HUE]?.let { if (it.isFinite()) it.mod(360f) else 218f } ?: 218f,
            fullEffects = prefs[Keys.FULL_EFFECTS] ?: true,
            haptics = prefs[Keys.HAPTICS] ?: true,
            dockLabels = prefs[Keys.DOCK_LABELS] ?: false,
            dockBehaviour = prefs[Keys.DOCK_BEHAVIOUR]?.let { runCatching { FtDockBehaviour.valueOf(it) }.getOrNull() } ?: FtDockBehaviour.DOCK,
            pluginIndexUrl = prefs[Keys.PLUGIN_INDEX_URL] ?: "",
            activeIconPackId = prefs[Keys.ACTIVE_ICON_PACK] ?: "",
            animationLevel = prefs[Keys.ANIMATION_LEVEL]?.let { runCatching { FtAnimationLevel.valueOf(it) }.getOrNull() } ?: FtAnimationLevel.FULL,
            pageTransitions = prefs[Keys.PAGE_TRANSITIONS] ?: true,
            transitionStyle = prefs[Keys.TRANSITION_STYLE]?.let { runCatching { FtTransitionStyle.valueOf(it) }.getOrNull() } ?: FtTransitionStyle.SLIDE,
            dockStyle = prefs[Keys.DOCK_STYLE]?.let { runCatching { FtDockStyle.valueOf(it) }.getOrNull() } ?: FtDockStyle.GLASS,
            appLanguage = prefs[Keys.APP_LANGUAGE] ?: "",
            advancedToolsVisible = prefs[Keys.ADVANCED_TOOLS] ?: false,
            googleOAuthClientId = prefs[Keys.GOOGLE_CLIENT_ID] ?: "",
            googleOAuthClientSecret = prefs[Keys.GOOGLE_CLIENT_SECRET] ?: "",
            driveSyncMinutes = prefs[Keys.DRIVE_SYNC_MINUTES] ?: 5,
            defaultView = prefs[Keys.DEFAULT_VIEW]?.let { runCatching { FtDefaultView.valueOf(it) }.getOrNull() } ?: FtDefaultView.LIST,
            defaultSort = prefs[Keys.DEFAULT_SORT]?.let { runCatching { FtSortMode.valueOf(it) }.getOrNull() } ?: FtSortMode.NAME_ASC,
            showHiddenFiles = prefs[Keys.SHOW_HIDDEN] ?: false,
            confirmDelete = prefs[Keys.CONFIRM_DELETE] ?: true,
            vaultAutoLockMinutes = prefs[Keys.VAULT_AUTO_LOCK] ?: 5,
            safTreeUri = prefs[Keys.SAF_TREE_URI],
            letterOverrides = prefs[Keys.LETTER_OVERRIDES] ?: "",
            driveLabels = prefs[Keys.DRIVE_LABELS] ?: "",
        )
    }

    init {
        scope.launch {
            settings.collect { _settings.value = it }
        }
    }

    suspend fun update(transform: (FtSettings) -> FtSettings) {
        // DataStore serializes `edit`; read current prefs inside that transaction so
        // independent field updates cannot restore stale unrelated fields.
        context.settingsDataStore.edit { prefs ->
            val before = preferencesToSettings(prefs)
            val after = transform(before)
            val safeCustomAccentHue = if (after.customAccentHue.isFinite()) after.customAccentHue.mod(360f) else before.customAccentHue
            prefs[Keys.ONBOARDING_DONE] = after.onboardingCompleted
            prefs[Keys.THEME_MODE] = after.themeMode.name
            prefs[Keys.ACCENT] = after.accent.name
            prefs[Keys.CUSTOM_ACCENT_HUE] = safeCustomAccentHue
            prefs[Keys.FULL_EFFECTS] = after.fullEffects
            prefs[Keys.HAPTICS] = after.haptics
            prefs[Keys.DOCK_LABELS] = after.dockLabels
            prefs[Keys.DOCK_BEHAVIOUR] = after.dockBehaviour.name
            prefs[Keys.PLUGIN_INDEX_URL] = after.pluginIndexUrl
            prefs[Keys.ACTIVE_ICON_PACK] = after.activeIconPackId
            prefs[Keys.ANIMATION_LEVEL] = after.animationLevel.name
            prefs[Keys.PAGE_TRANSITIONS] = after.pageTransitions
            prefs[Keys.TRANSITION_STYLE] = after.transitionStyle.name
            prefs[Keys.DOCK_STYLE] = after.dockStyle.name
            prefs[Keys.APP_LANGUAGE] = after.appLanguage
            prefs[Keys.ADVANCED_TOOLS] = after.advancedToolsVisible
            prefs[Keys.GOOGLE_CLIENT_ID] = after.googleOAuthClientId
            prefs[Keys.GOOGLE_CLIENT_SECRET] = after.googleOAuthClientSecret
            prefs[Keys.DRIVE_SYNC_MINUTES] = after.driveSyncMinutes
            prefs[Keys.DEFAULT_VIEW] = after.defaultView.name
            prefs[Keys.DEFAULT_SORT] = after.defaultSort.name
            prefs[Keys.SHOW_HIDDEN] = after.showHiddenFiles
            prefs[Keys.CONFIRM_DELETE] = after.confirmDelete
            prefs[Keys.VAULT_AUTO_LOCK] = after.vaultAutoLockMinutes
            if (after.safTreeUri == null) prefs.remove(Keys.SAF_TREE_URI) else prefs[Keys.SAF_TREE_URI] = after.safTreeUri
            prefs[Keys.LETTER_OVERRIDES] = after.letterOverrides
            prefs[Keys.DRIVE_LABELS] = after.driveLabels
        }
    }

    suspend fun setSafTreeUri(uri: String?) = update { it.copy(safTreeUri = uri) }

    suspend fun completeOnboarding() = update { it.copy(onboardingCompleted = true) }
}
