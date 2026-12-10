package com.ftfiles.desktop.feature.home

import com.ftfiles.desktop.storage.DesktopDrives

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ftfiles.core.model.DriveInfo
import com.ftfiles.core.model.SizeFormat
import com.ftfiles.designsystem.components.FtCard
import com.ftfiles.designsystem.components.FtSectionHeader
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtRadii
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.desktop.storage.RawDisk
import com.ftfiles.desktop.ui.AppState
import com.ftfiles.desktop.ui.Page

@Composable
fun HomeScreen(app: AppState) {
    val scheme = MaterialTheme.colorScheme
    val recent by app.places.recent.collectAsState()
    val summary = rememberSystemSummary()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = FtSpacing.xxl, vertical = FtSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(FtSpacing.lg),
    ) {
        Column {
            Text("Home", style = MaterialTheme.typography.headlineLarge, color = scheme.onBackground)
            Text(
                "FT-Files for Windows — every value below is read from this PC.",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
        }

        HeroCard(summary, app.rawAccess)

        FtSectionHeader(title = "This PC", actionLabel = "Open drives", onAction = { app.navigate(Page.Drives) })
        if (app.drivesLoading && app.drives.isEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(FtSpacing.xs))
                Text("Reading Windows volumes…", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            }
        } else if (app.drives.isEmpty()) {
            Text("Windows reported no volumes.", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        } else {
            app.drives.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(FtSpacing.md), modifier = Modifier.fillMaxWidth()) {
                    row.forEach { drive ->
                        DriveCard(drive, Modifier.weight(1f)) { app.openLocation(drive.rootLocator) }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        FtSectionHeader(title = "Quick Access")
        app.quickAccess.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(FtSpacing.md), modifier = Modifier.fillMaxWidth()) {
                row.forEach { (label, folder) ->
                    QuickAccessTile(label, Modifier.weight(1f)) { app.openLocation(folder.absolutePath) }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }

        if (recent.isNotEmpty()) {
            FtSectionHeader(title = "Recent")
            FtCard(modifier = Modifier.fillMaxWidth(), contentPadding = FtSpacing.xxs) {
                Column {
                    recent.take(6).forEachIndexed { index, path ->
                        RecentRow(path) { app.openLocation(path) }
                        if (index < minOf(recent.size, 6) - 1) {
                            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
                        }
                    }
                }
            }
        }

        FtSectionHeader(title = "System")
        FtCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(FtSpacing.xs)) {
                InfoRow("Operating system", summary.os)
                InfoRow("User", summary.user)
                InfoRow("Processor cores", summary.cpuCount.toString())
                InfoRow("Memory", if (summary.ramTotal != null) "${SizeFormat.format(summary.ramFree)} free of ${SizeFormat.format(summary.ramTotal)}" else "Not reported")
                InfoRow("Java runtime", "${System.getProperty("java.vendor")} ${System.getProperty("java.version")}")
                InfoRow("Raw disk access", when (app.rawAccess) {
                    RawDisk.RawAccess.GRANTED -> "Granted (elevated)"
                    RawDisk.RawAccess.DENIED -> "Denied — run as administrator for disk tools"
                    RawDisk.RawAccess.UNKNOWN -> "Unknown on this machine"
                    null -> "Checking…"
                })
            }
        }
        Spacer(Modifier.height(FtSpacing.xl))
    }
}

@Composable
private fun HeroCard(summary: SystemSummary, rawAccess: RawDisk.RawAccess?) {
    val scheme = MaterialTheme.colorScheme
    FtCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(FtRadii.control))
                    .background(scheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(FtIcons.Folder, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(FtSpacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text("Welcome back, ${summary.user}", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                Text(summary.os, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
            val badgeColor = if (rawAccess == RawDisk.RawAccess.GRANTED) scheme.primary else scheme.onSurfaceVariant
            Text(
                text = if (rawAccess == RawDisk.RawAccess.GRANTED) "ADMIN" else "STANDARD",
                style = MaterialTheme.typography.labelSmall,
                color = badgeColor,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(badgeColor.copy(alpha = 0.12f))
                    .padding(horizontal = FtSpacing.xs, vertical = 3.dp),
            )
        }
    }
}

@Composable
fun DriveCard(drive: DriveInfo, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    FtCard(modifier = modifier, onClick = onClick) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(width = 28.dp, height = 22.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(scheme.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(DesktopDrives.displayIdentifier(drive), style = MaterialTheme.typography.labelLarge, color = scheme.primary)
                }
                Spacer(Modifier.width(FtSpacing.xs))
                Column(modifier = Modifier.weight(1f)) {
                    Text(drive.label, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(drive.filesystem, drive.kind.name.lowercase().replace('_', ' ')).joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.height(FtSpacing.sm))
            DriveUsageBar(drive)
        }
    }
}

@Composable
fun DriveUsageBar(drive: DriveInfo, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val used = drive.usedBytes
    val total = drive.totalBytes
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(50))
                .background(scheme.surfaceVariant),
        ) {
            if (used != null && total != null && total > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth((used.toFloat() / total).coerceIn(0f, 1f))
                        .height(6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if ((used.toFloat() / total) > 0.9f) scheme.error else scheme.primary),
                )
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = if (total != null && used != null) "${SizeFormat.format(used)} of ${SizeFormat.format(total)} used · ${SizeFormat.format(drive.freeBytes)} free"
            else "Capacity not reported for this volume",
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun QuickAccessTile(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    FtCard(modifier = modifier, onClick = onClick, contentPadding = FtSpacing.sm) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(FtIcons.Folder, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(FtSpacing.xs))
            Text(label, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun RecentRow(path: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = FtSpacing.md, vertical = FtSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(FtIcons.Clock, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(FtSpacing.xs))
        Text(path, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Icon(FtIcons.ChevronRight, contentDescription = null, tint = scheme.onSurfaceVariant.copy(alpha = 0.6f), modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
    }
}

private data class SystemSummary(
    val os: String,
    val user: String,
    val cpuCount: Int,
    val ramTotal: Long?,
    val ramFree: Long?,
)

@Composable
private fun rememberSystemSummary(): SystemSummary = androidx.compose.runtime.remember {
    var ramTotal: Long? = null
    var ramFree: Long? = null
    runCatching {
        val bean = java.lang.management.ManagementFactory.getOperatingSystemMXBean()
        if (bean is com.sun.management.OperatingSystemMXBean) {
            ramTotal = bean.totalMemorySize
            ramFree = bean.freeMemorySize
        }
    }
    SystemSummary(
        os = "${System.getProperty("os.name")} ${System.getProperty("os.version")} (${System.getProperty("os.arch")})",
        user = System.getProperty("user.name").orEmpty(),
        cpuCount = Runtime.getRuntime().availableProcessors(),
        ramTotal = ramTotal,
        ramFree = ramFree,
    )
}
