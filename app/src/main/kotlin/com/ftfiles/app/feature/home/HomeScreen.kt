package com.ftfiles.app.feature.home

import android.os.Environment
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ftfiles.app.data.AppGraph
import com.ftfiles.app.data.GraphViewModelFactory
import com.ftfiles.app.ui.common.DriveUsageBar
import com.ftfiles.app.ui.common.categoryFloat
import com.ftfiles.app.ui.common.EntryOpener
import com.ftfiles.app.ui.common.FileListRow
import com.ftfiles.app.ui.common.categoryColor
import com.ftfiles.app.ui.common.categoryIcon
import com.ftfiles.app.ui.common.rememberFileThumbnail
import com.ftfiles.core.model.DriveInfo
import com.ftfiles.core.model.FileCategory
import com.ftfiles.core.model.FileEntry
import com.ftfiles.core.model.Providers
import com.ftfiles.core.model.SizeFormat
import com.ftfiles.core.model.StorageAccessState
import com.ftfiles.core.model.StorageKind
import com.ftfiles.designsystem.components.FtCard
import com.ftfiles.designsystem.components.FtCircleIconButton
import com.ftfiles.designsystem.components.FtLetterBadge
import com.ftfiles.designsystem.components.FtSectionHeader
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtRadii
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.storage.AccessSnapshot
import kotlinx.coroutines.launch

@Suppress("DEPRECATION")
private fun publicDirPath(type: String): String =
    Environment.getExternalStoragePublicDirectory(type).absolutePath

fun driveKindLabel(kind: StorageKind): String = when (kind) {
    StorageKind.INTERNAL -> "Internal storage"
    StorageKind.EXTERNAL_VOLUME -> "External volume"
    StorageKind.USB -> "USB storage"
    StorageKind.SD_CARD -> "SD card"
    StorageKind.SAF_TREE -> "Selected folder"
    StorageKind.APP_PRIVATE -> "FT-Files private storage"
    StorageKind.NETWORK -> "Network storage"
}

@Composable
fun HomeScreen(
    graph: AppGraph,
    drives: List<DriveInfo>,
    snapshot: AccessSnapshot?,
    onClickDrive: (DriveInfo) -> Unit,
    onOpenLocation: (providerId: String, locator: String, title: String) -> Unit,
    onOpenCategory: (FileCategory) -> Unit,
    onOpenRecent: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenToolRoute: (String) -> Unit,
    onOpenVaultTab: () -> Unit,
    onOpenImage: (locator: String, providerId: String, name: String) -> Unit,
    onOpenPdf: (locator: String, providerId: String, name: String) -> Unit,
    onOpenVideo: (locator: String, providerId: String, name: String) -> Unit,
    onOpenOffice: (locator: String, providerId: String, name: String) -> Unit,
    onOpenDrawer: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val homeVm: HomeViewModel = viewModel(factory = GraphViewModelFactory(graph))
    val history by homeVm.history.collectAsStateWithLifecycle()
    val settingsState by graph.settingsRepository.settingsState.collectAsStateWithLifecycle()
    val animateCategoryIcons = (settingsState?.fullEffects ?: true) &&
        settingsState?.animationLevel == com.ftfiles.app.data.FtAnimationLevel.FULL
    val advancedVisible = settingsState?.advancedToolsVisible ?: false
    val counts by homeVm.counts.collectAsStateWithLifecycle()
    LaunchedEffect(snapshot) { homeVm.refreshCounts(snapshot) }

    fun openEntry(entry: FileEntry) {
        EntryOpener.open(
            context = context,
            entry = entry,
            rootLocator = null,
            onError = { errorMessage = it },
            onRecord = { scope.launch { graph.historyRepository.recordOpen(it) } },
            onOpenImage = { onOpenImage(it.locator, it.providerId, it.name) },
            onOpenPdf = { onOpenPdf(it.locator, it.providerId, it.name) },
            onOpenVideo = { onOpenVideo(it.locator, it.providerId, it.name) },
            onOpenOffice = { onOpenOffice(it.locator, it.providerId, it.name) },
        )
    }

    val scheme = MaterialTheme.colorScheme
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val primaryDrive = drives.firstOrNull { it.kind == StorageKind.INTERNAL } ?: drives.firstOrNull()
    val needsPermission = snapshot != null && !snapshot.canBrowseInternalFiles && !snapshot.hasMediaAccess

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = FtSpacing.md, end = FtSpacing.md, top = FtSpacing.sm, bottom = 128.dp),
        verticalArrangement = Arrangement.spacedBy(FtSpacing.lg),
    ) {
        item {
            // Header
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onOpenDrawer != null) {
                    FtCircleIconButton(icon = FtIcons.Menu, contentDescription = "Open navigation", onClick = onOpenDrawer)
                    Spacer(Modifier.width(FtSpacing.xs))
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(scheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(FtIcons.Folder, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.width(FtSpacing.sm))
                Column(modifier = Modifier.weight(1f)) {
                    Text("FT-Files", style = MaterialTheme.typography.titleLarge, color = scheme.onBackground)
                    Text("Storage & Files", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
                FtCircleIconButton(icon = FtIcons.Search, contentDescription = "Search files", onClick = onOpenSearch)
                Spacer(Modifier.width(FtSpacing.xs))
                FtCircleIconButton(icon = FtIcons.Sliders, contentDescription = "Settings", onClick = onOpenSettings)
            }
            Spacer(Modifier.height(FtSpacing.lg))
            Text("Storage & Files", style = MaterialTheme.typography.headlineLarge, color = scheme.onBackground)
            Spacer(Modifier.height(FtSpacing.xxs))
            Text(
                text = if (drives.isEmpty()) "Detecting storage locations on this device…"
                else "${drives.size} storage location${if (drives.size == 1) "" else "s"} detected on this device.",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
        }

        if (needsPermission) {
            item {
                FtCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(FtIcons.Warning, contentDescription = null, tint = scheme.error, modifier = Modifier.size(26.dp))
                        Spacer(Modifier.width(FtSpacing.md))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Storage access needed", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                            Text(
                                "FT-Files can show this device's storage summary, but browsing files needs your permission. You can grant all-files access or choose one folder.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(FtSpacing.sm))
                    Button(onClick = onOpenPermissions, modifier = Modifier.fillMaxWidth()) {
                        Text("Review storage access")
                    }
                }
            }
        }

        if (primaryDrive != null) {
            item {
                PrimaryStorageCard(drive = primaryDrive, onClick = { onClickDrive(primaryDrive) })
            }
        }

        item {
            FtSectionHeader(title = "Connected Drives")
            Spacer(Modifier.height(FtSpacing.sm))
            if (drives.isEmpty()) {
                Text("No storage locations reported by Android yet.", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(FtSpacing.sm)) {
                    items(drives, key = { it.id }) { drive ->
                        DriveMiniCard(drive = drive, onClick = { onClickDrive(drive) })
                    }
                }
            }
        }

        item {
            FtSectionHeader(title = "Quick Access")
            Spacer(Modifier.height(FtSpacing.sm))
            Column(verticalArrangement = Arrangement.spacedBy(FtSpacing.sm)) {
                Row(horizontalArrangement = Arrangement.spacedBy(FtSpacing.sm)) {
                    QuickAccessTile(
                        modifier = Modifier.weight(1f),
                        icon = FtIcons.Clock,
                        tint = Color(0xFF7C5CD6),
                        title = "Recent",
                        subtitle = if (history.loaded) "${history.recent.size} opened" else "…",
                        onClick = onOpenRecent,
                    )
                    QuickAccessTile(
                        modifier = Modifier.weight(1f),
                        icon = FtIcons.Star,
                        tint = Color(0xFFE8B93A),
                        title = "Favorites",
                        subtitle = if (history.loaded) "${history.favorites.size} saved" else "…",
                        onClick = onOpenFavorites,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(FtSpacing.sm)) {
                    QuickAccessTile(
                        modifier = Modifier.weight(1f),
                        icon = FtIcons.Download,
                        tint = Color(0xFF2F6FED),
                        title = "Downloads",
                        subtitle = "Download folder",
                        onClick = {
                            onOpenLocation(
                                Providers.FILE,
                                publicDirPath(Environment.DIRECTORY_DOWNLOADS),
                                "Downloads",
                            )
                        },
                    )
                    QuickAccessTile(
                        modifier = Modifier.weight(1f),
                        icon = FtIcons.Document,
                        tint = Color(0xFF2E7D52),
                        title = "Documents",
                        subtitle = "Documents folder",
                        onClick = {
                            onOpenLocation(
                                Providers.FILE,
                                publicDirPath(Environment.DIRECTORY_DOCUMENTS),
                                "Documents",
                            )
                        },
                    )
                }
            }
        }

        item {
            FtSectionHeader(title = "Categories")
            Spacer(Modifier.height(FtSpacing.sm))
            val categoryCols = if (screenWidthDp >= 840) 4 else 3
            val allCategories = listOf(
                FileCategory.IMAGES, FileCategory.VIDEOS, FileCategory.AUDIO,
                FileCategory.DOCUMENTS, FileCategory.ARCHIVES, FileCategory.APK,
                FileCategory.OTHER,
            )
            Column(verticalArrangement = Arrangement.spacedBy(FtSpacing.sm)) {
                allCategories.chunked(categoryCols).forEach { rowCategories ->
                    Row(horizontalArrangement = Arrangement.spacedBy(FtSpacing.sm)) {
                        rowCategories.forEach { category ->
                            if (category == FileCategory.OTHER) {
                                CategoryTile(
                                    modifier = Modifier.weight(1f),
                                    category = category,
                                    subtitle = "Browse everything",
                                    animateIcons = animateCategoryIcons,
                                    onClick = {
                                        val drive = primaryDrive
                                        if (drive != null && drive.accessState != StorageAccessState.PERMISSION_REQUIRED) {
                                            onOpenLocation(drive.providerId, drive.rootLocator, drive.label)
                                        } else {
                                            onOpenPermissions()
                                        }
                                    },
                                )
                            } else {
                                val count = counts[category]
                                CategoryTile(
                                    modifier = Modifier.weight(1f),
                                    category = category,
                                    animateIcons = animateCategoryIcons,
                                    subtitle = when (count) {
                                        null -> "—"
                                        1L -> "1 file"
                                        else -> "$count files"
                                    },
                                    onClick = { onOpenCategory(category) },
                                )
                            }
                        }
                        repeat(categoryCols - rowCategories.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        item {
            FtSectionHeader(
                title = "Recent Files",
                actionLabel = if (history.recent.isEmpty()) null else "See all",
                onAction = if (history.recent.isEmpty()) null else onOpenRecent,
            )
            Spacer(Modifier.height(FtSpacing.sm))
            if (!history.loaded) {
                Text("Loading your recent files…", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            } else if (history.recent.isEmpty()) {
                FtCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(FtRadii.control)).background(scheme.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(FtIcons.Clock, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
                        }
                        Spacer(Modifier.width(FtSpacing.md))
                        Column {
                            Text("No recent files yet", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                            Text(
                                "Files you open in FT-Files will appear here. Nothing is listed until you open it.",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                FtCard(contentPadding = FtSpacing.xs) {
                    Column {
                        history.recent.take(5).forEachIndexed { index, entry ->
                            val fileEntry = FileEntry(
                                name = entry.name,
                                locator = entry.locator,
                                isDirectory = entry.isDirectory,
                                providerId = entry.providerId,
                                sizeBytes = entry.sizeBytes,
                                mimeType = entry.mimeType,
                            )
                            val thumbnail by rememberFileThumbnail(context, fileEntry)
                            FileListRow(
                                entry = fileEntry,
                                thumbnail = thumbnail,
                                onClick = { openEntry(fileEntry) },
                            )
                            if (index < minOf(4, history.recent.lastIndex)) {
                                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f), modifier = Modifier.padding(start = 68.dp))
                            }
                        }
                    }
                }
            }
        }

        item {
            FtSectionHeader(title = "Storage Tools")
            Spacer(Modifier.height(FtSpacing.sm))
            Column(verticalArrangement = Arrangement.spacedBy(FtSpacing.sm)) {
                Row(horizontalArrangement = Arrangement.spacedBy(FtSpacing.sm)) {
                    if (advancedVisible) {
                        ToolTile(
                            modifier = Modifier.weight(1f),
                            icon = FtIcons.Usb,
                            title = "USB Center",
                            subtitle = "OTG devices & tools",
                            onClick = { onOpenToolRoute("usbCenter") },
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    if (advancedVisible) {
                        ToolTile(
                            modifier = Modifier.weight(1f),
                            icon = FtIcons.Disc,
                            title = "Image Writer",
                            subtitle = "Bootable USB images",
                            onClick = { onOpenToolRoute("imageWriter") },
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(FtSpacing.sm)) {
                    if (advancedVisible) {
                        ToolTile(
                            modifier = Modifier.weight(1f),
                            icon = FtIcons.Partition,
                            title = "Partitions",
                            subtitle = "GPT / MBR inspector",
                            onClick = { onOpenToolRoute("partitions") },
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    ToolTile(
                        modifier = Modifier.weight(1f),
                        icon = FtIcons.Archive,
                        title = "Archives",
                        subtitle = "Browse & extract ZIP",
                        onClick = { onOpenToolRoute("archives") },
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(FtSpacing.sm)) {
                    if (advancedVisible) {
                        ToolTile(
                            modifier = Modifier.weight(1f),
                            icon = FtIcons.Cpu,
                            title = "Storage Inspector",
                            subtitle = "Device diagnostics",
                            onClick = { onOpenToolRoute("inspector") },
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    ToolTile(
                        modifier = Modifier.weight(1f),
                        icon = FtIcons.Shield,
                        title = "Shadow Vault",
                        subtitle = "Encrypted storage",
                        onClick = onOpenVaultTab,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(FtSpacing.sm)) {
                    ToolTile(
                        modifier = Modifier.weight(1f),
                        icon = FtIcons.Refresh,
                        title = "Device Care",
                        subtitle = "Cache · RAM · CPU",
                        onClick = { onOpenToolRoute("systemCare") },
                    )
                    if (advancedVisible) {
                        ToolTile(
                            modifier = Modifier.weight(1f),
                            icon = FtIcons.Grid,
                            title = "Plugins",
                            subtitle = "Packs & extensions",
                            onClick = { onOpenToolRoute("plugins") },
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
            Spacer(Modifier.height(FtSpacing.md))
            Text(
                "FT-Files only shows volumes and files that Android reports to this app on your device.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (errorMessage != null) {
        AlertDialog(
            onDismissRequest = { errorMessage = null },
            title = { Text("Could not open file") },
            text = { Text(errorMessage ?: "") },
            confirmButton = {
                TextButton(onClick = { errorMessage = null }) { Text("OK") }
            },
        )
    }
}

@Composable
private fun PrimaryStorageCard(drive: DriveInfo, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val total = drive.totalBytes
    val used = drive.usedBytes
    val fraction = if (total != null && total > 0 && used != null) (used.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
    FtCard(onClick = onClick, cornerRadius = FtRadii.hero, contentPadding = FtSpacing.xl) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(FtRadii.control)).background(scheme.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(FtIcons.Drive, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(26.dp))
                }
                Spacer(Modifier.width(FtSpacing.md))
                Column(modifier = Modifier.weight(1f)) {
                    Text(drive.label, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${drive.letterLabel} · ${driveKindLabel(drive.kind)}", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
                AccessChip(drive.accessState)
            }
            Spacer(Modifier.height(FtSpacing.md))
            Box(
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(percent = 50)).background(scheme.surfaceVariant),
            ) {
                if (fraction > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(8.dp)
                            .clip(RoundedCornerShape(percent = 50))
                            .background(Brush.horizontalGradient(listOf(scheme.primary, scheme.primary.copy(alpha = 0.72f)))),
                    )
                }
            }
            Spacer(Modifier.height(FtSpacing.sm))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (total != null && used != null) {
                    Text(
                        "${SizeFormat.format(used)} used",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "  of ${SizeFormat.format(total)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.weight(1f))
                    Text("${SizeFormat.format(drive.freeBytes)} free", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                } else {
                    Text("Capacity is not reported by Android for this volume.", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
            }
            if (drive.filesystem != null) {
                Spacer(Modifier.height(FtSpacing.xxs))
                Text("Filesystem: ${drive.filesystem}", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun AccessChip(state: StorageAccessState) {
    val scheme = MaterialTheme.colorScheme
    val (label, color) = when (state) {
        StorageAccessState.READ_WRITE -> "Read/write" to Color(0xFF2E7D52)
        StorageAccessState.READ_ONLY -> "Read-only" to Color(0xFFB4690E)
        StorageAccessState.PERMISSION_REQUIRED -> "Permission needed" to scheme.error
        StorageAccessState.UNAVAILABLE -> "Unavailable" to scheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(color.copy(alpha = 0.13f))
            .padding(horizontal = FtSpacing.sm, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(7.dp).clip(RoundedCornerShape(percent = 50)).background(color))
        Spacer(Modifier.width(FtSpacing.xxs))
        Text(label, style = MaterialTheme.typography.labelMedium, color = color)
    }
}

@Composable
private fun DriveMiniCard(drive: DriveInfo, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    FtCard(modifier = Modifier.width(176.dp), onClick = onClick, contentPadding = FtSpacing.md) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(38.dp).clip(RoundedCornerShape(FtRadii.small)).background(scheme.primary.copy(alpha = 0.13f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(FtIcons.Drive, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(21.dp))
                }
                Spacer(Modifier.weight(1f))
                FtLetterBadge(letter = drive.letterLabel)
            }
            Spacer(Modifier.height(FtSpacing.sm))
            Text(drive.label, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(
                text = when {
                    drive.freeBytes != null && drive.totalBytes != null -> "${SizeFormat.format(drive.freeBytes)} free of ${SizeFormat.format(drive.totalBytes)}"
                    drive.filesystem != null -> drive.filesystem!!
                    drive.accessState == StorageAccessState.PERMISSION_REQUIRED -> "Permission needed"
                    else -> driveKindLabel(drive.kind)
                },
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(FtSpacing.xs))
            DriveUsageBar(drive = drive, barHeight = 5.dp, showLabels = true)
        }
    }
}

@Composable
private fun QuickAccessTile(
    modifier: Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    FtCard(modifier = modifier, onClick = onClick, contentPadding = FtSpacing.md) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(42.dp).clip(RoundedCornerShape(FtRadii.control)).background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(FtSpacing.sm))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun CategoryTile(
    modifier: Modifier,
    category: FileCategory,
    subtitle: String,
    onClick: () -> Unit,
    animateIcons: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val tint = categoryColor(category)
    var visible by remember(category) { mutableStateOf(false) }
    LaunchedEffect(category) { visible = true }
    val entrance by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = androidx.compose.animation.core.tween(
            durationMillis = 420,
            delayMillis = category.ordinal * 70,
            easing = androidx.compose.animation.core.FastOutSlowInEasing,
        ),
        label = "categoryEntrance",
    )
    val risePx = with(androidx.compose.ui.platform.LocalDensity.current) { 14.dp.toPx() }
    Box(
        modifier = modifier.graphicsLayer {
            alpha = entrance
            translationY = (1f - entrance) * risePx
        },
    ) {
        FtCard(modifier = Modifier.fillMaxSize(), onClick = onClick, contentPadding = FtSpacing.md) {
            Column {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .categoryFloat(enabled = animateIcons, phase = category.ordinal)
                        .clip(RoundedCornerShape(FtRadii.small))
                        .background(tint.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(categoryIcon(category), contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
                }
                Spacer(Modifier.height(FtSpacing.sm))
                Text(category.title, style = MaterialTheme.typography.labelLarge, color = scheme.onSurface, maxLines = 1)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

@Composable
private fun ToolTile(
    modifier: Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    FtCard(modifier = modifier, onClick = onClick, contentPadding = FtSpacing.md) {
        Column {
            Box(
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(FtRadii.control)).background(scheme.primary.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.height(FtSpacing.sm))
            Text(title, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
