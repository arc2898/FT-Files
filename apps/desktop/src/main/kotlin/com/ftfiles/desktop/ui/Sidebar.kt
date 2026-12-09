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
            .background(scheme.surface)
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

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            item { SectionLabel("Favorites") }
            val favorites = (favoritePaths + app.quickAccess.map { it.second.absolutePath })
                .distinct()
                .map { java.io.File(it) }
                .filter { it.isDirectory }
            if (favorites.isEmpty()) {
                item { HintRow("No favorite folders yet") }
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

            item { SectionLabel("Locations") }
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

            item { SectionLabel("Tools") }
            item {
                SidebarRow(
                    icon = FtIcons.Usb,
                    label = ToolPage.USB_CENTER.title,
                    selected = (app.page as? Page.Tool)?.tool == ToolPage.USB_CENTER,
                    onClick = { app.navigate(Page.Tool(ToolPage.USB_CENTER)) },
                )
            }
            item {
                SidebarRow(
                    icon = FtIcons.Partition,
                    label = ToolPage.PARTITIONS.title,
                    selected = (app.page as? Page.Tool)?.tool == ToolPage.PARTITIONS,
                    onClick = { app.navigate(Page.Tool(ToolPage.PARTITIONS)) },
                )
            }
            item {
                SidebarRow(
                    icon = FtIcons.Archive,
                    label = ToolPage.ARCHIVES.title,
                    selected = (app.page as? Page.Tool)?.tool == ToolPage.ARCHIVES,
                    onClick = { app.navigate(Page.Tool(ToolPage.ARCHIVES)) },
                )
            }

            item { SectionLabel("Library") }
            item {
                SidebarRow(
                    icon = FtIcons.Lock,
                    label = "Shadow Vault",
                    selected = app.page is Page.Vault,
                    onClick = { app.navigate(Page.Vault) },
                )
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
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = FtSpacing.sm, top = FtSpacing.md, bottom = FtSpacing.xxs),
    )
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
