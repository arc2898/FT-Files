package com.ftfiles.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ftfiles.app.feature.home.driveKindLabel
import com.ftfiles.app.ui.common.DriveUsageBar
import com.ftfiles.core.model.DriveInfo
import com.ftfiles.core.model.FileCategory
import com.ftfiles.core.model.Providers
import com.ftfiles.designsystem.components.FtLetterBadge
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtRadii
import com.ftfiles.designsystem.theme.FtSpacing

/** Destination selected in the sidebar (mirrors navigation routes). */
sealed interface SidebarDestination {
    data object Home : SidebarDestination
    data object Browse : SidebarDestination
    data object Recent : SidebarDestination
    data object Favorites : SidebarDestination
    data class Category(val category: FileCategory) : SidebarDestination
    data class DriveLocation(val drive: DriveInfo) : SidebarDestination
    data object UsbCenter : SidebarDestination
    data object Partitions : SidebarDestination
    data object ImageWriter : SidebarDestination
    data object Archives : SidebarDestination
    data object Inspector : SidebarDestination
    data object SystemCare : SidebarDestination
    data object Vault : SidebarDestination
    data object Plugins : SidebarDestination
    data object Settings : SidebarDestination
}

@Composable
fun FtSidebar(
    drives: List<DriveInfo>,
    currentRoute: String?,
    onNavigate: (SidebarDestination) -> Unit,
    modifier: Modifier = Modifier,
    advancedVisible: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(scheme.surface)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = FtSpacing.md, vertical = FtSpacing.lg),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(scheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(FtIcons.Folder, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(FtSpacing.sm))
            Column {
                Text("FT-Files", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                Text("Storage & Files", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(FtSpacing.xl))

        SidebarGroup("MAIN")
        SidebarItem(FtIcons.Home, "Home", selected = currentRoute == "home") { onNavigate(SidebarDestination.Home) }
        SidebarItem(FtIcons.Folder, "Android folders", selected = currentRoute == "androidFolders") { onNavigate(SidebarDestination.Browse) }

        Spacer(Modifier.height(FtSpacing.lg))
        SidebarGroup("LIBRARY")
        SidebarItem(FtIcons.Clock, "Recent", selected = currentRoute == "recent") { onNavigate(SidebarDestination.Recent) }
        SidebarItem(FtIcons.Star, "Favorites", selected = currentRoute == "favorites") { onNavigate(SidebarDestination.Favorites) }
        SidebarItem(FtIcons.Image, "Images", selected = currentRoute == "category/IMAGES") { onNavigate(SidebarDestination.Category(FileCategory.IMAGES)) }
        SidebarItem(FtIcons.Video, "Videos", selected = currentRoute == "category/VIDEOS") { onNavigate(SidebarDestination.Category(FileCategory.VIDEOS)) }
        SidebarItem(FtIcons.Music, "Music", selected = currentRoute == "category/AUDIO") { onNavigate(SidebarDestination.Category(FileCategory.AUDIO)) }
        SidebarItem(FtIcons.Document, "Documents", selected = currentRoute == "category/DOCUMENTS") { onNavigate(SidebarDestination.Category(FileCategory.DOCUMENTS)) }

        Spacer(Modifier.height(FtSpacing.lg))
        SidebarGroup("LOCATIONS")
        if (drives.isEmpty()) {
            Text("Detecting locations…", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, modifier = Modifier.padding(start = FtSpacing.sm))
        } else {
            drives.forEach { drive ->
                SidebarDriveItem(drive = drive, onClick = { onNavigate(SidebarDestination.DriveLocation(drive)) })
            }
        }

        Spacer(Modifier.height(FtSpacing.lg))
        SidebarGroup("TOOLS")
        if (advancedVisible) {
            SidebarItem(FtIcons.Usb, "USB Center", selected = currentRoute == "usbCenter") { onNavigate(SidebarDestination.UsbCenter) }
            SidebarItem(FtIcons.Disc, "Image Writer", selected = currentRoute == "imageWriter") { onNavigate(SidebarDestination.ImageWriter) }
            SidebarItem(FtIcons.Partition, "Partitions", selected = currentRoute == "partitions") { onNavigate(SidebarDestination.Partitions) }
        }
        SidebarItem(FtIcons.Archive, "Archives", selected = currentRoute == "archives") { onNavigate(SidebarDestination.Archives) }
        if (advancedVisible) {
            SidebarItem(FtIcons.Cpu, "Storage Inspector", selected = currentRoute == "inspector") { onNavigate(SidebarDestination.Inspector) }
        }
        SidebarItem(FtIcons.Refresh, "Device Care", selected = currentRoute == "systemCare") { onNavigate(SidebarDestination.SystemCare) }
        SidebarItem(FtIcons.Shield, "Shadow Vault", selected = currentRoute == "vault") { onNavigate(SidebarDestination.Vault) }

        Spacer(Modifier.height(FtSpacing.lg))
        SidebarGroup("MANAGE")
        if (advancedVisible) {
            SidebarItem(FtIcons.Grid, "Plugins & icons", selected = currentRoute == "plugins") { onNavigate(SidebarDestination.Plugins) }
        }
        SidebarItem(FtIcons.Sliders, "Settings", selected = currentRoute == "settings") { onNavigate(SidebarDestination.Settings) }
        Spacer(Modifier.height(FtSpacing.xl))
    }
}

@Composable
private fun SidebarGroup(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = FtSpacing.sm, bottom = FtSpacing.xs),
    )
}

@Composable
private fun SidebarItem(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(FtRadii.control))
            .background(if (selected) scheme.primary.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = FtSpacing.sm, vertical = FtSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (selected) scheme.primary else scheme.onSurfaceVariant,
            modifier = Modifier.size(21.dp),
        )
        Spacer(Modifier.width(FtSpacing.md))
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) scheme.primary else scheme.onSurface,
        )
    }
}

@Composable
private fun SidebarDriveItem(drive: DriveInfo, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(FtRadii.control))
            .clickable(onClick = onClick)
            .padding(horizontal = FtSpacing.sm, vertical = FtSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(FtIcons.Drive, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(FtSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(drive.label, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(driveKindLabel(drive.kind), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            Spacer(Modifier.height(3.dp))
            DriveUsageBar(drive = drive, barHeight = 4.dp, showLabels = false)
        }
        FtLetterBadge(letter = drive.letterLabel)
    }
    @Suppress("UNUSED_EXPRESSION")
    Providers.FILE
}
