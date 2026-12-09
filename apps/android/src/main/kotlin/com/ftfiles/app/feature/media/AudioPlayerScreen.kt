package com.ftfiles.app.feature.media

import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ftfiles.app.data.AppGraph
import com.ftfiles.app.ui.common.FtSubHeader
import com.ftfiles.app.ui.common.rememberFileThumbnail
import com.ftfiles.core.model.FileCategory
import com.ftfiles.core.model.FileEntry
import com.ftfiles.core.model.FileTypes
import com.ftfiles.core.model.Providers
import com.ftfiles.designsystem.components.FtCircleIconButton
import com.ftfiles.designsystem.components.FtEmptyState
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtRadii
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.storage.MediaStoreCatalog
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class RepeatMode { OFF, ALL, ONE }

private fun formatAudioTime(millis: Long): String {
    val totalSeconds = (millis / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}

/**
 * Built-in music player: folder/media-library playlist with shuffle/repeat,
 * seek, speed, embedded artwork + ID3 metadata and a queue sheet.
 * Playback runs while this screen is open; a background media service with
 * lock-screen controls is the next milestone slice (documented honestly).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioPlayerScreen(
    graph: AppGraph,
    locator: String,
    providerId: String,
    name: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()

    val queueState = produceState<List<FileEntry>>(
        initialValue = listOf(FileEntry(name = name, locator = locator, isDirectory = false, providerId = providerId)),
        locator,
    ) {
        value = withContext(Dispatchers.IO) { loadAudioSiblings(context, graph, locator, providerId, name) }
    }
    val queue = queueState.value
    var queueIndex by remember(locator) { mutableIntStateOf(queue.indexOfFirst { it.locator == locator }.coerceAtLeast(0)) }
    LaunchedEffect(queue) {
        val found = queue.indexOfFirst { it.locator == locator }
        if (found >= 0 && queue.size > 1) queueIndex = found
    }
    val currentEntry = queue.getOrNull(queueIndex) ?: FileEntry(name = name, locator = locator, isDirectory = false, providerId = providerId)

    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var prepared by remember(locator) { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var error by remember { mutableStateOf<String?>(null) }
    var scrubbing by remember { mutableStateOf(false) }
    var scrubValue by remember { mutableFloatStateOf(0f) }
    var speed by remember { mutableFloatStateOf(1f) }
    var shuffle by remember { mutableStateOf(false) }
    var repeatMode by remember { mutableStateOf(RepeatMode.OFF) }
    var showQueue by remember { mutableStateOf(false) }

    val artwork by rememberFileThumbnail(context, currentEntry, maxPx = 512)

    val metadataState = produceState<Triple<String?, String?, Long?>?>(initialValue = null, currentEntry.locator) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val retriever = MediaMetadataRetriever()
                try {
                    if (currentEntry.locator.startsWith("content://")) {
                        retriever.setDataSource(context, Uri.parse(currentEntry.locator))
                    } else {
                        val file = File(currentEntry.locator)
                        if (!file.exists()) return@runCatching null
                        retriever.setDataSource(file.absolutePath)
                    }
                    Triple(
                        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE),
                        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST),
                        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull(),
                    )
                } finally {
                    runCatching { retriever.release() }
                }
            }.getOrNull()
        }
    }
    val trackTitle = metadataState.value?.first?.takeIf { it.isNotBlank() } ?: currentEntry.name
    val trackArtist = metadataState.value?.second?.takeIf { it.isNotBlank() }

    fun loadItem(index: Int, autoplay: Boolean) {
        val entry = queue.getOrNull(index) ?: return
        queueIndex = index
        error = null
        prepared = false
        isPlaying = false
        positionMs = 0L
        durationMs = 0L
        val mp = player ?: return
        runCatching {
            mp.reset()
            if (entry.locator.startsWith("content://")) {
                mp.setDataSource(context, Uri.parse(entry.locator))
            } else {
                mp.setDataSource(entry.locator)
            }
            runCatching { mp.playbackParams = PlaybackParams().setSpeed(speed) }
            mp.prepareAsync()
            if (autoplay) { /* start on prepared */ }
        }.onFailure { error = "Could not open this audio file: ${it.message}" }
    }

    fun nextIndex(): Int {
        if (queue.size <= 1) return queueIndex
        return if (shuffle) {
            var candidate = queue.indices.random()
            if (candidate == queueIndex && queue.size > 1) candidate = (candidate + 1) % queue.size
            candidate
        } else {
            (queueIndex + 1) % queue.size
        }
    }

    fun playNext(userInitiated: Boolean) {
        if (queue.size <= 1) return
        val atEnd = queueIndex >= queue.lastIndex
        if (atEnd && !shuffle && repeatMode == RepeatMode.OFF && !userInitiated) {
            isPlaying = false
            return
        }
        loadItem(nextIndex(), autoplay = true)
    }

    DisposableEffect(Unit) {
        val created = MediaPlayer()
        player = created
        created.setOnPreparedListener { mp ->
            prepared = true
            durationMs = mp.duration.toLong().coerceAtLeast(0)
            positionMs = 0L
            runCatching {
                mp.start()
                isPlaying = true
            }
        }
        created.setOnCompletionListener {
            when (repeatMode) {
                RepeatMode.ONE -> {
                    runCatching {
                        it.seekTo(0)
                        it.start()
                        isPlaying = true
                    }
                }
                RepeatMode.ALL -> playNext(userInitiated = false)
                RepeatMode.OFF -> if (shuffle || queueIndex < queue.lastIndex) playNext(userInitiated = false) else isPlaying = false
            }
        }
        created.setOnErrorListener { _, what, extra ->
            error = "This audio file could not be played (error $what/$extra). Its codec may be unsupported on this device."
            isPlaying = false
            true
        }
        loadItem(queueIndex, autoplay = true)
        onDispose {
            runCatching { created.stop() }
            runCatching { created.release() }
            player = null
        }
    }

    LaunchedEffect(prepared, isPlaying) {
        if (prepared && isPlaying) {
            while (true) {
                delay(400)
                val mp = player ?: break
                runCatching {
                    positionMs = mp.currentPosition.toLong()
                    if (mp.duration > 0) durationMs = mp.duration.toLong()
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        FtSubHeader(
            title = "Now playing",
            subtitle = if (queue.size > 1) "${queueIndex + 1} of ${queue.size} · plays while this screen is open" else "Plays while this screen is open",
            onBack = onBack,
        )

        if (error != null) {
            Box(modifier = Modifier.fillMaxSize().padding(FtSpacing.md), contentAlignment = Alignment.Center) {
                FtEmptyState(
                    icon = FtIcons.Warning,
                    title = "Couldn't play this audio",
                    message = error ?: "",
                    actionLabel = "Go back",
                    onAction = onBack,
                )
            }
            return@Column
        }

        Column(
            modifier = Modifier.fillMaxSize().padding(FtSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(FtSpacing.lg),
        ) {
            Box(
                modifier = Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(FtRadii.hero))
                    .background(scheme.surfaceVariant.copy(alpha = 0.6f)),
                contentAlignment = Alignment.Center,
            ) {
                val art = artwork
                if (art != null) {
                    Image(
                        bitmap = art.asImageBitmap(),
                        contentDescription = "Artwork for $trackTitle",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(FtIcons.Music, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(84.dp))
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text(
                    trackTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    color = scheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (trackArtist != null) {
                    Text(trackArtist, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(formatAudioTime(if (scrubbing) scrubValue.toLong() else positionMs), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                Spacer(Modifier.width(FtSpacing.sm))
                Slider(
                    value = if (scrubbing) scrubValue else positionMs.toFloat(),
                    onValueChange = { value ->
                        scrubbing = true
                        scrubValue = value
                    },
                    onValueChangeFinished = {
                        player?.let { mp -> runCatching { mp.seekTo(scrubValue.toInt()); positionMs = scrubValue.toLong() } }
                        scrubbing = false
                    },
                    valueRange = 0f..durationMs.toFloat().coerceAtLeast(1f),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(FtSpacing.sm))
                Text(formatAudioTime(durationMs), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FtCircleIconButton(
                    icon = FtIcons.Refresh,
                    contentDescription = "Shuffle ${if (shuffle) "on" else "off"}",
                    onClick = { shuffle = !shuffle },
                    tint = if (shuffle) scheme.primary else scheme.onSurfaceVariant,
                    containerColor = if (shuffle) scheme.primary.copy(alpha = 0.16f) else scheme.surfaceVariant.copy(alpha = 0.6f),
                )
                FtCircleIconButton(
                    icon = FtIcons.Back,
                    contentDescription = "Previous track",
                    onClick = {
                        val mp = player
                        if (mp != null && positionMs > 3000) {
                            runCatching { mp.seekTo(0); positionMs = 0 }
                        } else if (queue.size > 1) {
                            loadItem((queueIndex - 1 + queue.size) % queue.size, autoplay = true)
                        }
                    },
                    containerColor = scheme.surfaceVariant.copy(alpha = 0.6f),
                )
                Box(
                    modifier = Modifier.size(72.dp).clip(RoundedCornerShape(percent = 50))
                        .background(scheme.primary)
                        .clickable {
                            val mp = player ?: return@clickable
                            runCatching {
                                if (mp.isPlaying) {
                                    mp.pause()
                                    isPlaying = false
                                } else {
                                    if (positionMs >= durationMs && durationMs > 0) mp.seekTo(0)
                                    mp.start()
                                    isPlaying = true
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (isPlaying) FtIcons.Pause else FtIcons.Play,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = scheme.onPrimary,
                        modifier = Modifier.size(34.dp),
                    )
                }
                FtCircleIconButton(
                    icon = FtIcons.ChevronRight,
                    contentDescription = "Next track",
                    onClick = { playNext(userInitiated = true) },
                    containerColor = scheme.surfaceVariant.copy(alpha = 0.6f),
                )
                FtCircleIconButton(
                    icon = FtIcons.Refresh,
                    contentDescription = "Repeat ${repeatMode.name.lowercase()}",
                    onClick = {
                        repeatMode = when (repeatMode) {
                            RepeatMode.OFF -> RepeatMode.ALL
                            RepeatMode.ALL -> RepeatMode.ONE
                            RepeatMode.ONE -> RepeatMode.OFF
                        }
                    },
                    tint = if (repeatMode != RepeatMode.OFF) scheme.primary else scheme.onSurfaceVariant,
                    containerColor = if (repeatMode != RepeatMode.OFF) scheme.primary.copy(alpha = 0.16f) else scheme.surfaceVariant.copy(alpha = 0.6f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${speed}x",
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.onSurface,
                    modifier = Modifier.clip(RoundedCornerShape(FtRadii.control))
                        .background(scheme.surfaceVariant.copy(alpha = 0.7f))
                        .clickable {
                            val speeds = listOf(0.5f, 1f, 1.25f, 1.5f, 2f)
                            val next = speeds[(speeds.indexOf(speed) + 1).coerceAtMost(speeds.lastIndex)]
                            speed = next
                            runCatching { player?.playbackParams = PlaybackParams().setSpeed(next) }
                        }
                        .padding(horizontal = FtSpacing.md, vertical = FtSpacing.sm),
                )
                Text(
                    when (repeatMode) {
                        RepeatMode.OFF -> "Repeat off"
                        RepeatMode.ALL -> "Repeat all"
                        RepeatMode.ONE -> "Repeat one"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
                Text(
                    "Queue (${queue.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.primary,
                    modifier = Modifier.clip(RoundedCornerShape(FtRadii.control))
                        .clickable { showQueue = true }
                        .padding(horizontal = FtSpacing.md, vertical = FtSpacing.sm),
                )
            }

            if (!prepared) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = scheme.primary, strokeWidth = 2.dp)
                    Spacer(Modifier.width(FtSpacing.sm))
                    Text("Preparing audio…", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
            }
        }
    }

    if (showQueue) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { showQueue = false }, sheetState = sheetState) {
            Column(modifier = Modifier.padding(FtSpacing.lg)) {
                Text("Queue", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                Spacer(Modifier.height(FtSpacing.sm))
                LazyColumn(modifier = Modifier.height(380.dp)) {
                    itemsIndexed(queue, key = { _, entry -> entry.locator }) { index, entry ->
                        val isCurrent = index == queueIndex
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(FtRadii.control))
                                .background(if (isCurrent) scheme.primary.copy(alpha = 0.14f) else androidx.compose.ui.graphics.Color.Transparent)
                                .clickable {
                                    showQueue = false
                                    loadItem(index, autoplay = true)
                                }
                                .padding(horizontal = FtSpacing.sm, vertical = FtSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${index + 1}",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isCurrent) scheme.primary else scheme.onSurfaceVariant,
                                modifier = Modifier.width(28.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.name, style = MaterialTheme.typography.bodyLarge, color = if (isCurrent) scheme.primary else scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (isCurrent) {
                                Icon(FtIcons.Music, contentDescription = "Now playing", tint = scheme.primary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(FtSpacing.xl))
            }
        }
    }
}

private suspend fun loadAudioSiblings(
    context: android.content.Context,
    graph: AppGraph,
    locator: String,
    providerId: String,
    name: String,
): List<FileEntry> = withContext(Dispatchers.IO) {
    val self = FileEntry(name = name, locator = locator, isDirectory = false, providerId = providerId)
    runCatching {
        when {
            providerId == Providers.MEDIA_STORE || locator.startsWith("content://com.android.providers.media") -> {
                val all = MediaStoreCatalog.list(context, FileCategory.AUDIO, limit = 1000)
                if (all.any { it.locator == locator }) all else listOf(self) + all
            }
            providerId == Providers.SAF_TREE || locator.startsWith("content://com.android.externalstorage") -> {
                val uri = Uri.parse(locator)
                val docId = android.provider.DocumentsContract.getDocumentId(uri)
                val parentId = if (docId.contains('/')) docId.substringBeforeLast('/') else docId
                val parentUri = android.provider.DocumentsContract.buildDocumentUriUsingTree(uri, parentId)
                val siblings = graph.providerFor(Providers.SAF_TREE)
                    .listChildren(parentUri.toString()).valueOrNull()
                    ?.filter { !it.isDirectory && FileTypes.categoryFor(it.name, it.mimeType) == FileCategory.AUDIO }
                    ?.sortedBy { it.name.lowercase() }.orEmpty()
                if (siblings.any { it.locator == locator }) siblings else listOf(self) + siblings
            }
            else -> {
                val parent = File(locator).parentFile ?: return@runCatching listOf(self)
                val siblings = parent.listFiles()
                    ?.filter { it.isFile && FileTypes.categoryFor(it.name) == FileCategory.AUDIO }
                    ?.sortedBy { it.name.lowercase() }
                    ?.map { file ->
                        FileEntry(
                            name = file.name,
                            locator = file.absolutePath,
                            isDirectory = false,
                            providerId = Providers.FILE,
                            sizeBytes = file.length(),
                            lastModifiedMillis = file.lastModified().takeIf { it > 0 },
                            mimeType = FileTypes.mimeForExtension(FileTypes.extensionOf(file.name)),
                            parentLocator = file.parent,
                        )
                    }.orEmpty()
                if (siblings.any { it.locator == locator }) siblings else listOf(self) + siblings
            }
        }
    }.getOrDefault(listOf(self))
}
