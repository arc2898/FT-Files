package com.ftfiles.desktop.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ftfiles.core.model.DriveInfo
import com.ftfiles.desktop.data.DesktopPlacesStore
import com.ftfiles.desktop.data.DesktopSettingsState
import com.ftfiles.desktop.data.DesktopSettingsStore
import com.ftfiles.desktop.feature.explorer.ExplorerState
import com.ftfiles.desktop.storage.RawDisk
import com.ftfiles.desktop.storage.DesktopDrives
import com.ftfiles.desktop.storage.WindowsDrives
import com.ftfiles.desktop.storage.DesktopPlatform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Pages reachable from the sidebar / tool cards. */
enum class ToolPage(val title: String, val subtitle: String) {
    USB_CENTER("USB Center", "Removable drives and connected devices"),
    PARTITIONS("Partition Inspector", "GPT/MBR tables, filesystem signatures, raw disks"),
    ARCHIVES("Archive Manager", "ZIP archives: browse, extract, create"),
}

sealed interface Page {
    data object Home : Page
    data object Explorer : Page
    data object Drives : Page
    data object Tools : Page
    data class Tool(val tool: ToolPage) : Page
    data object Vault : Page
    data object Settings : Page
}

/**
 * Root desktop application state. Owns persisted settings, real drive
 * enumeration, the explorer state holder and the current page.
 */
class AppState {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val settingsStore = DesktopSettingsStore()
    val places = DesktopPlacesStore()

    var settings by mutableStateOf(settingsStore.state.value)
        private set

    var drives by mutableStateOf<List<DriveInfo>>(emptyList())
        private set
    var drivesLoading by mutableStateOf(true)
        private set

    var page by mutableStateOf<Page>(Page.Home)
        private set

    /** Null while probing; then what Windows actually allows for raw disk handles. */
    var rawAccess by mutableStateOf<RawDisk.RawAccess?>(null)
        private set

    /** User folders that really exist on this PC (Desktop, Documents, …). */
    val quickAccess: List<Pair<String, java.io.File>> by lazy { WindowsDrives.quickAccess() }

    val explorer = ExplorerState(scope, places) { settings }

    init {
        refreshDrives()
        checkRawAccess()
    }

    fun checkRawAccess() {
        scope.launch {
            rawAccess = RawDisk.probeAccess().first
        }
    }

    fun refreshDrives() {
        scope.launch {
            drivesLoading = true
            drives = DesktopDrives.enumerate()
            drivesLoading = false
        }
    }

    fun navigate(target: Page) {
        page = target
        if (target is Page.Explorer && explorer.currentPath.isBlank()) {
            val home = System.getProperty("user.home")
            explorer.open(home)
        }
    }

    fun openLocation(path: String) {
        explorer.open(path)
        page = Page.Explorer
    }

    fun updateSettings(transform: (DesktopSettingsState) -> DesktopSettingsState) {
        settingsStore.update(transform)
        settings = settingsStore.state.value
    }
}
