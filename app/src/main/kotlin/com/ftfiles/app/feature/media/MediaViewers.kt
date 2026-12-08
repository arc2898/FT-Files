package com.ftfiles.app.feature.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ftfiles.app.data.AppGraph
import com.ftfiles.app.ui.common.EntryOpener
import com.ftfiles.app.ui.common.FileIntents
import com.ftfiles.app.ui.common.FtSubHeader
import com.ftfiles.app.ui.common.formatDateTime
import com.ftfiles.core.model.FileEntry
import com.ftfiles.core.model.Providers
import com.ftfiles.core.model.SizeFormat
import com.ftfiles.designsystem.components.FtCard
import com.ftfiles.designsystem.components.FtCircleIconButton
import com.ftfiles.designsystem.components.FtEmptyState
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtSpacing
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun openStream(context: android.content.Context, graph: AppGraph, locator: String, providerId: String): InputStream? {
    if (locator.startsWith("content://")) {
        return runCatching { context.contentResolver.openInputStream(Uri.parse(locator)) }.getOrNull()
    }
    val provider = graph.providerFor(providerId)
    return kotlinx.coroutines.runBlocking(Dispatchers.IO) { provider.openRead(locator).valueOrNull() }
}

/**
 * Internal image viewer: sampled decoding (never loads a huge original into a
 * list), pinch zoom/pan, rotation, details and share.
 */
@Composable
fun ImageViewerScreen(
    graph: AppGraph,
    locator: String,
    providerId: String,
    name: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var scale by remember(locator) { mutableFloatStateOf(1f) }
    var offset by remember(locator) { mutableStateOf(Offset.Zero) }
    var rotation by remember(locator) { mutableIntStateOf(0) }
    var error by remember(locator) { mutableStateOf<String?>(null) }

    val bitmap by produceState<Bitmap?>(initialValue = null, locator) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                openStream(context, graph, locator, providerId)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
                var sample = 1
                val largest = maxOf(bounds.outWidth, bounds.outHeight)
                while (largest / (sample * 2) > 4096 && sample < 64) sample *= 2
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                openStream(context, graph, locator, providerId)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, opts)
                }
            }.onFailure { error = it.message ?: "Could not decode this image" }.getOrNull()
        }
    }

    val metadata by produceState<FileEntry?>(initialValue = null, locator) {
        value = withContext(Dispatchers.IO) {
            if (locator.startsWith("content://")) {
                runCatching {
                    context.contentResolver.query(
                        Uri.parse(locator),
                        arrayOf(
                            android.provider.MediaStore.MediaColumns.DISPLAY_NAME,
                            android.provider.MediaStore.MediaColumns.SIZE,
                            android.provider.MediaStore.MediaColumns.DATE_MODIFIED,
                            android.provider.MediaStore.MediaColumns.MIME_TYPE,
                        ),
                        null, null, null,
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            FileEntry(
                                name = cursor.getString(0) ?: name,
                                locator = locator,
                                isDirectory = false,
                                providerId = providerId,
                                sizeBytes = if (!cursor.isNull(1)) cursor.getLong(1) else null,
                                lastModifiedMillis = if (!cursor.isNull(2)) cursor.getLong(2).times(1000) else null,
                                mimeType = cursor.getString(3),
                            )
                        } else null
                    }
                }.getOrNull()
            } else {
                graph.providerFor(providerId).getMetadata(locator).valueOrNull()
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        FtSubHeader(
            title = name,
            subtitle = metadata?.let { entry ->
                listOfNotNull(
                    entry.sizeBytes?.let { SizeFormat.format(it) },
                    entry.lastModifiedMillis?.let { formatDateTime(it) },
                ).joinToString(" · ")
            },
            onBack = onBack,
            actions = {
                FtCircleIconButton(icon = FtIcons.Refresh, contentDescription = "Rotate", onClick = { rotation = (rotation + 90) % 360 })
                Spacer(Modifier.width(FtSpacing.xs))
                FtCircleIconButton(
                    icon = FtIcons.Share,
                    contentDescription = "Share image",
                    onClick = {
                        val entry = metadata ?: FileEntry(name = name, locator = locator, isDirectory = false, providerId = providerId)
                        FileIntents.share(context, entry, null) { error = it }
                    },
                )
            },
        )

        Box(
            modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.96f)),
            contentAlignment = Alignment.Center,
        ) {
            val currentBitmap = bitmap
            when {
                currentBitmap != null -> {
                    val density = LocalDensity.current
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(locator) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    scale = (scale * zoom).coerceIn(0.8f, 6f)
                                    offset += pan
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            bitmap = currentBitmap.asImageBitmap(),
                            contentDescription = name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    translationX = offset.x
                                    translationY = offset.y
                                    rotationZ = rotation.toFloat()
                                },
                        )
                    }
                    Column(
                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(FtSpacing.md),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            "${currentBitmap.width} × ${currentBitmap.height}px · sampled decode for safe viewing",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f),
                        )
                        Spacer(Modifier.size(FtSpacing.xs))
                        Row {
                            FtCircleIconButton(icon = FtIcons.Close, contentDescription = "Fit to screen", onClick = { scale = 1f; offset = Offset.Zero })
                            Spacer(Modifier.width(FtSpacing.sm))
                            Text(
                                "${(scale * 100).toInt()}%",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                modifier = Modifier.align(Alignment.CenterVertically),
                            )
                            Spacer(Modifier.width(FtSpacing.sm))
                            FtCircleIconButton(icon = FtIcons.Plus, contentDescription = "Zoom in", onClick = { scale = (scale * 1.4f).coerceAtMost(6f) })
                        }
                    }
                    @Suppress("UNUSED_EXPRESSION")
                    density
                }
                error != null -> FtEmptyState(
                    icon = FtIcons.Warning,
                    title = "Couldn't display this image",
                    message = error ?: "The image could not be decoded.",
                    actionLabel = "Go back",
                    onAction = onBack,
                )
                else -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = scheme.primary)
                        Spacer(Modifier.size(FtSpacing.md))
                        Text("Decoding image…", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f))
                    }
                }
            }
        }
    }
}

/**
 * Internal PDF viewer on Android's PdfRenderer: continuous page scroll with
 * lazily rendered pages, page indicator and zoom widths. Password-protected
 * or unsupported files fail with an honest message (no text layer claims).
 */
@Composable
fun PdfViewerScreen(
    graph: AppGraph,
    locator: String,
    providerId: String,
    name: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var zoomIndex by remember(locator) { mutableIntStateOf(0) }
    val zoomLevels = remember { listOf(1f, 1.25f, 1.5f, 2f) }

    var renderer by remember(locator) { mutableStateOf<PdfRenderer?>(null) }
    var pageCount by remember(locator) { mutableIntStateOf(0) }
    var error by remember(locator) { mutableStateOf<String?>(null) }
    var loaded by remember(locator) { mutableStateOf(false) }
    val pageCache = remember(locator) { mutableStateMapOf<Int, Bitmap>() }

    DisposableEffect(locator) {
        var createdRenderer: PdfRenderer? = null
        var fd: ParcelFileDescriptor? = null
        scope.launch(Dispatchers.IO) {
            try {
                fd = if (locator.startsWith("content://")) {
                    context.contentResolver.openFileDescriptor(Uri.parse(locator), "r")
                } else {
                    ParcelFileDescriptor.open(File(locator), ParcelFileDescriptor.MODE_READ_ONLY)
                }
                val descriptor = fd ?: throw IllegalStateException("Android could not open this PDF")
                createdRenderer = PdfRenderer(descriptor)
                withContext(Dispatchers.Main) {
                    renderer = createdRenderer
                    pageCount = createdRenderer?.pageCount ?: 0
                    loaded = true
                    if ((createdRenderer?.pageCount ?: 0) == 0) {
                        error = "This PDF has no pages Android can render."
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    loaded = true
                    error = "Android's PDF renderer could not open this file. It may be password-protected or damaged."
                }
            }
        }
        onDispose {
            runCatching { createdRenderer?.close() }
            runCatching { fd?.close() }
        }
    }

    val currentPage = listState.firstVisibleItemIndex + 1

    Column(modifier = Modifier.fillMaxSize()) {
        FtSubHeader(
            title = name,
            subtitle = if (loaded && error == null) "Page $currentPage of $pageCount" else "PDF document",
            onBack = onBack,
            actions = {
                FtCircleIconButton(
                    icon = FtIcons.Close,
                    contentDescription = "Zoom out",
                    onClick = { if (zoomIndex > 0) zoomIndex-- },
                )
                Spacer(Modifier.width(FtSpacing.xs))
                FtCircleIconButton(
                    icon = FtIcons.Plus,
                    contentDescription = "Zoom in",
                    onClick = { if (zoomIndex < zoomLevels.lastIndex) zoomIndex++ },
                )
                Spacer(Modifier.width(FtSpacing.xs))
                FtCircleIconButton(
                    icon = FtIcons.Share,
                    contentDescription = "Share PDF",
                    onClick = {
                        val entry = FileEntry(name = name, locator = locator, isDirectory = false, providerId = providerId, mimeType = "application/pdf")
                        FileIntents.share(context, entry, null) { error = it }
                    },
                )
            },
        )

        when {
            error != null -> Box(modifier = Modifier.fillMaxSize().padding(FtSpacing.md), contentAlignment = Alignment.Center) {
                FtEmptyState(
                    icon = FtIcons.Warning,
                    title = "Couldn't open this PDF",
                    message = error ?: "",
                    actionLabel = "Go back",
                    onAction = onBack,
                )
            }
            !loaded -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = scheme.primary)
                    Spacer(Modifier.size(FtSpacing.md))
                    Text("Opening PDF…", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
            }
            renderer == null -> Unit
            else -> {
                val activeRenderer = renderer!!
                val density = LocalDensity.current
                LazyColumn(
                    state = listState,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(FtSpacing.md),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(FtSpacing.md),
                    modifier = Modifier.fillMaxSize().background(scheme.surfaceVariant.copy(alpha = 0.5f)),
                ) {
                    items(pageCount, key = { it }) { page ->
                        val zoom = zoomLevels[zoomIndex]
                        var pageBitmap by remember(page, zoomIndex) { mutableStateOf(pageCache[page]) }
                        LaunchedEffect(page, zoomIndex, activeRenderer) {
                            if (pageBitmap == null) {
                                pageBitmap = withContext(Dispatchers.IO) {
                                    runCatching {
                                        activeRenderer.openPage(page).use { pdfPage ->
                                            val widthPx = (with(density) { 400.dp.toPx() } * zoom).toInt().coerceAtLeast(320)
                                            val ratio = pdfPage.height.toFloat() / pdfPage.width.toFloat().coerceAtLeast(1f)
                                            val heightPx = (widthPx * ratio).toInt().coerceAtLeast(1)
                                            val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
                                            bitmap.eraseColor(android.graphics.Color.WHITE)
                                            pdfPage.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                            bitmap
                                        }
                                    }.getOrNull()
                                }
                                pageBitmap?.let { pageCache[page] = it }
                            }
                        }
                        FtCard(contentPadding = FtSpacing.xs) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                val bmp = pageBitmap
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Page ${page + 1}",
                                        contentScale = ContentScale.FillWidth,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                } else {
                                    Box(modifier = Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(color = scheme.primary)
                                    }
                                }
                                Text(
                                    "Page ${page + 1}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = FtSpacing.xs),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    @Suppress("UNUSED_EXPRESSION")
    Providers.FILE
    @Suppress("UNUSED_EXPRESSION")
    EntryOpener
}
