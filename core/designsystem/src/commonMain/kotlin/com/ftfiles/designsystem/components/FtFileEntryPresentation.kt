package com.ftfiles.designsystem.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ftfiles.core.model.FileCategory
import com.ftfiles.core.model.FileEntry
import com.ftfiles.core.model.FileTypes
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtRadii

/** Shared FT-Files file-type palette used by Android and desktop surfaces. */
fun ftFileCategoryColor(category: FileCategory): Color = when (category) {
    FileCategory.IMAGES -> Color(0xFF7C5CD6)
    FileCategory.VIDEOS -> Color(0xFFE5484D)
    FileCategory.AUDIO -> Color(0xFFE8833A)
    FileCategory.DOCUMENTS -> Color(0xFF3E7CD6)
    FileCategory.ARCHIVES -> Color(0xFFA06A2C)
    FileCategory.APK -> Color(0xFF3E9B6B)
    FileCategory.OTHER -> Color(0xFF8A8A92)
}

/** Semantic icon mapping is shared so both applications display the same file type. */
fun ftFileCategoryIcon(category: FileCategory): ImageVector = when (category) {
    FileCategory.IMAGES -> FtIcons.Image
    FileCategory.VIDEOS -> FtIcons.Video
    FileCategory.AUDIO -> FtIcons.Music
    FileCategory.DOCUMENTS -> FtIcons.Document
    FileCategory.ARCHIVES -> FtIcons.Archive
    FileCategory.APK -> FtIcons.App
    FileCategory.OTHER -> FtIcons.Document
}

fun ftFileEntryIcon(entry: FileEntry): ImageVector =
    if (entry.isDirectory) FtIcons.Folder
    else ftFileCategoryIcon(FileTypes.categoryFor(entry.name, entry.mimeType))

/**
 * Small semantic file icon for lists and tables. Hosts may pass an explicit tint
 * to preserve platform-specific selection/contrast treatments.
 */
@Composable
fun FtFileEntryIcon(
    entry: FileEntry,
    modifier: Modifier = Modifier,
    tint: Color? = null,
) {
    val resolvedTint = tint ?: if (entry.isDirectory) {
        MaterialTheme.colorScheme.primary
    } else {
        ftFileCategoryColor(FileTypes.categoryFor(entry.name, entry.mimeType))
    }
    Icon(
        imageVector = ftFileEntryIcon(entry),
        contentDescription = null,
        tint = resolvedTint,
        modifier = modifier,
    )
}

/** Shared rounded file badge; image decoding and caching remain platform adapters. */
@Composable
fun FtFileEntryBadge(
    entry: FileEntry,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    thumbnail: ImageBitmap? = null,
) {
    val tint = if (entry.isDirectory) {
        MaterialTheme.colorScheme.primary
    } else {
        ftFileCategoryColor(FileTypes.categoryFor(entry.name, entry.mimeType))
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(FtRadii.control))
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        if (thumbnail != null) {
            Image(
                bitmap = thumbnail,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size),
            )
        } else {
            FtFileEntryIcon(
                entry = entry,
                tint = tint,
                modifier = Modifier.size(size * 0.5f),
            )
        }
    }
}
