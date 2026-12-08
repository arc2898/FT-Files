package com.ftfiles.app.feature.browse

import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ftfiles.app.feature.home.driveKindLabel
import com.ftfiles.app.ui.common.DriveUsageBar
import com.ftfiles.app.ui.common.FtSubHeader
import com.ftfiles.core.model.DriveInfo
import com.ftfiles.core.model.Providers
import com.ftfiles.core.model.SizeFormat
import com.ftfiles.core.model.StorageAccessState
import com.ftfiles.designsystem.components.FtCard
import com.ftfiles.designsystem.components.FtCircleIconButton
import com.ftfiles.designsystem.components.FtEmptyState
import com.ftfiles.designsystem.components.FtLetterBadge
import com.ftfiles.designsystem.components.FtSectionHeader
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtRadii
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.storage.AccessSnapshot
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun folderIconFor(name: String): ImageVector {
    val lower = name.lowercase()
    return when {
        lower.contains("dcim") || lower.contains("picture") || lower.contains("photo") -> FtIcons.Image
        lower.contains("download") -> FtIcons.Download
        lower.contains("music") || lower.contains("audio") -> FtIcons.Music
        lower.contains("movie") || lower.contains("video") -> FtIcons.Video
        lower.contains("document") -> FtIcons.Document
        lower == "android" -> FtIcons.Cpu
        else -> FtIcons.Folder
    }
}

private data class RootFolder(val name: String, val path: String, val childCount: Int?)

private fun androidKindPath(kind: String): String =
    File(android.os.Environment.getExternalStorageDirectory(), "Android/$kind").absolutePath

/**
 * "Android folders" tab (replaces Browse in the dock):
 * real drives with usage indicators, the internal storage root folders,
 * and Android/data|media|obb package browsers.
 */
@Composable
fun AndroidFoldersScreen(
    drives: List<DriveInfo>,
    snapshot: AccessSnapshot?,
    onOpenLocation: (providerId: String, locator: String, title: String) -> Unit,
    onOpenDriveDetails: (String) -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenAndroidPackages: (String) -> Unit,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val needsPermission = snapshot != null && !snapshot.canBrowseInternalFiles
    val internalRoot = drives.firstOrNull { it.kind == com.ftfiles.core.model.StorageKind.INTERNAL }?.rootLocator
        ?: android.os.Environment.getExternalStorageDirectory().absolutePath

    val rootFoldersState = produceState<List<RootFolder>?>(initialValue = null, internalRoot) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val root = File(internalRoot)
                root.listFiles()?.filter { it.isDirectory }?.sortedBy { it.name.lowercase() }?.map { dir ->
                    RootFolder(
                        name = dir.name,
                        path = dir.absolutePath,
                        childCount = runCatching { dir.listFiles()?.size }.getOrNull(),
                    )
                }
            }.getOrNull()
        }
    }
    val rootFolders = rootFoldersState.value

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = FtSpacing.md, end = FtSpacing.md, top = FtSpacing.sm, bottom = 128.dp),
        verticalArrangement = Arrangement.spacedBy(FtSpacing.lg),
    ) {
        item {
            Text("Android folders", style = MaterialTheme.typography.headlineLarge, color = scheme.onBackground)
            Spacer(Modifier.height(FtSpacing.xxs))
            Text(
                "Every folder on this device's storage, including Android's restricted areas",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
        }

        if (needsPermission) {
            item {
                FtCard {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(FtIcons.Lock, contentDescription = null, tint = scheme.error, modifier = Modifier.size(26.dp))
                        Spacer(Modifier.width(FtSpacing.md))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Storage access needed", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                            Text(
                                "Folder names are listed from Android, but contents (especially Android/data and Android/obb) stay locked until you grant all-files access. The SAF folder picker cannot grant those two areas — Android blocks them for SAF by design.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(FtSpacing.sm))
                    Button(onClick = onOpenPermissions, modifier = Modifier.fillMaxWidth()) { Text("Review storage access") }
                }
            }
        }

        item {
            FtSectionHeader(title = "Drives")
            Spacer(Modifier.height(FtSpacing.sm))
            if (drives.isEmpty()) {
                Text("Detecting drives…", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            } else {
                FtCard(contentPadding = FtSpacing.xs) {
                    Column {
                        drives.forEachIndexed { index, drive ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(FtRadii.control))
                                    .clickable {
                                        if (drive.accessState == StorageAccessState.PERMISSION_REQUIRED && drive.providerId == Providers.FILE) {
                                            onOpenDriveDetails(drive.id)
                                        } else {
                                            onOpenLocation(drive.providerId, drive.rootLocator, drive.label)
                                        }
                                    }
                                    .padding(horizontal = FtSpacing.sm, vertical = FtSpacing.sm),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(FtRadii.control)).background(scheme.primary.copy(alpha = 0.13f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            if (drive.accessState == StorageAccessState.PERMISSION_REQUIRED) FtIcons.Lock else FtIcons.Drive,
                                            contentDescription = null,
                                            tint = scheme.primary,
                                            modifier = Modifier.size(23.dp),
                                        )
                                    }
                                    Spacer(Modifier.width(FtSpacing.md))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                drive.label,
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = scheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            Spacer(Modifier.width(FtSpacing.xs))
                                            FtLetterBadge(letter = drive.letterLabel)
                                        }
                                        Text(
                                            driveKindLabel(drive.kind) + (drive.filesystem?.let { " · $it" } ?: ""),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    FtCircleIconButton(
                                        icon = FtIcons.Info,
                                        contentDescription = "Details for ${drive.label}",
                                        onClick = { onOpenDriveDetails(drive.id) },
                                        containerColor = scheme.surfaceVariant.copy(alpha = 0.55f),
                                    )
                                }
                                Spacer(Modifier.height(FtSpacing.xs))
                                DriveUsageBar(drive = drive, modifier = Modifier.padding(start = 56.dp))
                            }
                            if (index < drives.lastIndex) {
                                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f), modifier = Modifier.padding(start = 68.dp))
                            }
                        }
                    }
                }
            }
        }

        item {
            FtSectionHeader(title = "Internal storage folders")
            Spacer(Modifier.height(FtSpacing.sm))
            when {
                rootFolders == null -> Text("Reading folders…", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                rootFolders.isEmpty() -> FtCard {
                    Text(
                        "No folders could be listed${if (needsPermission) " — grant storage access to browse them" else ""}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
                else -> FtCard(contentPadding = FtSpacing.xs) {
                    Column {
                        rootFolders.forEachIndexed { index, folder ->
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(FtRadii.control))
                                    .clickable { onOpenLocation(Providers.FILE, folder.path, folder.name) }
                                    .padding(horizontal = FtSpacing.sm, vertical = FtSpacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(FtRadii.control)).background(scheme.primary.copy(alpha = 0.13f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(folderIconFor(folder.name), contentDescription = null, tint = scheme.primary, modifier = Modifier.size(22.dp))
                                }
                                Spacer(Modifier.width(FtSpacing.md))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(folder.name, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        folder.childCount?.let { "$it item(s)" } ?: folder.path,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(FtIcons.ChevronRight, contentDescription = null, tint = scheme.onSurfaceVariant.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
                            }
                            if (index < rootFolders.lastIndex) {
                                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f), modifier = Modifier.padding(start = 68.dp))
                            }
                        }
                    }
                }
            }
        }

        item {
            FtSectionHeader(title = "Android restricted folders")
            Spacer(Modifier.height(FtSpacing.sm))
            Column(verticalArrangement = Arrangement.spacedBy(FtSpacing.sm)) {
                listOf(
                    Triple("data", "App data storage", FtIcons.Cpu),
                    Triple("media", "Media storage", FtIcons.Image),
                    Triple("obb", "Expansion files (OBB)", FtIcons.Archive),
                ).forEach { (kind, description, icon) ->
                    val countState = produceState<Int?>(initialValue = null, kind, internalRoot) {
                        value = withContext(Dispatchers.IO) {
                            runCatching {
                                File(internalRoot, "Android/$kind").listFiles()?.size
                            }.getOrNull()
                        }
                    }
                    FtCard(onClick = { onOpenAndroidPackages(kind) }, contentPadding = FtSpacing.md) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier.size(46.dp).clip(RoundedCornerShape(FtRadii.control)).background(scheme.primary.copy(alpha = 0.13f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(icon, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(24.dp))
                            }
                            Spacer(Modifier.width(FtSpacing.md))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Android/$kind", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                                Text(description, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                                Text(
                                    when (val count = countState.value) {
                                        null -> "Checking access…"
                                        else -> if (count == 0) "Empty or locked" else "$count package folder(s)"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            Icon(FtIcons.ChevronRight, contentDescription = null, tint = scheme.onSurfaceVariant.copy(alpha = 0.6f), modifier = Modifier.size(19.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(FtSpacing.xs))
            Text(
                "Android/data and Android/obb are protected by Android even for the SAF folder picker — choosing them there is refused by the system. With all-files access FT-Files opens them directly (some Android versions still hide other apps' data even then; FT-Files will show the lock state honestly instead of pretending).",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
    @Suppress("UNUSED_EXPRESSION")
    context
}

/**
 * Per-kind package browser for Android/data, Android/media, Android/obb.
 * Lists real package folders with app icons/labels and computed sizes.
 */
@Composable
fun AndroidPackagesScreen(
    kind: String,
    onBack: () -> Unit,
    onOpenLocation: (providerId: String, locator: String, title: String) -> Unit,
    onOpenPermissions: () -> Unit,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val basePath = androidKindPath(kind)

    val packagesState = produceState<List<File>?>(initialValue = null, kind) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                File(basePath).listFiles()?.filter { it.isDirectory }?.sortedBy { it.name.lowercase() }
            }.getOrNull()
        }
    }
    val packages = packagesState.value

    Column(modifier = Modifier.fillMaxSize()) {
        FtSubHeader(
            title = "Android/$kind",
            subtitle = packages?.let { "${it.size} package folder(s)" } ?: "Reading…",
            onBack = onBack,
        )
        when {
            packages == null -> Box(modifier = Modifier.fillMaxSize().padding(FtSpacing.md), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    FtEmptyState(
                        icon = FtIcons.Lock,
                        title = "This folder is locked by Android",
                        message = "FT-Files cannot list Android/$kind. The SAF folder picker cannot grant it (Android refuses), and all-files access is required. Some Android versions hide other apps' data even with all-files access — then only system tools can open it, and FT-Files says so plainly.",
                        actionLabel = "Review storage access",
                        onAction = onOpenPermissions,
                    )
                    if (com.ftfiles.storage.ShizukuSupport.hasPermission()) {
                        Spacer(Modifier.height(FtSpacing.sm))
                        Button(onClick = { onOpenLocation(Providers.SHIZUKU, basePath, "Android/$kind") }) {
                            Text("Open with Shizuku")
                        }
                    } else if (com.ftfiles.storage.ShizukuSupport.isInstalled(context)) {
                        Spacer(Modifier.height(FtSpacing.sm))
                        Text(
                            "Tip: grant FT-Files in Shizuku (Settings → Storage & USB) to unlock this folder.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            packages.isEmpty() -> Box(modifier = Modifier.fillMaxSize().padding(FtSpacing.md), contentAlignment = Alignment.Center) {
                FtEmptyState(
                    icon = FtIcons.Folder,
                    title = "Nothing here yet",
                    message = "Android/$kind has no package folders visible to FT-Files on this device.",
                )
            }
            else -> LazyColumn(
                contentPadding = PaddingValues(FtSpacing.md),
                verticalArrangement = Arrangement.spacedBy(FtSpacing.xs),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(packages, key = { it.absolutePath }) { dir ->
                    val iconState = produceState<Bitmap?>(initialValue = null, dir.name) {
                        value = withContext(Dispatchers.IO) { appIconBitmap(context, dir.name) }
                    }
                    val sizeState = produceState<Pair<Long, Boolean>?>(initialValue = null, dir.absolutePath) {
                        value = withContext(Dispatchers.IO) { directorySizeCapped(dir, 20_000) }
                    }
                    val labelState = produceState<String?>(initialValue = null, dir.name) {
                        value = withContext(Dispatchers.IO) { appLabel(context, dir.name) }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(FtRadii.control))
                            .clickable { onOpenLocation(Providers.FILE, dir.absolutePath, labelState.value ?: dir.name) }
                            .padding(horizontal = FtSpacing.sm, vertical = FtSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier.size(46.dp).clip(RoundedCornerShape(FtRadii.control)).background(scheme.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            val bmp = iconState.value
                            if (bmp != null) {
                                Image(bitmap = bmp.asImageBitmap(), contentDescription = null, modifier = Modifier.size(46.dp))
                            } else {
                                Icon(FtIcons.App, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
                            }
                        }
                        Spacer(Modifier.width(FtSpacing.md))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                labelState.value ?: dir.name,
                                style = MaterialTheme.typography.bodyLarge,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                dir.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        val sizeInfo = sizeState.value
                        Text(
                            when {
                                sizeInfo == null -> "…"
                                sizeInfo.second -> "≥ ${SizeFormat.format(sizeInfo.first)}"
                                else -> SizeFormat.format(sizeInfo.first)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(FtSpacing.xs))
                        Icon(FtIcons.ChevronRight, contentDescription = null, tint = scheme.onSurfaceVariant.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
                    }
                }
                item { Spacer(Modifier.height(FtSpacing.xl)) }
            }
        }
    }
}

private fun appLabel(context: android.content.Context, packageName: String): String? = runCatching {
    val pm = context.packageManager
    val info = pm.getApplicationInfo(packageName, 0)
    pm.getApplicationLabel(info).toString()
}.getOrNull()

private fun appIconBitmap(context: android.content.Context, packageName: String): Bitmap? = runCatching {
    val drawable: Drawable = context.packageManager.getApplicationIcon(packageName)
    val size = 96
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    drawable.setBounds(0, 0, size, size)
    drawable.draw(canvas)
    bitmap
}.getOrNull()

/** Returns (bytes, truncated) walking at most [maxEntries] entries. */
private fun directorySizeCapped(dir: File, maxEntries: Int): Pair<Long, Boolean> {
    var total = 0L
    var count = 0
    var truncated = false
    dir.walkTopDown().forEach { file ->
        count++
        if (count > maxEntries) {
            truncated = true
            return total to truncated
        }
        if (file.isFile) total += file.length()
    }
    return total to truncated
}
