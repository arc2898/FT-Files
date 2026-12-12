package com.ftfiles.desktop.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ftfiles.core.model.DriveInfo
import com.ftfiles.desktop.data.DesktopPlacesStore
import com.ftfiles.desktop.data.DesktopSettingsState
import com.ftfiles.desktop.data.DesktopSettingsStore
import com.ftfiles.desktop.feature.explorer.ExplorerState
import com.ftfiles.desktop.storage.EfiBoot
import com.ftfiles.desktop.storage.EfiSystemPartition
import com.ftfiles.desktop.storage.RawDisk
import com.ftfiles.desktop.storage.DesktopDrives
import com.ftfiles.desktop.storage.WindowsDrives
import com.ftfiles.desktop.storage.DesktopPlatform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Pages reachable from the sidebar / tool cards. */
enum class ToolPage(val title: String, val subtitle: String) {
    USB_CENTER("USB Center", "Removable drives and connected devices"),
    PARTITIONS("Partition Inspector", "GPT/MBR tables, filesystem signatures, raw disks"),
    EFI_BOOT("EFI / Linux Boot", "Mount the EFI System Partition and maintain boot files"),
}

sealed interface Page {
    data object Home : Page
    data object Explorer : Page
    data object Drives : Page
    data object Tools : Page
    data class Tool(val tool: ToolPage) : Page
    data object Vault : Page
    data object Settings : Page
    data object Ports : Page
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

    /** EFI System Partitions as Windows reports them right now. */
    var efiPartitions by mutableStateOf<List<EfiSystemPartition>>(emptyList())
        private set
    var efiLoading by mutableStateOf(true)
        private set

    /**
     * Explorer sessions (tabs). Each tab owns an independent [ExplorerState],
     * so panes/tabs can sit in different folders at the same time.
     */
    val explorerTabs = mutableStateListOf<ExplorerState>().apply {
        add(ExplorerState(scope, places) { settings })
    }
    var activeTabIndex by mutableStateOf(0)
        private set
    var splitEnabled by mutableStateOf(false)
        private set

    /** The active explorer session. */
    val explorer: ExplorerState
        get() = explorerTabs[activeTabIndex.coerceIn(0, explorerTabs.lastIndex)]

    /** First tab (left pane in split view). */
    val leftExplorer: ExplorerState get() = explorerTabs.first()

    /** Tab shown in the right pane: the active tab, or the second tab. */
    val rightExplorer: ExplorerState
        get() = if (activeTabIndex == 0 && explorerTabs.size > 1) explorerTabs[1] else explorer

    init {
        refreshDrives()
        refreshEfi()
        checkRawAccess()
        scope.launch {
            var tick = 0
            while (true) {
                delay(3_000)
                refreshDrives()
                tick++
                if (tick % 5 == 0) refreshEfi() // ~15 s: PowerShell is heavier than a drive scan
            }
        }
    }

    fun newExplorerTab(path: String? = null): ExplorerState {
        val tab = ExplorerState(scope, places) { settings }
        explorerTabs.add(tab)
        activeTabIndex = explorerTabs.lastIndex
        tab.open(path ?: System.getProperty("user.home"))
        return tab
    }

    fun selectExplorerTab(index: Int) {
        if (index in explorerTabs.indices) activeTabIndex = index
    }

    fun closeExplorerTab(index: Int) {
        if (explorerTabs.size <= 1 || index !in explorerTabs.indices) return
        explorerTabs.removeAt(index)
        activeTabIndex = when {
            index < activeTabIndex -> activeTabIndex - 1
            activeTabIndex >= explorerTabs.size -> explorerTabs.lastIndex
            else -> activeTabIndex
        }
        if (explorerTabs.size < 2) splitEnabled = false
    }

    fun toggleSplitView() {
        if (!splitEnabled && explorerTabs.size < 2) newExplorerTab()
        splitEnabled = !splitEnabled
    }

    fun refreshEfi() {
        scope.launch {
            efiLoading = true
            val (list, _) = EfiBoot.findPartitions()
            efiPartitions = list
            efiLoading = false
        }
    }

    fun mountEfi(esp: EfiSystemPartition) {
        scope.launch {
            val inUse = drives.map { it.letter }.toSet() +
                efiPartitions.mapNotNull { it.driveLetter }.toSet() +
                java.io.File.listRoots().mapNotNull { it.path.firstOrNull { c -> c.isLetter() }?.uppercaseChar() }.toSet()
            val letter = EfiBoot.suggestLetter(inUse)
            EfiBoot.mount(esp, letter)
                .onSuccess {
                    explorer.setStatus("$it - now visible under Locations")
                    refreshDrives()
                    refreshEfi()
                }
                .onFailure { explorer.setStatus(it.message ?: "EFI mount failed", isError = true) }
        }
    }

    fun unmountEfi(esp: EfiSystemPartition) {
        val letter = esp.driveLetter ?: return
        scope.launch {
            EfiBoot.unmount(esp, letter)
                .onSuccess {
                    explorer.setStatus(it)
                    refreshDrives()
                    refreshEfi()
                }
                .onFailure { explorer.setStatus(it.message ?: "EFI unmount failed", isError = true) }
        }
    }

    fun checkRawAccess() {
        scope.launch {
            rawAccess = RawDisk.probeAccess().first
        }
    }

    fun refreshDrives() {
        scope.launch {
            if (drives.isEmpty()) drivesLoading = true
            val next = DesktopDrives.enumerate()
            // Live updates only replace state when the OS-visible set changed,
            // so polling never churns the sidebar or resets scroll positions.
            if (drivesSignature(next) != drivesSignature(drives)) {
                drives = next
            }
            drivesLoading = false
        }
    }

    private fun drivesSignature(list: List<DriveInfo>): String =
        list.joinToString("|") { d ->
            listOf(d.letter, d.rootLocator, d.label, d.totalBytes, d.freeBytes, d.isRemovable, d.kind).joinToString(":")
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
