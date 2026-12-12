package com.ftfiles.desktop

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.ftfiles.designsystem.theme.FtTheme
import com.ftfiles.designsystem.theme.LocalFtGlassEnabled
import com.ftfiles.desktop.ui.AppState
import com.ftfiles.desktop.ui.DesktopShell
import com.ftfiles.desktop.ui.common.AppBackdrop
import java.io.File

fun main() = application {
    val app = remember { AppState() }
    val settings = app.settings
    val windowIcon = remember { loadAppIcon() }
    Window(
        onCloseRequest = ::exitApplication,
        title = "FT-Files",
        icon = windowIcon,
        state = rememberWindowState(width = 1440.dp, height = 900.dp),
    ) {
        LaunchedEffect(Unit) {
            window.minimumSize = java.awt.Dimension(1024, 680)
        }
        FtTheme(
            mode = settings.themeMode,
            accent = settings.accent,
            customAccentHue = settings.customAccentHue,
            customAccentBrightness = settings.customAccentBrightness,
        ) {
            androidx.compose.runtime.CompositionLocalProvider(LocalFtGlassEnabled provides settings.fullEffects) {
                AppBackdrop(settings) {
                    DesktopShell(app)
                }
            }
        }
    }
}

/** The project's real app icon (assets/source-icon-1024.png), composited on white. */
private fun loadAppIcon(): Painter? = runCatching {
    val file = File("assets/source-icon-1024.png")
    if (!file.isFile) return null
    com.ftfiles.desktop.ui.common.decodeIconOnWhite(file)?.let { BitmapPainter(it) }
}.getOrNull()
