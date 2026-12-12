package com.ftfiles.app.ui

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.ftfiles.app.data.AppGraph
import com.ftfiles.app.data.GraphViewModelFactory
import com.ftfiles.app.feature.archives.ArchiveScreen
import com.ftfiles.app.feature.browse.AndroidFoldersScreen
import com.ftfiles.app.feature.browse.AndroidPackagesScreen
import com.ftfiles.app.feature.categories.CategoryScreen
import com.ftfiles.app.feature.drives.DriveDetailsScreen
import com.ftfiles.app.feature.explorer.ExplorerScreen
import com.ftfiles.app.feature.legal.AboutScreen
import com.ftfiles.app.feature.legal.LegalTextScreen
import com.ftfiles.app.feature.legal.privacySections
import com.ftfiles.app.feature.legal.termsSections
import com.ftfiles.app.feature.systemcare.SystemCareScreen
import com.ftfiles.app.feature.home.HomeScreen
import com.ftfiles.app.feature.library.FavoritesScreen
import com.ftfiles.app.feature.library.RecentScreen
import com.ftfiles.app.feature.media.ImageGalleryScreen
import com.ftfiles.app.feature.media.ImageViewerScreen
import com.ftfiles.app.feature.media.PdfViewerScreen
import com.ftfiles.app.feature.media.VideoPlayerScreen
import com.ftfiles.app.feature.office.OfficeViewerScreen
import com.ftfiles.app.feature.onboarding.OnboardingScreen
import com.ftfiles.app.feature.onboarding.PermissionsScreen
import com.ftfiles.app.feature.plugins.PluginsScreen
import com.ftfiles.app.feature.search.SearchScreen
import com.ftfiles.app.feature.settings.SettingsScreen
import com.ftfiles.app.feature.tools.ImageWriterScreen
import com.ftfiles.app.feature.tools.InspectorScreen
import com.ftfiles.app.feature.tools.PartitionsScreen
import com.ftfiles.app.feature.tools.ToolsScreen
import com.ftfiles.app.feature.tools.UsbCenterScreen
import com.ftfiles.app.feature.vault.VaultScreen
import com.ftfiles.core.model.FileCategory
import com.ftfiles.core.model.OperationStatus
import com.ftfiles.core.model.Providers
import com.ftfiles.core.model.StorageAccessState
import com.ftfiles.app.data.FtDockBehaviour
import com.ftfiles.designsystem.components.FtCircleIconButton
import com.ftfiles.designsystem.components.FtCompressedPill
import com.ftfiles.designsystem.components.FtGlassDock
import com.ftfiles.designsystem.components.FtGlassSurface
import com.ftfiles.designsystem.components.FtMinimalDock
import com.ftfiles.designsystem.components.FtDockItem
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtRadii
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.designsystem.theme.FtTheme
import kotlinx.coroutines.launch

private fun enc(value: String): String = Uri.encode(value)

private fun selectedTabForRoute(route: String?): String = when {
    route == null -> "home"
    route.startsWith("home") -> "home"
    route.startsWith("androidFolders") || route.startsWith("androidPackages") || route.startsWith("browse") ||
        route.startsWith("explorer") || route.startsWith("drive") ||
        route.startsWith("category") || route.startsWith("recent") || route.startsWith("favorites") ||
        route.startsWith("search") || route.startsWith("permissions") -> "androidFolders"
    route.startsWith("tools") || route.startsWith("usbCenter") || route.startsWith("imageWriter") ||
        route.startsWith("partitions") || route.startsWith("archives") || route.startsWith("inspector") ||
        route.startsWith("systemCare") -> "tools"
    route.startsWith("vault") -> "vault"
    route.startsWith("settings") || route.startsWith("plugins") || route.startsWith("about") ||
        route.startsWith("privacy") || route.startsWith("terms") -> "settings"
    else -> "home"
}

private fun tabIconFor(tabId: String): androidx.compose.ui.graphics.vector.ImageVector = when (tabId) {
    "androidFolders" -> FtIcons.Folder
    "tools" -> FtIcons.Cpu
    "vault" -> FtIcons.Lock
    "settings" -> FtIcons.Sliders
    "android" -> FtIcons.Cpu
    else -> FtIcons.Home
}

private fun tabLabelFor(tabId: String): String = when (tabId) {
    "androidFolders" -> "Android folders"
    "tools" -> "Tools"
    "vault" -> "Shadow Vault"
    "settings" -> "Settings"
    else -> "Home"
}

@Composable
fun FtFilesRoot(graph: AppGraph) {
    val settings by graph.settingsRepository.settingsState.collectAsStateWithLifecycle()
    val currentSettings = settings

    if (currentSettings == null) {
        // Brief brand splash while DataStore warms up — no fake content.
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(FtIcons.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(FtSpacing.md))
                Text("FT-Files", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            }
        }
        return
    }

    FtTheme(
        mode = currentSettings.themeMode,
        accent = currentSettings.accent,
        customAccentHue = currentSettings.customAccentHue,
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            // Clear the status bar on every screen (edge-to-edge fix):
            // titles/headers previously touched the top system edge.
            Box(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                if (!currentSettings.onboardingCompleted) {
                    OnboardingScreen(graph = graph)
                } else {
                    MainShell(graph = graph)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainShell(graph: AppGraph) {
    val shellVm: ShellViewModel = viewModel(factory = GraphViewModelFactory(graph))
    val settings by shellVm.settings.collectAsStateWithLifecycle()
    val drives by shellVm.drives.collectAsStateWithLifecycle()
    val snapshot by shellVm.snapshot.collectAsStateWithLifecycle()
    val operations by graph.operationManager.operations.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val scheme = MaterialTheme.colorScheme

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { shellVm.refresh() }

    val dockItems = listOf(
        FtDockItem("home", "Home", FtIcons.Home),
        FtDockItem("androidFolders", "Android", FtIcons.Folder),
        FtDockItem("tools", "Tools", FtIcons.Cpu),
        FtDockItem("settings", "Settings", FtIcons.Sliders),
    )

    // Capsule dock behaviour state (compact screens only).
    var dockExpanded by remember { mutableStateOf(true) }
    var switcherOpen by remember { mutableStateOf(false) }
    val dockBehaviour = settings?.dockBehaviour ?: FtDockBehaviour.DOCK
    // Floating dock has no opaque/frosted backing plate; icons + hairline + shadow float above content.
    val dockSurfaceAlpha = 0f
    val dockStyle = when (settings?.dockStyle) {
        com.ftfiles.app.data.FtDockStyle.FROSTED -> com.ftfiles.designsystem.components.FtGlassStyle.FROSTED
        com.ftfiles.app.data.FtDockStyle.GLOW -> com.ftfiles.designsystem.components.FtGlassStyle.GLOW
        com.ftfiles.app.data.FtDockStyle.BUBBLE -> com.ftfiles.designsystem.components.FtGlassStyle.BUBBLE
        else -> com.ftfiles.designsystem.components.FtGlassStyle.GLASS
    }
    val dockScrollConnection = remember(dockBehaviour) {
        object : NestedScrollConnection {
            private var upwardAccum = 0f
            private var downwardAccum = 0f
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (dockBehaviour == FtDockBehaviour.CAPSULE) {
                    when {
                        available.y < -14f -> {
                            upwardAccum += -available.y
                            downwardAccum = 0f
                            if (upwardAccum > 42f) {
                                dockExpanded = false
                                upwardAccum = 0f
                            }
                        }
                        available.y > 14f -> {
                            downwardAccum += available.y
                            upwardAccum = 0f
                            if (downwardAccum > 42f) {
                                dockExpanded = true
                                downwardAccum = 0f
                            }
                        }
                    }
                }
                return Offset.Zero
            }
        }
    }
    LaunchedEffect(currentRoute) { dockExpanded = true }

    fun navigateTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.startDestinationId) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun navigateRoute(route: String) {
        navController.navigate(route) { launchSingleTop = true }
    }

    fun goExplorer(providerId: String, locator: String, title: String) {
        navigateRoute("explorer/${enc(providerId)}/${enc(locator)}?title=${enc(title)}")
    }
    fun goDriveDetails(driveId: String) = navigateRoute("drive/${enc(driveId)}")
    fun goCategory(category: FileCategory) = navigateRoute("category/${category.name}")
    fun goImage(locator: String, providerId: String, name: String) =
        navigateRoute("image/${enc(providerId)}/${enc(locator)}?name=${enc(name)}")
    fun goPdf(locator: String, providerId: String, name: String) =
        navigateRoute("pdf/${enc(providerId)}/${enc(locator)}?name=${enc(name)}")
    fun goVideo(locator: String, providerId: String, name: String) =
        navigateRoute("video/${enc(providerId)}/${enc(locator)}?name=${enc(name)}")
    fun goOffice(locator: String, providerId: String, name: String) =
        navigateRoute("office/${enc(providerId)}/${enc(locator)}?name=${enc(name)}")
    fun goAudio(locator: String, providerId: String, name: String) =
        navigateRoute("audio/${enc(providerId)}/${enc(locator)}?name=${enc(name)}")
    fun goSearch(providerId: String, locator: String, title: String) =
        navigateRoute("search?provider=${enc(providerId)}&locator=${enc(locator)}&title=${enc(title)}")

    fun handleSidebarDestination(destination: SidebarDestination) {
        scope.launch { drawerState.close() }
        when (destination) {
            SidebarDestination.Home -> navigateTab("home")
            SidebarDestination.Browse -> navigateTab("androidFolders")
            SidebarDestination.Tools -> navigateTab("tools")
            SidebarDestination.SystemCare -> navigateRoute("systemCare")
            SidebarDestination.Recent -> navigateRoute("recent")
            SidebarDestination.Favorites -> navigateRoute("favorites")
            is SidebarDestination.Category -> goCategory(destination.category)
            is SidebarDestination.DriveLocation -> {
                val drive = destination.drive
                if (drive.accessState == StorageAccessState.PERMISSION_REQUIRED && drive.providerId == Providers.FILE) {
                    goDriveDetails(drive.id)
                } else {
                    goExplorer(drive.providerId, drive.rootLocator, drive.label)
                }
            }
            SidebarDestination.UsbCenter -> navigateRoute("usbCenter")
            SidebarDestination.Partitions -> navigateRoute("partitions")
            SidebarDestination.ImageWriter -> navigateRoute("imageWriter")
            SidebarDestination.Inspector -> navigateRoute("inspector")
            SidebarDestination.Vault -> navigateTab("vault")
            SidebarDestination.Plugins -> navigateRoute("plugins")
            SidebarDestination.Settings -> navigateTab("settings")
        }
    }

    val transitionsEnabled = (settings?.pageTransitions ?: true) &&
        settings?.animationLevel != com.ftfiles.app.data.FtAnimationLevel.OFF
    val transitionStyle = settings?.transitionStyle ?: com.ftfiles.app.data.FtTransitionStyle.SLIDE
    val reducedMotion = settings?.animationLevel == com.ftfiles.app.data.FtAnimationLevel.REDUCED
    val enterMs = if (reducedMotion) 120 else 220
    val exitMs = if (reducedMotion) 100 else 180
    val springSpec = spring<Float>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMedium,
    )
    val navEnter: EnterTransition = if (!transitionsEnabled) {
        EnterTransition.None
    } else when (transitionStyle) {
        com.ftfiles.app.data.FtTransitionStyle.SLIDE ->
            fadeIn(tween(enterMs)) + slideInHorizontally(tween(enterMs + 40)) { it / 3 }
        com.ftfiles.app.data.FtTransitionStyle.FADE ->
            fadeIn(tween(enterMs))
        com.ftfiles.app.data.FtTransitionStyle.SCALE ->
            fadeIn(tween(enterMs)) + scaleIn(initialScale = 0.96f, animationSpec = tween(enterMs + 20))
        com.ftfiles.app.data.FtTransitionStyle.SPRING ->
            fadeIn(springSpec) + scaleIn(initialScale = 0.94f, animationSpec = springSpec)
    }
    val navExit: ExitTransition = if (!transitionsEnabled) {
        ExitTransition.None
    } else when (transitionStyle) {
        com.ftfiles.app.data.FtTransitionStyle.SLIDE ->
            fadeOut(tween(exitMs)) + slideOutHorizontally(tween(exitMs + 40)) { -it / 3 }
        com.ftfiles.app.data.FtTransitionStyle.FADE ->
            fadeOut(tween(exitMs))
        com.ftfiles.app.data.FtTransitionStyle.SCALE ->
            fadeOut(tween(exitMs)) + scaleOut(targetScale = 1.02f, animationSpec = tween(exitMs + 20))
        com.ftfiles.app.data.FtTransitionStyle.SPRING ->
            fadeOut(springSpec) + scaleOut(targetScale = 1.02f, animationSpec = springSpec)
    }

    @Composable
    fun NavGraph() {
        NavHost(
            navController = navController,
            startDestination = "home",
            enterTransition = { navEnter },
            exitTransition = { navExit },
            popEnterTransition = { navEnter },
            popExitTransition = { navExit },
        ) {
            composable("home") {
                HomeScreen(
                    graph = graph,
                    drives = drives,
                    snapshot = snapshot,
                    onClickDrive = { goDriveDetails(it.id) },
                    onOpenLocation = { providerId, locator, title -> goExplorer(providerId, locator, title) },
                    onOpenCategory = { goCategory(it) },
                    onOpenRecent = { navigateRoute("recent") },
                    onOpenFavorites = { navigateRoute("favorites") },
                    onOpenSearch = { goSearch("", "", "") },
                    onOpenPermissions = { navigateRoute("permissions") },
                    onOpenToolRoute = { route -> navigateRoute(route) },
                    onOpenImage = { locator, providerId, name -> goImage(locator, providerId, name) },
                    onOpenPdf = { locator, providerId, name -> goPdf(locator, providerId, name) },
                    onOpenVideo = { locator, providerId, name -> goVideo(locator, providerId, name) },
                    onOpenOffice = { locator, providerId, name -> goOffice(locator, providerId, name) },
                    onOpenAudio = { locator, providerId, name -> goAudio(locator, providerId, name) },
                    onOpenDrawer = if (drawerState.isClosed) {
                        { scope.launch { drawerState.open() } }
                    } else null,
                )
            }
            composable("androidFolders") {
                AndroidFoldersScreen(
                    drives = drives,
                    snapshot = snapshot,
                    onOpenLocation = { providerId, locator, title -> goExplorer(providerId, locator, title) },
                    onOpenDriveDetails = { goDriveDetails(it) },
                    onOpenPermissions = { navigateRoute("permissions") },
                    onOpenAndroidPackages = { kind -> navigateRoute("androidPackages/${enc(kind)}") },
                )
            }
            composable("androidPackages/{kind}") { entry ->
                val kind = entry.arguments?.getString("kind") ?: "data"
                AndroidPackagesScreen(
                    kind = kind,
                    onBack = { navController.popBackStack() },
                    onOpenLocation = { providerId, locator, title -> goExplorer(providerId, locator, title) },
                    onOpenPermissions = { navigateRoute("permissions") },
                )
            }
            composable("tools") {
                ToolsScreen(
                    graph = graph,
                    onOpenRoute = { route -> navigateRoute(route) },
                    onOpenVaultTab = { navigateTab("vault") },
                )
            }
            composable("vault") {
                VaultScreen(graph = graph)
            }
            composable("settings") {
                SettingsScreen(
                    graph = graph,
                    onOpenPermissions = { navigateRoute("permissions") },
                    onOpenPlugins = { navigateRoute("plugins") },
                    onOpenInspector = { navigateRoute("inspector") },
                    onOpenVaultTab = { navigateTab("vault") },
                    onOpenSystemCare = { navigateRoute("systemCare") },
                    onOpenAbout = { navigateRoute("about") },
                    onOpenPrivacy = { navigateRoute("privacy") },
                    onOpenTerms = { navigateRoute("terms") },
                )
            }
            composable(
                route = "explorer/{provider}/{locator}?title={title}",
            ) { entry ->
                val provider = entry.arguments?.getString("provider") ?: Providers.FILE
                val locator = entry.arguments?.getString("locator") ?: ""
                val title = entry.arguments?.getString("title")?.ifBlank { "Files" } ?: "Files"
                ExplorerScreen(
                    graph = graph,
                    providerId = provider,
                    locator = locator,
                    title = title,
                    drives = drives,
                    onBack = { navController.popBackStack() },
                    onOpenPermissions = { navigateRoute("permissions") },
                    onOpenSearchInFolder = { p, l, t -> goSearch(p, l, t) },
                    onOpenDriveDetails = { driveId -> goDriveDetails(driveId) },
                    onExtractArchive = { entryFile ->
                        navigateRoute(
                            "archives?locator=${enc(entryFile.locator)}&provider=${enc(entryFile.providerId)}&name=${enc(entryFile.name)}",
                        )
                    },
                    onOpenImage = { loc, prov, name -> goImage(loc, prov, name) },
                    onOpenPdf = { loc, prov, name -> goPdf(loc, prov, name) },
                    onOpenVideo = { loc, prov, name -> goVideo(loc, prov, name) },
                    onOpenOffice = { loc, prov, name -> goOffice(loc, prov, name) },
                    onOpenAudio = { loc, prov, name -> goAudio(loc, prov, name) },
                )
            }
            composable("drive/{driveId}") { entry ->
                val driveId = entry.arguments?.getString("driveId") ?: ""
                DriveDetailsScreen(
                    graph = graph,
                    drives = drives,
                    driveId = driveId,
                    onBack = { navController.popBackStack() },
                    onBrowse = { providerId, locator, title -> goExplorer(providerId, locator, title) },
                    onOpenPermissions = { navigateRoute("permissions") },
                    onOpenPartitions = { navigateRoute("partitions") },
                )
            }
            composable("category/{category}") { entry ->
                val category = runCatching {
                    FileCategory.valueOf(entry.arguments?.getString("category") ?: "OTHER")
                }.getOrDefault(FileCategory.OTHER)
                CategoryScreen(
                    graph = graph,
                    category = category,
                    onBack = { navController.popBackStack() },
                    onOpenImage = { loc, prov, name -> goImage(loc, prov, name) },
                    onOpenPdf = { loc, prov, name -> goPdf(loc, prov, name) },
                    onOpenVideo = { loc, prov, name -> goVideo(loc, prov, name) },
                    onOpenOffice = { loc, prov, name -> goOffice(loc, prov, name) },
                    onOpenAudio = { loc, prov, name -> goAudio(loc, prov, name) },
                    onOpenPermissions = { navigateRoute("permissions") },
                )
            }
            composable("recent") {
                RecentScreen(
                    graph = graph,
                    onBack = { navController.popBackStack() },
                    onOpenDirectory = { providerId, locator, title -> goExplorer(providerId, locator, title) },
                    onOpenImage = { loc, prov, name -> goImage(loc, prov, name) },
                    onOpenPdf = { loc, prov, name -> goPdf(loc, prov, name) },
                    onOpenVideo = { loc, prov, name -> goVideo(loc, prov, name) },
                    onOpenOffice = { loc, prov, name -> goOffice(loc, prov, name) },
                    onOpenAudio = { loc, prov, name -> goAudio(loc, prov, name) },
                )
            }
            composable("favorites") {
                FavoritesScreen(
                    graph = graph,
                    onBack = { navController.popBackStack() },
                    onOpenDirectory = { providerId, locator, title -> goExplorer(providerId, locator, title) },
                    onOpenImage = { loc, prov, name -> goImage(loc, prov, name) },
                    onOpenPdf = { loc, prov, name -> goPdf(loc, prov, name) },
                    onOpenVideo = { loc, prov, name -> goVideo(loc, prov, name) },
                    onOpenOffice = { loc, prov, name -> goOffice(loc, prov, name) },
                    onOpenAudio = { loc, prov, name -> goAudio(loc, prov, name) },
                )
            }
            composable("search?provider={provider}&locator={locator}&title={title}") { entry ->
                SearchScreen(
                    graph = graph,
                    drives = drives,
                    snapshot = snapshot,
                    providerIdArg = entry.arguments?.getString("provider") ?: "",
                    locatorArg = entry.arguments?.getString("locator") ?: "",
                    titleArg = entry.arguments?.getString("title") ?: "",
                    onBack = { navController.popBackStack() },
                    onOpenDirectory = { providerId, locator, title -> goExplorer(providerId, locator, title) },
                    onOpenImage = { loc, prov, name -> goImage(loc, prov, name) },
                    onOpenPdf = { loc, prov, name -> goPdf(loc, prov, name) },
                    onOpenVideo = { loc, prov, name -> goVideo(loc, prov, name) },
                    onOpenOffice = { loc, prov, name -> goOffice(loc, prov, name) },
                    onOpenAudio = { loc, prov, name -> goAudio(loc, prov, name) },
                    onOpenPermissions = { navigateRoute("permissions") },
                )
            }
            composable("image/{provider}/{locator}?name={name}") { entry ->
                ImageGalleryScreen(
                    graph = graph,
                    locator = entry.arguments?.getString("locator") ?: "",
                    providerId = entry.arguments?.getString("provider") ?: Providers.FILE,
                    name = entry.arguments?.getString("name") ?: "Image",
                    onBack = { navController.popBackStack() },
                )
            }
            composable("pdf/{provider}/{locator}?name={name}") { entry ->
                PdfViewerScreen(
                    graph = graph,
                    locator = entry.arguments?.getString("locator") ?: "",
                    providerId = entry.arguments?.getString("provider") ?: Providers.FILE,
                    name = entry.arguments?.getString("name") ?: "Document",
                    onBack = { navController.popBackStack() },
                )
            }
            composable("office/{provider}/{locator}?name={name}") { entry ->
                OfficeViewerScreen(
                    graph = graph,
                    locator = entry.arguments?.getString("locator") ?: "",
                    providerId = entry.arguments?.getString("provider") ?: Providers.FILE,
                    name = entry.arguments?.getString("name") ?: "Document",
                    onBack = { navController.popBackStack() },
                )
            }
            composable("audio/{provider}/{locator}?name={name}") { entry ->
                com.ftfiles.app.feature.media.AudioPlayerScreen(
                    graph = graph,
                    locator = entry.arguments?.getString("locator") ?: "",
                    providerId = entry.arguments?.getString("provider") ?: Providers.FILE,
                    name = entry.arguments?.getString("name") ?: "Audio",
                    onBack = { navController.popBackStack() },
                )
            }
            composable("video/{provider}/{locator}?name={name}") { entry ->
                VideoPlayerScreen(
                    graph = graph,
                    locator = entry.arguments?.getString("locator") ?: "",
                    providerId = entry.arguments?.getString("provider") ?: Providers.FILE,
                    name = entry.arguments?.getString("name") ?: "Video",
                    onBack = { navController.popBackStack() },
                )
            }
            composable("usbCenter") {
                UsbCenterScreen(graph = graph, onBack = { navController.popBackStack() })
            }
            composable("inspector") {
                InspectorScreen(graph = graph, drives = drives, snapshot = snapshot, onBack = { navController.popBackStack() })
            }
            composable("partitions") {
                PartitionsScreen(graph = graph, drives = drives, onBack = { navController.popBackStack() })
            }
            composable("imageWriter") {
                ImageWriterScreen(graph = graph, onBack = { navController.popBackStack() })
            }
            composable("archives?locator={locator}&provider={provider}&name={name}") { entry ->
                ArchiveScreen(
                    graph = graph,
                    locatorArg = entry.arguments?.getString("locator") ?: "",
                    providerIdArg = entry.arguments?.getString("provider") ?: "",
                    nameArg = entry.arguments?.getString("name") ?: "",
                    onBack = { navController.popBackStack() },
                )
            }
            composable("plugins") {
                PluginsScreen(graph = graph, onBack = { navController.popBackStack() })
            }
            composable("permissions") {
                PermissionsScreen(graph = graph, onBack = { navController.popBackStack() })
            }
            composable("systemCare") {
                SystemCareScreen(graph = graph, onBack = { navController.popBackStack() })
            }
            composable("about") {
                AboutScreen(
                    onBack = { navController.popBackStack() },
                    onOpenPrivacy = { navigateRoute("privacy") },
                    onOpenTerms = { navigateRoute("terms") },
                )
            }
            composable("privacy") {
                LegalTextScreen(
                    title = "Privacy Policy",
                    subtitle = "How FT-Files handles your data",
                    sections = privacySections(),
                    onBack = { navController.popBackStack() },
                )
            }
            composable("terms") {
                LegalTextScreen(
                    title = "Terms & Conditions",
                    subtitle = "Rules for using FT-Files",
                    sections = termsSections(),
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val wide = maxWidth >= 700.dp
        if (wide) {
            Row(modifier = Modifier.fillMaxSize()) {
                FtSidebar(
                    drives = drives,
                    currentRoute = currentRoute,
                    onNavigate = ::handleSidebarDestination,
                    modifier = Modifier.width(276.dp),
                    advancedVisible = settings?.advancedToolsVisible ?: false,
                )
                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavGraph()
                    OperationIndicator(
                        graph = graph,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(FtSpacing.md),
                        wide = true,
                    )
                }
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                gesturesEnabled = true,
                drawerContent = {
                    FtSidebar(
                        drives = drives,
                        currentRoute = currentRoute,
                        onNavigate = ::handleSidebarDestination,
                        modifier = Modifier.width(300.dp),
                        advancedVisible = settings?.advancedToolsVisible ?: false,
                    )
                },
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = 98.dp)
                            .nestedScroll(dockScrollConnection)
                            
                    ) {
                        NavGraph()
                    }
                    OperationIndicator(
                        graph = graph,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 104.dp, start = FtSpacing.md, end = FtSpacing.md),
                        wide = false,
                    )
                    Box(
                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(horizontal = FtSpacing.md, vertical = FtSpacing.sm),
                        contentAlignment = Alignment.Center,
                    ) {
                        val selectedTab = selectedTabForRoute(currentRoute)
                        when (dockBehaviour) {
                            FtDockBehaviour.MINIMAL -> {
                                FtMinimalDock(
                                    currentIcon = tabIconFor(selectedTab),
                                    currentLabel = tabLabelFor(selectedTab),
                                    onCurrentClick = { switcherOpen = true },
                                    onOpenSettings = { navigateTab("settings") },
                                    fullEffects = settings?.fullEffects ?: true,
                                    surfaceAlpha = dockSurfaceAlpha,
                                    style = dockStyle,
                                )
                            }
                            FtDockBehaviour.CAPSULE -> {
                                if (settings?.animationLevel == com.ftfiles.app.data.FtAnimationLevel.OFF) {
                                    if (dockExpanded) {
                                        FtGlassDock(
                                            items = dockItems,
                                            selectedId = selectedTab,
                                            onSelect = { item -> navigateTab(item.id) },
                                            showLabels = false,
                                            fullEffects = settings?.fullEffects ?: true,
                                            hapticsEnabled = settings?.haptics ?: true,
                                            surfaceAlpha = dockSurfaceAlpha,
                                            style = dockStyle,
                                        )
                                    } else {
                                        FtCompressedPill(
                                            currentIcon = tabIconFor(selectedTab),
                                            currentLabel = tabLabelFor(selectedTab),
                                            onExpand = { dockExpanded = true },
                                            onOpenSettings = { navigateTab("settings") },
                                            fullEffects = settings?.fullEffects ?: true,
                                            surfaceAlpha = dockSurfaceAlpha,
                                            style = dockStyle,
                                        )
                                    }
                                } else AnimatedContent(
                                    targetState = dockExpanded,
                                    transitionSpec = {
                                        if (transitionsEnabled) navEnter togetherWith navExit
                                        else EnterTransition.None togetherWith ExitTransition.None
                                    },
                                    label = "capsuleDock",
                                ) { expanded ->
                                    if (expanded) {
                                        FtGlassDock(
                                            items = dockItems,
                                            selectedId = selectedTab,
                                            onSelect = { item -> navigateTab(item.id) },
                                            showLabels = false,
                                            fullEffects = settings?.fullEffects ?: true,
                                            hapticsEnabled = settings?.haptics ?: true,
                                            surfaceAlpha = dockSurfaceAlpha,
                                            style = dockStyle,
                                        )
                                    } else {
                                        FtCompressedPill(
                                            currentIcon = tabIconFor(selectedTab),
                                            currentLabel = tabLabelFor(selectedTab),
                                            onExpand = { dockExpanded = true },
                                            onOpenSettings = { navigateTab("settings") },
                                            fullEffects = settings?.fullEffects ?: true,
                                            surfaceAlpha = dockSurfaceAlpha,
                                            style = dockStyle,
                                        )
                                    }
                                }
                            }
                            FtDockBehaviour.DOCK -> {
                                FtGlassDock(
                                    items = dockItems,
                                    selectedId = selectedTab,
                                    onSelect = { item -> navigateTab(item.id) },
                                    showLabels = false,
                                    fullEffects = settings?.fullEffects ?: true,
                                    hapticsEnabled = settings?.haptics ?: true,
                                    surfaceAlpha = dockSurfaceAlpha,
                                    style = dockStyle,
                                )
                            }
                        }
                    }
                }
            }
        }
        @Suppress("UNUSED_EXPRESSION")
        scheme
        @Suppress("UNUSED_EXPRESSION")
        operations
    }

    if (switcherOpen) {
        val sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { switcherOpen = false }, sheetState = sheetState) {
            Column(modifier = Modifier.padding(horizontal = FtSpacing.lg, vertical = FtSpacing.sm)) {
                Text("Go to page", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(FtSpacing.md))
                val destinations = listOf(
                    Triple(FtIcons.Home, "Home", "home"),
                    Triple(FtIcons.Folder, "Android folders", "androidFolders"),
                    Triple(FtIcons.Cpu, "Tools", "tools"),
                    Triple(FtIcons.Lock, "Shadow Vault", "vault"),
                    Triple(FtIcons.Grid, "Plugins & icons", "plugins"),
                    Triple(FtIcons.Sliders, "Settings", "settings"),
                )
                destinations.forEach { (icon, label, route) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(FtRadii.control))
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = FtSpacing.sm, vertical = FtSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FtCircleIconButton(
                            icon = icon,
                            contentDescription = label,
                            onClick = {
                                switcherOpen = false
                                if (route == "plugins") navigateRoute(route) else navigateTab(route)
                            },
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        )
                        Spacer(Modifier.width(FtSpacing.md))
                        Text(
                            label,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        if (selectedTabForRoute(currentRoute) == route ||
                            (route == "vault" && currentRoute?.startsWith("vault") == true)
                        ) {
                            Icon(FtIcons.Check, contentDescription = "Current page", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                        }
                    }
                }
                Spacer(Modifier.height(FtSpacing.xl))
            }
        }
    }
}

@Composable
private fun OperationIndicator(graph: AppGraph, modifier: Modifier = Modifier, wide: Boolean) {
    val operations by graph.operationManager.operations.collectAsStateWithLifecycle()
    val active = operations.firstOrNull {
        it.status == OperationStatus.RUNNING || it.status == OperationStatus.PENDING ||
            it.status == OperationStatus.FAILED || it.status == OperationStatus.CANCELLED
    } ?: operations.firstOrNull { it.status == OperationStatus.COMPLETED }
    val operation = active ?: return

    val scheme = MaterialTheme.colorScheme
    FtGlassSurface(
        modifier = modifier.then(if (wide) Modifier.width(340.dp) else Modifier.fillMaxWidth()),
        shape = RoundedCornerShape(FtRadii.hero),
        fullEffects = true,
    ) {
        Column(modifier = Modifier.padding(FtSpacing.md)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                when (operation.status) {
                    OperationStatus.RUNNING, OperationStatus.PENDING -> CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = scheme.primary,
                        strokeWidth = 2.dp,
                    )
                    OperationStatus.COMPLETED -> Icon(FtIcons.Check, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(20.dp))
                    OperationStatus.FAILED -> Icon(FtIcons.Warning, contentDescription = null, tint = scheme.error, modifier = Modifier.size(20.dp))
                    OperationStatus.CANCELLED -> Icon(FtIcons.Close, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(FtSpacing.sm))
                Column(modifier = Modifier.weight(1f)) {
                    Text(operation.title, style = MaterialTheme.typography.labelLarge, color = scheme.onSurface, maxLines = 1)
                    Text(
                        text = when (operation.status) {
                            OperationStatus.RUNNING -> operation.progress?.let { "${(it * 100).toInt()}%" } ?: "Working…"
                            OperationStatus.COMPLETED -> "Completed"
                            OperationStatus.FAILED -> operation.errorMessage ?: "Failed"
                            OperationStatus.CANCELLED -> "Cancelled"
                            OperationStatus.PENDING -> "Queued"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (operation.status == OperationStatus.FAILED) scheme.error else scheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                if (operation.status == OperationStatus.RUNNING || operation.status == OperationStatus.PENDING) {
                    FtCircleIconButton(
                        icon = FtIcons.Close,
                        contentDescription = "Cancel operation",
                        onClick = { graph.operationManager.cancel(operation.id) },
                        containerColor = Color.Transparent,
                    )
                } else {
                    FtCircleIconButton(
                        icon = FtIcons.Close,
                        contentDescription = "Dismiss",
                        onClick = { graph.operationManager.dismiss(operation.id) },
                        containerColor = Color.Transparent,
                    )
                }
            }
            if (operation.status == OperationStatus.RUNNING) {
                Spacer(Modifier.height(FtSpacing.xs))
                val progress = operation.progress
                if (progress != null) {
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(4.dp),
                        color = scheme.primary,
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(4.dp), color = scheme.primary)
                }
            }
        }
    }
}
