package com.ftfiles.desktop

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.ftfiles.designsystem.theme.FtTheme
import com.ftfiles.desktop.ui.AppState
import com.ftfiles.desktop.ui.DesktopShell

fun main() = application {
    val app = remember { AppState() }
    val settings = app.settings
    Window(
        onCloseRequest = ::exitApplication,
        title = "FT-Files",
        state = rememberWindowState(width = 1440.dp, height = 900.dp),
    ) {
        LaunchedEffect(Unit) {
            window.minimumSize = java.awt.Dimension(1024, 680)
        }
        FtTheme(mode = settings.themeMode, accent = settings.accent) {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                DesktopShell(app)
            }
        }
    }
}
