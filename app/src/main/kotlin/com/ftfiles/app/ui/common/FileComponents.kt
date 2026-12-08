package com.ftfiles.app.ui.common

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ftfiles.core.model.FileCategory
import com.ftfiles.core.model.FileEntry
import com.ftfiles.core.model.FileTypes
import com.ftfiles.designsystem.components.FtCircleIconButton
import com.ftfiles.designsystem.icons.FtIconRegistry
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtRadii
import com.ftfiles.designsystem.theme.FtSpacing

fun categoryColor(category: FileCategory): Color = when (category) {
    FileCategory.IMAGES -> Color(0xFF7C5CD6)
    FileCategory.VIDEOS -> Color(0xFFE5484D)
    FileCategory.AUDIO -> Color(0xFFE8833A)
    FileCategory.DOCUMENTS -> Color(0xFF3E7CD6)
    FileCategory.ARCHIVES -> Color(0xFFA06A2C)
    FileCategory.APK -> Color(0xFF3E9B6B)
    FileCategory.OTHER -> Color(0xFF8A8A92)
}

fun categoryIcon(category: FileCategory): ImageVector = when (category) {
    FileCategory.IMAGES -> FtIcons.Image
    FileCategory.VIDEOS -> FtIcons.Video
    FileCategory.AUDIO -> FtIcons.Music
    FileCategory.DOCUMENTS -> FtIcons.Document
    FileCategory.ARCHIVES -> FtIcons.Archive
    FileCategory.APK -> FtIcons.App
    FileCategory.OTHER -> FtIcons.Document
}

fun entryIcon(entry: FileEntry): ImageVector = when {
    entry.isDirectory -> FtIcons.Folder
    else -> categoryIcon(FileTypes.categoryFor(entry.name, entry.mimeType))
}

@Composable
fun FileBadge(
    entry: FileEntry,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    thumbnail: Bitmap? = null,
) {
    val category = if (entry.isDirectory) null else FileTypes.categoryFor(entry.name, entry.mimeType)
    val tint = if (entry.isDirectory) MaterialTheme.colorScheme.primary else categoryColor(category ?: FileCategory.OTHER)
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(FtRadii.control))
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        if (thumbnail != null) {
            Image(bitmap = thumbnail.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
        } else {
            Icon(imageVector = entryIcon(entry), contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.5f))
        }
    }
}

/** Standard file/folder list row with optional thumbnail lead-in. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileListRow(
    entry: FileEntry,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    isFavorite: Boolean = false,
    thumbnail: Bitmap? = null,
    showChevron: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(FtRadii.control))
            .background(if (selected) scheme.primaryContainer.copy(alpha = 0.55f) else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = FtSpacing.sm, vertical = FtSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FileBadge(entry = entry, thumbnail = thumbnail)
        Spacer(modifier = Modifier.width(FtSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.name,
                style = MaterialTheme.typography.bodyLarge,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = entrySubtitle(entry),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isFavorite) {
            Icon(imageVector = FtIcons.Star, contentDescription = "Favorite", tint = Color(0xFFE8B93A), modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(FtSpacing.xs))
        }
        if (trailing != null) {
            trailing()
        } else if (showChevron) {
            Icon(imageVector = FtIcons.ChevronRight, contentDescription = null, tint = scheme.onSurfaceVariant.copy(alpha = 0.55f), modifier = Modifier.size(18.dp))
        }
    }
}

fun entrySubtitle(entry: FileEntry): String = when {
    entry.isDirectory -> "Folder" + (entry.lastModifiedMillis?.let { " · modified " + formatDate(it) } ?: "")
    entry.sizeBytes != null -> com.ftfiles.core.model.SizeFormat.format(entry.sizeBytes) +
        (entry.lastModifiedMillis?.let { " · " + formatDate(it) } ?: "")
    entry.lastModifiedMillis != null -> formatDate(entry.lastModifiedMillis)
    else -> entry.mimeType ?: "File"
}

@Composable
fun FtSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(placeholder, color = scheme.onSurfaceVariant) },
        leadingIcon = { Icon(FtIcons.Search, contentDescription = "Search", tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp)) },
        trailingIcon = if (value.isNotEmpty()) {
            {
                FtCircleIconButton(icon = FtIcons.Close, contentDescription = "Clear search", onClick = { onValueChange("") }, containerColor = Color.Transparent)
            }
        } else null,
        singleLine = true,
        shape = RoundedCornerShape(FtRadii.control),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = scheme.surfaceVariant.copy(alpha = 0.65f),
            unfocusedContainerColor = scheme.surfaceVariant.copy(alpha = 0.65f),
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}

/** Standard sub-screen header: back button, title + optional subtitle, trailing actions. */
@Composable
fun FtSubHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = FtSpacing.md, vertical = FtSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FtSpacing.sm),
    ) {
        if (onBack != null) {
            FtCircleIconButton(icon = FtIcons.Back, contentDescription = "Back", onClick = onBack)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        actions()
    }
}

/** Real permission/system-settings actions. */
object PermissionActions {

    fun openAllFilesSettings(context: Context) {
        val candidates = listOf(
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                data = Uri.parse("package:" + context.packageName)
            },
            Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:" + context.packageName)
            },
        )
        for (intent in candidates) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                return
            } catch (_: Exception) {
                // try next candidate
            }
        }
    }

    fun mediaPermissions(): Array<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(
            android.Manifest.permission.READ_MEDIA_IMAGES,
            android.Manifest.permission.READ_MEDIA_VIDEO,
            android.Manifest.permission.READ_MEDIA_AUDIO,
        )
    } else {
        arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    /** Persists a SAF tree grant. Returns false when Android refuses the grant. */
    fun grantSafTree(context: Context, uri: Uri): Boolean = try {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        context.contentResolver.takePersistableUriPermission(uri, flags)
        true
    } catch (_: Exception) {
        false
    }

    fun releaseSafTree(context: Context, uriString: String) {
        try {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.releasePersistableUriPermission(Uri.parse(uriString), flags)
        } catch (_: Exception) {
            // grant may already be gone; nothing to clean up
        }
    }
}

/** Icon lookup by semantic id (icon-pack registry routes through here). */
fun semanticIcon(id: String): ImageVector = FtIconRegistry.icon(id)
