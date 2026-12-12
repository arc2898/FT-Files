package com.ftfiles.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ftfiles.core.model.DriveInfo
import com.ftfiles.core.model.SizeFormat
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtRadii
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.desktop.storage.RawDisk
import com.ftfiles.desktop.ui.common.chooseDirectory
import com.ftfiles.desktop.ui.common.glassSurface

/**
 * Finder-inspired sidebar: quiet grouping, one accent, compact rows.
 * Favorites are real places, Locations are real Windows drives.
 */
@Composable
fun DesktopSidebar(app: AppState, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val favoritePaths by app.places.favorites.collectAsState()
    Column(
        modifier = modifier
            .fillMaxHeight()
            .glassSurface()
            .padding(horizontal = FtSpacing.xs, vertical = FtSpacing.md),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = FtSpacing.sm, vertical = FtSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(scheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(FtIcons.Folder, contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(FtSpacing.xs))
            Column {
                Text("FT-Files", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                Text("Storage workstation", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(FtSpacing.sm))

        var collapsedSections by remember { mutableStateOf(setOf<String>()) }
        fun toggle(section: String) {
            collapsedSections = if (section in collapsedSections) collapsedSections - section else collapsedSections + section
        }

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            item {
                SidebarRow(
                    icon = FtIcons.Home,
                    label = "Home",
                    selected = app.page is Page.Home,
                    onClick = { app.navigate(Page.Home) },
                )
            }

            if ("quickaccess" !in app.settings.sidebarHidden) item { SectionLabel("Quick Access", collapsed = "quickaccess" in collapsedSections) { toggle("quickaccess") } }
            if ("quickaccess" !in collapsedSections && "quickaccess" !in app.settings.sidebarHidden) {
                items(app.quickAccess.size) { index ->
                    val (label, folder) = app.quickAccess[index]
                    SidebarRow(
                        icon = favoriteIcon(label),
                        label = label,
                        selected = app.page is Page.Explorer && app.explorer.currentPath == folder.absolutePath,
                        onClick = { app.openLocation(folder.absolutePath) },
                    )
                }
            }

            if ("favorites" !in app.settings.sidebarHidden) item { SectionLabel("Favorites", collapsed = "favorites" in collapsedSections) { toggle("favorites") } }
            val favorites = favoritePaths.map { java.io.File(it) }.filter { it.isDirectory }
            if ("favorites" !in collapsedSections && "favorites" !in app.settings.sidebarHidden) {
                if (favorites.isEmpty()) {
                    item { HintRow("No pinned folders yet") }
                }
                items(favorites.size) { index ->
                    val folder = favorites[index]
                    SidebarRow(
                        icon = favoriteIcon(folder.name),
                        label = folder.name,
                        selected = app.page is Page.Explorer && app.explorer.currentPath == folder.absolutePath,
                        onClick = { app.openLocation(folder.absolutePath) },
                    )
                }
                item {
                    SidebarRow(
                        icon = FtIcons.Plus,
                        label = "Add folder…",
                        selected = false,
                        onClick = {
                            chooseDirectory("Pin a folder to the sidebar")?.let { app.places.toggleFavorite(it.absolutePath) }
                        },
                    )
                }
            }

            if ("locations" !in app.settings.sidebarHidden) item { SectionLabel("Locations", collapsed = "locations" in collapsedSections) { toggle("locations") } }
            if ("locations" !in collapsedSections && "locations" !in app.settings.sidebarHidden) {
                if (app.drivesLoading && app.drives.isEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = FtSpacing.sm, vertical = FtSpacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 1.5.dp, color = scheme.primary)
                            Spacer(Modifier.width(FtSpacing.xs))
                            Text("Reading drives…", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                        }
                    }
                }
                items(app.drives.size) { index ->
                    val drive = app.drives[index]
                    DriveSidebarRow(
                        drive = drive,
                        selected = app.page is Page.Explorer && app.explorer.currentPath.startsWith(drive.rootLocator),
                        onClick = { app.openLocation(drive.rootLocator) },
                    )
                }
                items(app.efiPartitions.size) { index ->
                    val esp = app.efiPartitions[index]
                    val letter = esp.driveLetter
                    SidebarRow(
                        icon = FtIcons.Shield,
                        label = if (letter != null) "EFI System ($letter:)" else "EFI System · not mounted",
                        selected = letter != null && app.page is Page.Explorer &&
                            app.explorer.currentPath.startsWith("$letter:\\"),
                        onClick = {
                            if (letter != null) app.openLocation("$letter:\\") else app.mountEfi(esp)
                        },
                        trailing = {
                            Text(
                                if (letter != null) "Unmount" else "Mount",
                                style = MaterialTheme.typography.labelLarge,
                                color = scheme.primary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        if (letter != null) app.unmountEfi(esp) else app.mountEfi(esp)
                                    }
                                    .padding(horizontal = FtSpacing.xs, vertical = 3.dp),
                            )
                        },
                    )
                }
                if (app.efiLoading && app.efiPartitions.isEmpty()) {
                    item { HintRow("Checking EFI partitions…") }
                }
            }

            if ("library" !in app.settings.sidebarHidden) item { SectionLabel("Library", collapsed = "library" in collapsedSections) { toggle("library") } }
            if ("library" !in collapsedSections && "library" !in app.settings.sidebarHidden) {
                item {
                    SidebarRow(
                        icon = FtIcons.Lock,
                        label = "Shadow Vault",
                        selected = app.page is Page.Vault,
                        onClick = { app.navigate(Page.Vault) },
                    )
                }
            }
        }

        Spacer(Modifier.height(FtSpacing.xs))
        RawAccessBadge(app.rawAccess)
        Spacer(Modifier.height(FtSpacing.xxs))
        SidebarRow(
            icon = FtIcons.Sliders,
            label = "Settings",
            selected = app.page is Page.Settings,
            onClick = { app.navigate(Page.Settings) },
        )
    }
}

@Composable
private fun SectionLabel(text: String, collapsed: Boolean? = null, onToggle: (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onToggle != null) Modifier.clickable(onClick = onToggle) else Modifier)
            .padding(start = FtSpacing.sm, end = FtSpacing.sm, top = FtSpacing.md, bottom = FtSpacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        if (collapsed != null) {
            Icon(
                if (collapsed) FtIcons.ChevronRight else FtIcons.ChevronDown,
                contentDescription = if (collapsed) "Expand $text" else "Collapse $text",
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(12.dp),
            )
        }
    }
}

@Composable
private fun HintRow(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
        modifier = Modifier.padding(horizontal = FtSpacing.sm, vertical = FtSpacing.xxs),
    )
}

@Composable
private fun SidebarRow(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(FtRadii.small))
            .background(if (selected) scheme.primary.copy(alpha = 0.13f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = FtSpacing.sm, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) scheme.primary else scheme.onSurfaceVariant,
            modifier = Modifier.size(17.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) scheme.primary else scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
    }
}

@Composable
private fun DriveSidebarRow(drive: DriveInfo, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(FtRadii.small))
            .background(if (selected) scheme.primary.copy(alpha = 0.13f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = FtSpacing.sm, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(width = 22.dp, height = 17.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (selected) scheme.primary.copy(alpha = 0.18f) else scheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                drive.letterLabel,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) scheme.primary else scheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = drive.label,
                style = MaterialTheme.typography.bodyMedium,
                color = if (selected) scheme.primary else scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            DriveMiniUsageBar(drive)
        }
    }
}

@Composable
fun DriveMiniUsageBar(drive: DriveInfo, modifier: Modifier = Modifier) {
    val used = drive.usedBytes
    val total = drive.totalBytes
    if (used == null || total == null || total <= 0) return
    val scheme = MaterialTheme.colorScheme
    Row(modifier = modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(3.dp)
                .clip(RoundedCornerShape(50))
                .background(scheme.surfaceVariant),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth((used.toFloat() / total).coerceIn(0f, 1f))
                    .height(3.dp)
                    .clip(RoundedCornerShape(50))
                    .background(scheme.primary.copy(alpha = 0.75f)),
            )
        }
        Spacer(Modifier.width(FtSpacing.xxs))
        Text(
            text = "${SizeFormat.format(drive.freeBytes)} free",
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun RawAccessBadge(access: RawDisk.RawAccess?) {
    val scheme = MaterialTheme.colorScheme
    val (text, tint) = when (access) {
        RawDisk.RawAccess.GRANTED -> "Raw disk access: admin" to scheme.primary
        RawDisk.RawAccess.DENIED -> "Raw disk access: needs admin" to scheme.onSurfaceVariant
        RawDisk.RawAccess.UNKNOWN -> "Raw disk access: unknown" to scheme.onSurfaceVariant
        null -> "Checking disk access…" to scheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(FtRadii.small))
            .background(scheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(horizontal = FtSpacing.sm, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(FtIcons.Shield, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(FtSpacing.xs))
        Text(text, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1)
    }
}

private fun favoriteIcon(name: String): ImageVector = when (name.lowercase()) {
    "desktop" -> FtIcons.Grid
    "documents" -> FtIcons.Document
    "downloads" -> FtIcons.Download
    "pictures" -> FtIcons.Image
    "music" -> FtIcons.Music
    "videos" -> FtIcons.Video
    else -> FtIcons.Folder
}
