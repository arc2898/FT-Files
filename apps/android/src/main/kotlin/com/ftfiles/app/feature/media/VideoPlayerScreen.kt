package com.ftfiles.app.feature.media

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.res.Configuration
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.media.audiofx.Equalizer
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Rational
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.ftfiles.app.data.AppGraph
import com.ftfiles.app.ui.common.FtSubHeader
import com.ftfiles.core.model.FileEntry
import com.ftfiles.core.model.FileTypes
import com.ftfiles.core.model.Providers
import com.ftfiles.core.model.StorageResult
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

private fun formatPlayerTime(millis: Long): String {
    val totalSeconds = (millis / 1000).coerceAtLeast(0)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
}

private data class SubtitleCue(val startMs: Long, val endMs: Long, val text: String)

private fun parseSubtitles(content: String): List<SubtitleCue> {
    val cues = mutableListOf<SubtitleCue>()
    val blocks = content.replace("\r\n", "\n").split(Regex("\n\\s*\n"))
    for (block in blocks) {
        val lines = block.lines().filter { it.isNotBlank() }
        val timingLine = lines.firstOrNull { it.contains("-->") } ?: continue
        val parts = timingLine.split("-->").map { it.trim() }
        if (parts.size != 2) continue
        fun parseTs(raw: String): Long? {
            val cleaned = raw.split(" ").first()
            val millis = cleaned.substringAfterLast('.', cleaned).takeIf { cleaned.contains('.') }?.toLongOrNull() ?: 0L
            val hms = cleaned.substringBefore('.').split(":").mapNotNull { it.toLongOrNull() }
            return when (hms.size) {
                3 -> ((hms[0] * 60 + hms[1]) * 60 + hms[2]) * 1000 + millis
                2 -> (hms[0] * 60 + hms[1]) * 1000 + millis
                else -> null
            }
        }
        val start = parseTs(parts[0]) ?: continue
        val end = parseTs(parts[1]) ?: continue
        val textLines = lines.dropWhile { !it.contains("-->") }.drop(1)
        val text = textLines.joinToString("\n").replace(Regex("<[^>]+>"), "").trim()
        if (text.isNotBlank()) cues += SubtitleCue(start, end, text)
    }
    return cues.sortedBy { it.startMs }
}

private data class VideoTrackOption(val index: Int, val label: String, val isAudio: Boolean, val isVideo: Boolean, val isSubtitle: Boolean)

/**
 * Independent FT-Files video player: custom glass controls, playlist with
 * next/previous (audio/subtitle selection maintained across items), seek,
 * speed, external subtitle loading, embedded-track selection, equalizer,
 * brightness/volume edge gestures, double-tap 10s skip, rotation lock and
 * picture-in-picture. Engine: platform MediaPlayer today (LibVLC later).
 */
@Composable
fun VideoPlayerScreen(
    graph: GraphHolder,
    locator: String,
    providerId: String,
    name: String,
    onBack: () -> Unit,
) {
    VideoPlayerScreenImpl(graph, locator, providerId, name, onBack)
}

// Thin alias so call sites read naturally across the media package.
typealias GraphHolder = AppGraph

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VideoPlayerScreenImpl(
    graph: AppGraph,
    locator: String,
    providerId: String,
    name: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()

    val queueState = produceState<List<FileEntry>>(
        initialValue = listOf(FileEntry(name = name, locator = locator, isDirectory = false, providerId = providerId)),
        locator,
    ) {
        value = withContext(Dispatchers.IO) { loadVideoSiblings(context, graph, locator, providerId, name) }
    }
    val queue = queueState.value
    var queueIndex by remember(locator) { mutableIntStateOf(queue.indexOfFirst { it.locator == locator }.coerceAtLeast(0)) }
    LaunchedEffect(queue) {
        val found = queue.indexOfFirst { it.locator == locator }
        if (found >= 0 && queueIndex != found && queue.size > 1) queueIndex = found
    }
    val currentEntry = queue.getOrNull(queueIndex) ?: FileEntry(name = name, locator = locator, isDirectory = false, providerId = providerId)

    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var prepared by remember(locator) { mutableStateOf(false) }
    var isPlaying by remember(locator) { mutableStateOf(false) }
    var positionMs by remember(locator) { mutableLongStateOf(0L) }
    var durationMs by remember(locator) { mutableLongStateOf(0L) }
    var error by remember(locator) { mutableStateOf<String?>(null) }
    var showControls by remember(locator) { mutableStateOf(true) }
    var scrubbing by remember(locator) { mutableStateOf(false) }
    var scrubValue by remember(locator) { mutableFloatStateOf(0f) }
    var speed by remember(locator) { mutableFloatStateOf(1f) }
    var fullscreen by remember(locator) { mutableStateOf(false) }
    var lockedOrientation by remember(locator) { mutableStateOf<Int?>(null) }
    var tracks by remember(locator) { mutableStateOf<List<VideoTrackOption>>(emptyList()) }
    var selectedAudioTrack by remember(locator) { mutableStateOf<Int?>(null) }
    var selectedVideoTrack by remember(locator) { mutableStateOf<Int?>(null) }
    var subtitleCues by remember(locator) { mutableStateOf<List<SubtitleCue>>(emptyList()) }
    var subtitleName by remember(locator) { mutableStateOf<String?>(null) }
    var showTrackSheet by remember { mutableStateOf(false) }
    var showEqSheet by remember { mutableStateOf(false) }
    var equalizer by remember { mutableStateOf<Equalizer?>(null) }
    var eqBands by remember { mutableStateOf<List<Int>>(emptyList()) }
    var hudText by remember { mutableStateOf<String?>(null) }

    fun applyFullscreen(value: Boolean) {
        fullscreen = value
        val window = activity?.window ?: return
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        if (value) {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            activity.requestedOrientation = lockedOrientation ?: android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
            WindowCompat.setDecorFitsSystemWindows(window, true)
            activity.requestedOrientation = lockedOrientation ?: android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    fun loadItem(index: Int, autoplay: Boolean) {
        val entry = queue.getOrNull(index) ?: return
        queueIndex = index
        error = null
        prepared = false
        isPlaying = false
        positionMs = 0L
        durationMs = 0L
        tracks = emptyList()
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
            if (autoplay) { /* start happens in OnPrepared */ }
        }.onFailure { error = "Could not open this video: ${it.message}" }
    }

    fun playNext(autoAdvance: Boolean) {
        if (queue.size <= 1) return
        val nextIndex = if (autoAdvance && queueIndex >= queue.lastIndex) {
            if (queue.size > 1) 0 else queueIndex
        } else {
            (queueIndex + 1).coerceAtMost(queue.lastIndex)
        }
        if (nextIndex != queueIndex || autoAdvance) loadItem(nextIndex, autoplay = true)
    }

    fun playPrevious() {
        if (queue.size <= 1) return
        val mp = player
        if (mp != null && positionMs > 3000) {
            runCatching { mp.seekTo(0); positionMs = 0 }
            return
        }
        loadItem((queueIndex - 1).coerceAtLeast(0), autoplay = isPlaying)
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { equalizer?.release() }
            runCatching { player?.stop() }
            runCatching { player?.release() }
            player = null
            activity?.window?.let { window ->
                WindowInsetsControllerCompat(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
                WindowCompat.setDecorFitsSystemWindows(window, true)
                window.attributes = window.attributes.apply { screenBrightness = -1f }
            }
            activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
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
    LaunchedEffect(isPlaying, showControls) {
        if (isPlaying && showControls) {
            delay(3_500)
            showControls = false
        }
    }
    LaunchedEffect(hudText) {
        if (hudText != null) {
            delay(900)
            hudText = null
        }
    }

    val subtitlePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.readBytes()?.toString(Charsets.UTF_8) ?: ""
                val cues = parseSubtitles(text)
                var pickedName = uri.lastPathSegment ?: "Subtitles"
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) pickedName = cursor.getString(0) ?: pickedName
                }
                withContext(Dispatchers.Main) {
                    subtitleCues = cues
                    subtitleName = pickedName
                    hudText = if (cues.isEmpty()) "No cues parsed from that file" else "Subtitles: $pickedName (${cues.size} cues)"
                }
            }
        }
    }

    // Auto-load a same-basename .srt/.vtt sidecar when it exists (file provider).
    LaunchedEffect(currentEntry.locator) {
        if (subtitleCues.isNotEmpty()) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            val base = currentEntry.locator.substringBeforeLast('.', "")
            val candidates = listOf("$base.srt", "$base.vtt")
            for (candidate in candidates) {
                val file = File(candidate)
                if (file.exists() && file.isFile) {
                    runCatching {
                        val cues = parseSubtitles(file.readText(Charsets.UTF_8))
                        if (cues.isNotEmpty()) {
                            withContext(Dispatchers.Main) {
                                subtitleCues = cues
                                subtitleName = file.name
                            }
                        }
                    }
                    break
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        if (!fullscreen) {
            FtSubHeader(
                title = currentEntry.name,
                subtitle = buildString {
                    if (queue.size > 1) append("${queueIndex + 1} of ${queue.size} · ")
                    append(formatPlayerTime(durationMs))
                },
                onBack = onBack,
                actions = {
                    FtCircleIconButton(
                        icon = FtIcons.OpenExternal,
                        contentDescription = "Fullscreen",
                        onClick = { applyFullscreen(true) },
                        containerColor = Color.White.copy(alpha = 0.12f),
                        tint = Color.White,
                    )
                },
            )
        }

        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            AndroidView(
                factory = { ctx ->
                    SurfaceView(ctx).also { surfaceView ->
                        surfaceView.holder.addCallback(object : SurfaceHolder.Callback {
                            override fun surfaceCreated(holder: SurfaceHolder) {
                                if (player != null) {
                                    runCatching { player?.setDisplay(holder) }
                                    return
                                }
                                val mp = MediaPlayer()
                                player = mp
                                mp.setDisplay(holder)
                                mp.setOnPreparedListener { preparedMp ->
                                    prepared = true
                                    durationMs = preparedMp.duration.toLong().coerceAtLeast(0)
                                    positionMs = 0L
                                    // Track discovery + maintained selections across playlist items.
                                    runCatching {
                                        val infos = preparedMp.trackInfo ?: emptyArray()
                                        val options = infos.mapIndexed { idx, info ->
                                            VideoTrackOption(
                                                index = idx,
                                                label = describeTrack(info, idx),
                                                isAudio = info.trackType == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO,
                                                isVideo = info.trackType == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_VIDEO,
                                                isSubtitle = info.trackType == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_TIMEDTEXT ||
                                                    info.trackType == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_SUBTITLE,
                                            )
                                        }
                                        tracks = options
                                        selectedAudioTrack?.let { sel ->
                                            options.firstOrNull { it.isAudio && it.index == sel }?.let { preparedMp.selectTrack(sel) }
                                        }
                                        selectedVideoTrack?.let { sel ->
                                            options.firstOrNull { it.isVideo && it.index == sel }?.let { preparedMp.selectTrack(sel) }
                                        }
                                        // Equalizer bound to this player's session.
                                        runCatching {
                                            equalizer?.release()
                                            val eq = Equalizer(0, preparedMp.audioSessionId)
                                            eq.enabled = true
                                            equalizer = eq
                                            eqBands = (0 until eq.numberOfBands).map { band ->
                                                eq.getBandLevel(band.toShort()).toInt()
                                            }
                                        }
                                    }
                                    runCatching {
                                        preparedMp.start()
                                        isPlaying = true
                                    }
                                }
                                mp.setOnCompletionListener {
                                    isPlaying = false
                                    positionMs = durationMs
                                    showControls = true
                                    if (queue.size > 1) playNext(autoAdvance = true)
                                }
                                mp.setOnErrorListener { _, what, extra ->
                                    error = "This video could not be played (error $what/$extra). Its codec may be unsupported on this device."
                                    isPlaying = false
                                    true
                                }
                                loadItem(queueIndex, autoplay = true)
                            }

                            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit

                            override fun surfaceDestroyed(holder: SurfaceHolder) {
                                if (prepared) runCatching { player?.setDisplay(null) }
                            }
                        })
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )

            // Gesture zones: left = brightness, right = volume, double-tap sides = ±10s.
            if (prepared && error == null) {
                val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager }
                Box(
                    modifier = Modifier.align(Alignment.CenterStart).fillMaxSize().width(140.dp)
                        .pointerInput(currentEntry.locator) {
                            detectVerticalDragGestures { change, dragAmount ->
                                change.consume()
                                val window = activity?.window ?: return@detectVerticalDragGestures
                                val current = window.attributes.screenBrightness.takeIf { it >= 0f } ?: 0.5f
                                val next = (current - dragAmount / 600f).coerceIn(0.05f, 1f)
                                window.attributes = window.attributes.apply { screenBrightness = next }
                                hudText = "Brightness ${(next * 100).toInt()}%"
                                showControls = true
                            }
                        },
                )
                Box(
                    modifier = Modifier.align(Alignment.CenterEnd).fillMaxSize().width(140.dp)
                        .pointerInput(currentEntry.locator) {
                            detectVerticalDragGestures { change, dragAmount ->
                                change.consume()
                                val max = audioManager.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
                                val currentVol = audioManager.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)
                                val delta = (-dragAmount / 30f).toInt()
                                val next = (currentVol + delta).coerceIn(0, max)
                                audioManager.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, next, 0)
                                hudText = "Volume ${(next * 100 / max.coerceAtLeast(1))}%"
                                showControls = true
                            }
                        },
                )
                Box(
                    modifier = Modifier.fillMaxSize()
                        .pointerInput(currentEntry.locator) {
                            detectTapGestures(
                                onTap = { showControls = !showControls },
                                onDoubleTap = { offset ->
                                    val mp = player ?: return@detectTapGestures
                                    val target = if (offset.x < size.width / 2f) {
                                        positionMs - 10_000
                                    } else {
                                        positionMs + 10_000
                                    }.coerceIn(0L, durationMs.coerceAtLeast(0L))
                                    runCatching { mp.seekTo(target.toInt()); positionMs = target }
                                    hudText = if (offset.x < size.width / 2f) "-10s" else "+10s"
                                },
                            )
                        },
                )
            }

            if (error != null) {
                Box(modifier = Modifier.fillMaxSize().padding(FtSpacing.md), contentAlignment = Alignment.Center) {
                    FtEmptyState(
                        icon = FtIcons.Warning,
                        title = "Couldn't play this video",
                        message = error ?: "",
                        actionLabel = "Go back",
                        onAction = onBack,
                    )
                }
            } else if (!prepared) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = scheme.primary)
                    Spacer(Modifier.height(FtSpacing.md))
                    Text("Preparing video…", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f))
                }
            }

            // Subtitle overlay
            val activeCue = subtitleCues.firstOrNull { positionMs in it.startMs..it.endMs }
            if (activeCue != null && showControls.not() || activeCue != null) {
                Box(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .padding(horizontal = FtSpacing.xl, vertical = if (showControls) 150.dp else FtSpacing.xl),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = activeCue.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(8.dp)).padding(horizontal = FtSpacing.sm, vertical = FtSpacing.xxs),
                    )
                }
            }

            if (hudText != null) {
                Box(
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = FtSpacing.xl)
                        .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(FtRadii.control))
                        .padding(horizontal = FtSpacing.md, vertical = FtSpacing.xs),
                ) {
                    Text(hudText ?: "", style = MaterialTheme.typography.labelLarge, color = Color.White)
                }
            }

            if (showControls && prepared && error == null) {
                Column(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(FtSpacing.md),
                ) {
                    // Center transport row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FtCircleIconButton(
                            icon = FtIcons.Back,
                            contentDescription = "Previous video",
                            onClick = { playPrevious() },
                            containerColor = Color.White.copy(alpha = 0.12f),
                            tint = Color.White,
                        )
                        Spacer(Modifier.width(FtSpacing.md))
                        Box(
                            modifier = Modifier.size(64.dp).clip(RoundedCornerShape(percent = 50))
                                .background(Color.Black.copy(alpha = 0.45f))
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
                                tint = Color.White,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        Spacer(Modifier.width(FtSpacing.md))
                        FtCircleIconButton(
                            icon = FtIcons.ChevronRight,
                            contentDescription = "Next video",
                            onClick = { playNext(autoAdvance = false) },
                            containerColor = Color.White.copy(alpha = 0.12f),
                            tint = Color.White,
                        )
                    }
                    Spacer(Modifier.height(FtSpacing.sm))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(formatPlayerTime(if (scrubbing) scrubValue.toLong() else positionMs), style = MaterialTheme.typography.bodySmall, color = Color.White)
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
                        Text(formatPlayerTime(durationMs), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ControlChip(label = "-10s") {
                                val target = (positionMs - 10_000).coerceAtLeast(0)
                                player?.let { runCatching { it.seekTo(target.toInt()); positionMs = target } }
                            }
                            Spacer(Modifier.width(FtSpacing.xs))
                            ControlChip(label = "+10s") {
                                val target = (positionMs + 10_000).coerceAtMost(durationMs)
                                player?.let { runCatching { it.seekTo(target.toInt()); positionMs = target } }
                            }
                            Spacer(Modifier.width(FtSpacing.xs))
                            ControlChip(label = "${speed}x") {
                                val speeds = listOf(0.5f, 1f, 1.25f, 1.5f, 2f)
                                val next = speeds[(speeds.indexOf(speed) + 1).coerceAtMost(speeds.lastIndex)]
                                speed = next
                                runCatching { player?.playbackParams = PlaybackParams().setSpeed(next) }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FtCircleIconButton(
                                icon = FtIcons.Document,
                                contentDescription = "Subtitles",
                                onClick = { subtitlePicker.launch(arrayOf("text/*", "application/x-subrip", "*/*")) },
                                containerColor = Color.White.copy(alpha = 0.12f),
                                tint = Color.White,
                            )
                            Spacer(Modifier.width(FtSpacing.xs))
                            FtCircleIconButton(
                                icon = FtIcons.Sliders,
                                contentDescription = "Tracks and equalizer",
                                onClick = { showTrackSheet = true },
                                containerColor = Color.White.copy(alpha = 0.12f),
                                tint = Color.White,
                            )
                            Spacer(Modifier.width(FtSpacing.xs))
                            FtCircleIconButton(
                                icon = FtIcons.Refresh,
                                contentDescription = if (fullscreen) "Exit fullscreen" else "Fullscreen",
                                onClick = { applyFullscreen(!fullscreen) },
                                containerColor = Color.White.copy(alpha = 0.12f),
                                tint = Color.White,
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = FtSpacing.xs),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ControlChip(label = if (lockedOrientation == android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE) "Rotate: Landscape" else if (lockedOrientation == android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT) "Rotate: Portrait" else "Rotate: Auto") {
                            lockedOrientation = when (lockedOrientation) {
                                android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT -> null
                                else -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                            }
                            activity?.requestedOrientation = lockedOrientation ?: android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                        }
                        ControlChip(label = "Pop-up (PiP)") {
                            enterPip(activity)
                        }
                        if (subtitleName != null) {
                            Text(
                                subtitleName ?: "",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.75f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showTrackSheet) {
        ModalBottomSheet(onDismissRequest = { showTrackSheet = false }) {
            Column(modifier = Modifier.padding(FtSpacing.lg)) {
                Text("Audio track", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                tracks.filter { it.isAudio }.forEach { track ->
                    TrackRow(label = track.label, selected = selectedAudioTrack == track.index) {
                        selectedAudioTrack = track.index
                        runCatching { player?.selectTrack(track.index) }
                        hudText = "Audio: ${track.label}"
                    }
                }
                if (tracks.none { it.isAudio }) {
                    Text("No alternate audio tracks reported.", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(FtSpacing.md))
                Text("Video track", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                tracks.filter { it.isVideo }.forEach { track ->
                    TrackRow(label = track.label, selected = selectedVideoTrack == track.index) {
                        selectedVideoTrack = track.index
                        runCatching { player?.selectTrack(track.index) }
                        hudText = "Video: ${track.label}"
                    }
                }
                if (tracks.none { it.isVideo }) {
                    Text("No alternate video tracks reported.", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(FtSpacing.md))
                Text("Subtitles", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                Text(
                    subtitleName?.let { "External: $it (${subtitleCues.size} cues)" } ?: "No external subtitles loaded — tap the document button to pick an .srt/.vtt file.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(FtSpacing.md))
                Text("Equalizer", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                val eq = equalizer
                if (eq == null) {
                    Text("Equalizer unavailable for this playback session.", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                } else {
                    val presets = (0 until eq.numberOfPresets).map { presetEq ->
                        runCatching { eq.getPresetName(presetEq.toShort()) }.getOrNull() ?: "Preset $presetEq"
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(FtSpacing.xs)) {
                        presets.take(5).forEachIndexed { index, preset ->
                            ControlChip(label = preset) {
                                runCatching {
                                    eq.usePreset(index.toShort())
                                    eqBands = (0 until eq.numberOfBands).map { band -> eq.getBandLevel(band.toShort()).toInt() }
                                }
                            }
                        }
                    }
                    eqBands.forEachIndexed { bandIndex, level ->
                        val range = runCatching { eq.bandLevelRange }.getOrNull()
                        val min = range?.getOrNull(0)?.toInt() ?: -1500
                        val max = range?.getOrNull(1)?.toInt() ?: 1500
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Band ${bandIndex + 1}", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, modifier = Modifier.width(64.dp))
                            Slider(
                                value = level.toFloat(),
                                onValueChange = { value ->
                                    val newLevel = value.toInt().coerceIn(min, max)
                                    runCatching { eq.setBandLevel(bandIndex.toShort(), newLevel.toShort()) }
                                    eqBands = eqBands.mapIndexed { i, existing -> if (i == bandIndex) newLevel else existing }
                                },
                                valueRange = min.toFloat()..max.toFloat(),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(FtSpacing.xl))
            }
        }
    }
}

@Composable
private fun ControlChip(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = Color.White,
        modifier = Modifier
            .clip(RoundedCornerShape(FtRadii.control))
            .background(Color.White.copy(alpha = 0.12f))
            .clickable(onClick = onClick)
            .padding(horizontal = FtSpacing.md, vertical = FtSpacing.sm),
    )
}

@Composable
private fun TrackRow(label: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(FtRadii.control))
            .background(if (selected) scheme.primary.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = FtSpacing.md, vertical = FtSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = if (selected) scheme.primary else scheme.onSurface, modifier = Modifier.weight(1f))
        if (selected) Icon(FtIcons.Check, contentDescription = "Selected", tint = scheme.primary, modifier = Modifier.size(19.dp))
    }
}

private fun describeTrack(info: MediaPlayer.TrackInfo, index: Int): String {
    val typeName = when (info.trackType) {
        MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_VIDEO -> "Video"
        MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO -> "Audio"
        MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_TIMEDTEXT -> "Subtitle"
        MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_SUBTITLE -> "Subtitle"
        else -> "Track"
    }
    val format = info.format
    val language = runCatching { format.getString("language") }.getOrNull()
    val mime = runCatching { format.getString("mime") }.getOrNull()
    val detail = (language ?: mime)?.takeIf { it.isNotBlank() }
    return if (detail != null) "$typeName ${index + 1} · $detail" else "$typeName ${index + 1}"
}

private fun enterPip(activity: Activity?) {
    if (activity == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    runCatching {
        val params = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .build()
        activity.enterPictureInPictureMode(params)
    }
}

private suspend fun loadVideoSiblings(
    context: Context,
    graph: AppGraph,
    locator: String,
    providerId: String,
    name: String,
): List<FileEntry> = withContext(Dispatchers.IO) {
    val self = FileEntry(name = name, locator = locator, isDirectory = false, providerId = providerId)
    runCatching {
        when {
            providerId == Providers.MEDIA_STORE || locator.startsWith("content://com.android.providers.media") -> {
                val all = MediaStoreCatalog.list(context, com.ftfiles.core.model.FileCategory.VIDEOS, limit = 1000)
                if (all.any { it.locator == locator }) all else listOf(self) + all
            }
            providerId == Providers.SAF_TREE || locator.startsWith("content://com.android.externalstorage") -> {
                val uri = Uri.parse(locator)
                val docId = android.provider.DocumentsContract.getDocumentId(uri)
                val parentId = if (docId.contains('/')) docId.substringBeforeLast('/') else docId
                val parentUri = android.provider.DocumentsContract.buildDocumentUriUsingTree(uri, parentId)
                val siblings = graph.providerFor(Providers.SAF_TREE)
                    .listChildren(parentUri.toString()).valueOrNull()
                    ?.filter { !it.isDirectory && FileTypes.isVideo(it.name, it.mimeType) }
                    ?.sortedBy { it.name.lowercase() }.orEmpty()
                if (siblings.any { it.locator == locator }) siblings else listOf(self) + siblings
            }
            else -> {
                val parent = File(locator).parentFile ?: return@runCatching listOf(self)
                val siblings = parent.listFiles()
                    ?.filter { it.isFile && FileTypes.isVideo(it.name) }
                    ?.sortedBy { it.name.lowercase() }
                    ?.map { file ->
                        FileEntry(
                            name = file.name,
                            locator = file.absolutePath,
                            isDirectory = false,
                            providerId = Providers.FILE,
                            sizeBytes = file.length(),
                            lastModifiedMillis = file.lastModified().takeIf { it > 0 },
                            parentLocator = file.parent,
                        )
                    }.orEmpty()
                if (siblings.any { it.locator == locator }) siblings else listOf(self) + siblings
            }
        }
    }.getOrDefault(listOf(self))
}
