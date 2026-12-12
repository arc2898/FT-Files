package com.ftfiles.desktop.feature.media

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import com.ftfiles.core.model.FileEntry
import com.ftfiles.core.model.SizeFormat
import com.ftfiles.designsystem.components.FtCircleIconButton
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.desktop.ui.common.IMAGE_EXTENSIONS
import com.ftfiles.desktop.ui.common.decodeImage
import java.io.File

/**
 * Built-in image viewer: zoom (wheel/pinch), pan, rotate and side navigation
 * across the images of the current folder. Decodes the real file; a failure
 * is stated, never replaced by a fake image.
 */
@Composable
fun ImageViewerOverlay(
    entry: FileEntry,
    siblings: List<FileEntry>,
    onNavigate: (FileEntry) -> Unit,
    onClose: () -> Unit,
) {
    val images = remember(siblings) { siblings.filter { !it.isDirectory && it.extension in IMAGE_EXTENSIONS } }
    val index = images.indexOfFirst { it.locator == entry.locator }
    val bitmap = remember(entry.locator) { decodeImage(File(entry.locator)) }

    var scale by remember(entry.locator) { mutableFloatStateOf(1f) }
    var offsetX by remember(entry.locator) { mutableFloatStateOf(0f) }
    var offsetY by remember(entry.locator) { mutableFloatStateOf(0f) }
    var rotation by remember(entry.locator) { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF00A0A0C)),
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = entry.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(64.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offsetX
                        translationY = offsetY
                        rotationZ = rotation
                    }
                    .pointerInput(entry.locator) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(0.2f, 10f)
                            offsetX += pan.x
                            offsetY += pan.y
                        }
                    }
                    .pointerInput(entry.locator) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.type == androidx.compose.ui.input.pointer.PointerEventType.Scroll) {
                                    val delta = event.changes.first().scrollDelta.y
                                    scale = (scale * if (delta < 0) 1.1f else 0.9f).coerceIn(0.2f, 10f)
                                }
                            }
                        }
                    },
            )
        } else {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Cannot decode this image", color = Color.White, style = MaterialTheme.typography.titleMedium)
                Text("The file may be corrupt or use an unsupported format.", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall)
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.45f))
                .padding(horizontal = FtSpacing.md, vertical = FtSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(entry.name, color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                Text(
                    buildString {
                        append(SizeFormat.format(entry.sizeBytes))
                        if (images.isNotEmpty() && index >= 0) append(" · ${index + 1} of ${images.size}")
                        append(" · ${(scale * 100).toInt()}%")
                    },
                    color = Color.White.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            if (images.size > 1) {
                FtCircleIconButton(FtIcons.Back, "Previous image", {
                    val previous = images[(index - 1 + images.size) % images.size]
                    onNavigate(previous)
                }, containerColor = Color.White.copy(alpha = 0.12f), tint = Color.White)
                Spacer(Modifier.width(FtSpacing.xxs))
                FtCircleIconButton(FtIcons.ChevronRight, "Next image", {
                    val next = images[(index + 1) % images.size]
                    onNavigate(next)
                }, containerColor = Color.White.copy(alpha = 0.12f), tint = Color.White)
                Spacer(Modifier.width(FtSpacing.xxs))
            }
            FtCircleIconButton(FtIcons.Refresh, "Rotate 90°", { rotation = (rotation + 90f) % 360f }, containerColor = Color.White.copy(alpha = 0.12f), tint = Color.White)
            Spacer(Modifier.width(FtSpacing.xxs))
            FtCircleIconButton(FtIcons.Close, "Close viewer", onClose, containerColor = Color.White.copy(alpha = 0.12f), tint = Color.White)
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .background(Color.Black.copy(alpha = 0.45f))
                .padding(horizontal = FtSpacing.md, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(FtSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Scroll to zoom · drag to pan", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
        }
    }
}
