package com.ftfiles.app.feature.media

import android.app.Activity
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.net.Uri
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.ftfiles.app.data.AppGraph
import com.ftfiles.app.ui.common.FtSubHeader
import com.ftfiles.designsystem.components.FtCircleIconButton
import com.ftfiles.designsystem.components.FtEmptyState
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtRadii
import com.ftfiles.designsystem.theme.FtSpacing
import kotlinx.coroutines.delay

private fun formatPlayerTime(millis: Long): String {
    val totalSeconds = (millis / 1000).coerceAtLeast(0)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
}

/**
 * Independent FT-Files video player UI (Milestone 5 first slice):
 * custom glass controls, seek, speed, fullscreen — playback via the
 * platform MediaPlayer today; LibVLC replaces the engine later behind
 * this same screen. Unsupported files fail with an honest message.
 */
@Composable
fun VideoPlayerScreen(
    graph: AppGraph,
    locator: String,
    providerId: String,
    name: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scheme = MaterialTheme.colorScheme

    var player by remember(locator) { mutableStateOf<MediaPlayer?>(null) }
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

    fun setFullscreen(value: Boolean) {
        fullscreen = value
        val window = activity?.window ?: return
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        if (value) {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
            WindowCompat.setDecorFitsSystemWindows(window, true)
        }
    }

    DisposableEffect(locator) {
        onDispose {
            runCatching { player?.stop() }
            runCatching { player?.release() }
            player = null
            activity?.window?.let { window ->
                WindowInsetsControllerCompat(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
                WindowCompat.setDecorFitsSystemWindows(window, true)
            }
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

    Column(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        if (!fullscreen) {
            FtSubHeader(
                title = name,
                subtitle = if (prepared) "${formatPlayerTime(durationMs)} · ${speed}x" else "Video",
                onBack = onBack,
                actions = {
                    FtCircleIconButton(
                        icon = FtIcons.OpenExternal,
                        contentDescription = "Fullscreen",
                        onClick = { setFullscreen(true) },
                        containerColor = Color.White.copy(alpha = 0.12f),
                        tint = Color.White,
                    )
                },
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(locator) {
                    detectTapGestures(onTap = { showControls = !showControls })
                },
            contentAlignment = Alignment.Center,
        ) {
            AndroidView(
                factory = { ctx ->
                    SurfaceView(ctx).also { surfaceView ->
                        surfaceView.holder.addCallback(object : SurfaceHolder.Callback {
                            override fun surfaceCreated(holder: SurfaceHolder) {
                                if (player != null) return
                                val mp = MediaPlayer()
                                try {
                                    if (locator.startsWith("content://")) {
                                        mp.setDataSource(ctx, Uri.parse(locator))
                                    } else {
                                        mp.setDataSource(locator)
                                    }
                                    mp.setDisplay(holder)
                                    mp.setOnPreparedListener { preparedMp ->
                                        prepared = true
                                        durationMs = preparedMp.duration.toLong().coerceAtLeast(0)
                                        positionMs = 0L
                                        runCatching {
                                            preparedMp.start()
                                            isPlaying = true
                                        }
                                    }
                                    mp.setOnCompletionListener {
                                        isPlaying = false
                                        positionMs = durationMs
                                        showControls = true
                                    }
                                    mp.setOnErrorListener { _, what, extra ->
                                        error = "This video could not be played (error $what/$extra). The codec may be unsupported on this device."
                                        isPlaying = false
                                        true
                                    }
                                    mp.prepareAsync()
                                    player = mp
                                } catch (e: Exception) {
                                    error = "This video could not be opened: ${e.message ?: "unknown error"}"
                                    runCatching { mp.release() }
                                }
                            }

                            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                                // Size/format changes are handled by the player internally.
                            }

                            override fun surfaceDestroyed(holder: SurfaceHolder) {
                                // Keep playing across surface recreation where possible;
                                // release only when leaving the screen (DisposableEffect).
                            }
                        })
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )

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

            if (showControls && prepared && error == null) {
                Column(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(FtSpacing.md),
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(bottom = FtSpacing.sm)) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(percent = 50))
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
                                            showControls = true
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
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            formatPlayerTime(if (scrubbing) scrubValue.toLong() else positionMs),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                        )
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
                        FtCircleIconButton(
                            icon = FtIcons.OpenExternal,
                            contentDescription = if (fullscreen) "Exit fullscreen" else "Enter fullscreen",
                            onClick = { setFullscreen(!fullscreen) },
                            containerColor = Color.White.copy(alpha = 0.12f),
                            tint = Color.White,
                        )
                        Text(
                            "${speed}x speed",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            modifier = Modifier
                                .clip(RoundedCornerShape(FtRadii.control))
                                .background(Color.White.copy(alpha = 0.12f))
                                .clickable {
                                    val speeds = listOf(0.5f, 1f, 1.25f, 1.5f, 2f)
                                    val next = speeds[(speeds.indexOf(speed) + 1).coerceAtMost(speeds.lastIndex)]
                                    speed = next
                                    runCatching { player?.playbackParams = PlaybackParams().setSpeed(next) }
                                }
                                .padding(horizontal = FtSpacing.md, vertical = FtSpacing.sm),
                        )
                    }
                }
            }
        }
    }
    @Suppress("UNUSED_EXPRESSION")
    providerId
}
