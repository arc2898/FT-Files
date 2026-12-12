package com.ftfiles.desktop.feature.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import com.ftfiles.designsystem.components.FtCard
import com.ftfiles.designsystem.components.FtNavRow
import com.ftfiles.designsystem.components.FtSectionHeader
import com.ftfiles.designsystem.components.FtSwitchRow
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtAccent
import com.ftfiles.designsystem.theme.FtRadii
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.designsystem.theme.FtThemeMode
import com.ftfiles.desktop.data.DesktopSettingsStore
import com.ftfiles.desktop.storage.ShellIntegration
import com.ftfiles.desktop.ui.AppState
import com.ftfiles.desktop.ui.Page
import com.ftfiles.desktop.ui.common.chooseFiles

@Composable
fun SettingsScreen(app: AppState) {
    val scheme = MaterialTheme.colorScheme
    val settings = app.settings

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = FtSpacing.xxl, vertical = FtSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(FtSpacing.sm),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineLarge, color = scheme.onBackground)
        Text(
            "Preferences persist to %APPDATA%\\FT-Files\\settings.properties.",
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
        )

        FtSectionHeader(title = "Appearance")
        FtCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                Text("Theme", style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface)
                Spacer(Modifier.height(FtSpacing.xs))
                Row(horizontalArrangement = Arrangement.spacedBy(FtSpacing.xs)) {
                    FtThemeMode.entries.forEach { mode ->
                        ChoiceChip(
                            label = mode.name.lowercase().replaceFirstChar { it.uppercase() },
                            selected = settings.themeMode == mode,
                        ) { app.updateSettings { it.copy(themeMode = mode) } }
                    }
                }
                Spacer(Modifier.height(FtSpacing.md))
                Text("Accent", style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface)
                Spacer(Modifier.height(FtSpacing.xs))
                Text("Colour wheel sets the hue; the bar below sets brightness.", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                Spacer(Modifier.height(FtSpacing.sm))
                AccentWheel(
                    hue = settings.customAccentHue,
                    brightness = settings.customAccentBrightness,
                    onHue = { hue -> app.updateSettings { it.copy(accent = FtAccent.CUSTOM, customAccentHue = hue) } },
                    onBrightness = { value -> app.updateSettings { it.copy(accent = FtAccent.CUSTOM, customAccentBrightness = value) } },
                )
                Spacer(Modifier.height(FtSpacing.sm))
                Row(horizontalArrangement = Arrangement.spacedBy(FtSpacing.xs)) {
                    FtAccent.entries.filter { it != FtAccent.CUSTOM }.forEach { accent ->
                        val selected = settings.accent == accent
                        val color = if (scheme.background.luminance() > 0.5f) accent.lightPrimary else accent.darkPrimary
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(50))
                                .background(color)
                                .then(if (selected) Modifier.border(2.dp, scheme.onSurface, RoundedCornerShape(50)) else Modifier)
                                .clickable { app.updateSettings { it.copy(accent = accent) } },
                            contentAlignment = Alignment.Center,
                        ) {                            if (selected) {
                                Icon(FtIcons.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(FtSpacing.md))
                Text("Background", style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface)
                Spacer(Modifier.height(FtSpacing.xs))
                Row(horizontalArrangement = Arrangement.spacedBy(FtSpacing.xs), verticalAlignment = Alignment.CenterVertically) {
                    ChoiceChip("Accent gradient", settings.accentGradient) { app.updateSettings { it.copy(accentGradient = !settings.accentGradient) } }
                    TextButton(onClick = {
                        chooseFiles("Choose a wallpaper image", listOf("png", "jpg", "jpeg", "webp", "bmp")).firstOrNull()
                            ?.let { file -> app.updateSettings { it.copy(backgroundImagePath = file.absolutePath) } }
                    }) { Text("Choose image…") }
                    if (settings.backgroundImagePath != null) {
                        TextButton(onClick = { app.updateSettings { it.copy(backgroundImagePath = null) } }) { Text("Clear") }
                    }
                }
                Text(
                    settings.backgroundImagePath ?: "No wallpaper image - using the accent gradient.",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }

        FtCard(modifier = Modifier.fillMaxWidth(), contentPadding = FtSpacing.xxs) {
            Column {
                FtSwitchRow(FtIcons.Grid, "Glass effects", settings.fullEffects, { value ->
                    app.updateSettings { it.copy(fullEffects = value) }
                }, detail = "Translucent surfaces; off raises opacity.")
                FtSwitchRow(FtIcons.Play, "Animations", settings.animationsEnabled, { value ->
                    app.updateSettings { it.copy(animationsEnabled = value) }
                }, detail = "Page and press transitions.")
            }
        }

        FtSectionHeader(title = "Files")
        FtCard(modifier = Modifier.fillMaxWidth(), contentPadding = FtSpacing.xxs) {
            Column {
                FtSwitchRow(FtIcons.Folder, "Show hidden files", settings.showHiddenFiles, { value ->
                    app.updateSettings { it.copy(showHiddenFiles = value) }
                }, detail = "Includes Windows hidden and system entries.")
                FtSwitchRow(FtIcons.Trash, "Confirm before delete", settings.confirmDelete, { value ->
                    app.updateSettings { it.copy(confirmDelete = value) }
                }, detail = "Deletes are permanent on Windows for now.")
                FtSwitchRow(FtIcons.List, "Compact rows", settings.compactRows, { value ->
                    app.updateSettings { it.copy(compactRows = value) }
                })
            }
        }

        FtSectionHeader(title = "Sidebar")
        FtCard(modifier = Modifier.fillMaxWidth(), contentPadding = FtSpacing.xxs) {
            Column {
                FtSwitchRow(FtIcons.Folder, "Quick Access", "quickaccess" !in settings.sidebarHidden, { visible ->
                    app.updateSettings { it.copy(sidebarHidden = if (visible) it.sidebarHidden - "quickaccess" else it.sidebarHidden + "quickaccess") }
                }, detail = "Desktop, Documents, Downloads and other user folders.")
                FtSwitchRow(FtIcons.Star, "Favorites", "favorites" !in settings.sidebarHidden, { visible ->
                    app.updateSettings { it.copy(sidebarHidden = if (visible) it.sidebarHidden - "favorites" else it.sidebarHidden + "favorites") }
                }, detail = "Folders you pin yourself.")
                FtSwitchRow(FtIcons.Drive, "Locations", "locations" !in settings.sidebarHidden, { visible ->
                    app.updateSettings { it.copy(sidebarHidden = if (visible) it.sidebarHidden - "locations" else it.sidebarHidden + "locations") }
                }, detail = "Real Windows drives and mounted partitions.")
                FtSwitchRow(FtIcons.Lock, "Library", "library" !in settings.sidebarHidden, { visible ->
                    app.updateSettings { it.copy(sidebarHidden = if (visible) it.sidebarHidden - "library" else it.sidebarHidden + "library") }
                }, detail = "Shadow Vault entry.")
            }
        }

        FtSectionHeader(title = "Network")
        FtCard(modifier = Modifier.fillMaxWidth(), contentPadding = FtSpacing.xxs) {
            FtNavRow(
                icon = FtIcons.Globe,
                title = "Network ports",
                detail = "Listening TCP/UDP endpoints with owning processes",
                onClick = { app.navigate(Page.Ports) },
            )
        }

        FtSectionHeader(title = "Data")
        FtCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(FtSpacing.xs)) {
                DataRow("Application data", DesktopSettingsStore.appDataDir().absolutePath)
                DataRow("Settings file", DesktopSettingsStore.defaultFile().absolutePath)
                TextButton(onClick = { ShellIntegration.openInExplorer(DesktopSettingsStore.appDataDir().apply { mkdirs() }) }) {
                    Text("Open data folder")
                }
            }
        }

        FtSectionHeader(title = "About")
        FtCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(FtSpacing.xs)) {
                DataRow("Product", "FT-Files for Windows")
                DataRow("Version", "0.4.0")
                DataRow("License", "Apache License 2.0")
                DataRow("Developer", "arc2898")
                TextButton(onClick = { java.awt.Desktop.getDesktop().browse(java.net.URI("https://github.com/arc2898/FT-Files")) }) {
                    Text("github.com/arc2898/FT-Files")
                }
            }
        }
        Spacer(Modifier.height(FtSpacing.xl))
    }
}


@Composable
private fun AccentWheel(hue: Float, brightness: Float, onHue: (Float) -> Unit, onBrightness: (Float) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val safeHue = if (hue.isFinite()) hue.mod(360f) else 218f
    val safeBrightness = brightness.coerceIn(0.12f, 1f)
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Canvas(
                modifier = Modifier
                    .size(168.dp)
                    .pointerInput(safeBrightness) {
                        detectTapGestures { offset -> onHue(hueAt(offset, size.width.toFloat(), size.height.toFloat())) }
                    }
                    .pointerInput(safeBrightness) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            onHue(hueAt(change.position, size.width.toFloat(), size.height.toFloat()))
                        }
                    },
            ) {
                val centre = Offset(this.size.width / 2f, this.size.height / 2f)
                val radius = min(this.size.width, this.size.height) / 2f - 14.dp.toPx()
                val stroke = 24.dp.toPx()
                for (h in 0 until 360 step 3) {
                    drawArc(
                        color = Color.hsv(h.toFloat(), 0.85f, 1f),
                        startAngle = -90f + h,
                        sweepAngle = 3.4f,
                        useCenter = false,
                        topLeft = Offset(centre.x - radius, centre.y - radius),
                        size = Size(radius * 2f, radius * 2f),
                        style = Stroke(width = stroke, cap = StrokeCap.Butt),
                    )
                }
                val angleRad = Math.toRadians((safeHue - 90.0))
                val marker = Offset(
                    centre.x + (radius * cos(angleRad)).toFloat(),
                    centre.y + (radius * sin(angleRad)).toFloat(),
                )
                drawCircle(Color.White, radius = 11.dp.toPx(), center = marker)
                drawCircle(Color.hsv(safeHue, 0.85f, safeBrightness), radius = 8.dp.toPx(), center = marker)
                drawCircle(scheme.onSurface.copy(alpha = 0.35f), radius = 8.dp.toPx(), center = marker, style = Stroke(width = 1.dp.toPx()))
            }
            Spacer(Modifier.width(FtSpacing.md))
            Column {
                Box(
                    Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.hsv(safeHue, 0.78f, safeBrightness))
                        .border(2.dp, scheme.onSurface.copy(alpha = 0.25f), RoundedCornerShape(50)),
                )
                Spacer(Modifier.height(FtSpacing.xs))
                Text("Hue ${safeHue.toInt()}°", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                Text("Brightness ${(safeBrightness * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(FtSpacing.xs))
        Text("Brightness", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .clip(RoundedCornerShape(50))
                .pointerInput(safeHue) {
                    detectTapGestures { offset -> onBrightness((offset.x / size.width).coerceIn(0.12f, 1f)) }
                }
                .pointerInput(safeHue) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        onBrightness((change.position.x / size.width).coerceIn(0.12f, 1f))
                    }
                },
        ) {
            val corner = androidx.compose.ui.geometry.CornerRadius(this.size.height / 2f, this.size.height / 2f)
            drawRoundRect(
                brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                    colors = listOf(Color.hsv(safeHue, 0.85f, 0.12f), Color.hsv(safeHue, 0.85f, 1f)),
                ),
                cornerRadius = corner,
            )
            val knobX = this.size.width * safeBrightness
            drawCircle(Color.White, radius = 11.dp.toPx(), center = Offset(knobX, this.size.height / 2f))
            drawCircle(Color.hsv(safeHue, 0.85f, safeBrightness), radius = 8.dp.toPx(), center = Offset(knobX, this.size.height / 2f))
        }
    }
}

private fun hueAt(offset: Offset, width: Float, height: Float): Float {
    val dx = offset.x - width / 2f
    val dy = offset.y - height / 2f
    val degrees = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
    return (degrees + 90f + 360f).mod(360f)
}

@Composable
private fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
        modifier = Modifier
            .clip(RoundedCornerShape(FtRadii.small))
            .background(if (selected) scheme.primary else scheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = FtSpacing.sm, vertical = 6.dp),
    )
}

@Composable
private fun DataRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}
