package com.ftfiles.desktop.feature.settings

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ftfiles.designsystem.components.FtCard
import com.ftfiles.designsystem.components.FtEmptyState
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtRadii
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.desktop.storage.PowerShell
import com.ftfiles.desktop.ui.AppState
import kotlinx.coroutines.launch

data class PortRow(
    val protocol: String,
    val address: String,
    val port: Int,
    val pid: Int,
    val process: String,
)

/**
 * Live listening-port inventory from Get-NetTCPConnection / Get-NetUDPEndpoint.
 * Every row is real OS state with its owning process.
 */
@Composable
fun PortsScreen(app: AppState) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<PortRow>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }

    fun refresh() {
        scope.launch {
            loading = true
            error = null
            val script = """
                ${'$'}procs = @{}; Get-Process | ForEach-Object { ${'$'}procs[[int]${'$'}_.Id] = ${'$'}_.ProcessName }
                ${'$'}tcp = Get-NetTCPConnection -State Listen -ErrorAction SilentlyContinue | ForEach-Object { [pscustomobject]@{ Protocol='TCP'; Address=${'$'}_.LocalAddress; Port=${'$'}_.LocalPort; Pid=${'$'}_.OwningProcess; Process=${'$'}procs[[int]${'$'}_.OwningProcess] } }
                ${'$'}udp = Get-NetUDPEndpoint -ErrorAction SilentlyContinue | ForEach-Object { [pscustomobject]@{ Protocol='UDP'; Address=${'$'}_.LocalAddress; Port=${'$'}_.LocalPort; Pid=${'$'}_.OwningProcess; Process=${'$'}procs[[int]${'$'}_.OwningProcess] } }
                ${'$'}tcp + ${'$'}udp | Sort-Object Port
            """.trimIndent()
            val result = PowerShell.queryCsv(script)
            if (result.error != null) error = result.error
            rows = result.rows.mapNotNull { row ->
                val port = row["Port"]?.trim()?.toIntOrNull() ?: return@mapNotNull null
                PortRow(
                    protocol = row["Protocol"].orEmpty(),
                    address = row["Address"].orEmpty(),
                    port = port,
                    pid = row["Pid"]?.trim()?.toIntOrNull() ?: 0,
                    process = row["Process"].orEmpty().ifBlank { "unknown" },
                )
            }
            loading = false
        }
    }

    LaunchedEffect(Unit) { refresh() }

    val list = rows.orEmpty()
    val byProcess = remember(list) {
        list.groupBy { it.process }.mapValues { (_, v) -> v.size }.toList().sortedByDescending { it.second }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = FtSpacing.xxl, vertical = FtSpacing.xl)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Network ports", style = MaterialTheme.typography.headlineLarge, color = scheme.onBackground)
                Text(
                    "Listening TCP and bound UDP endpoints, with the process that owns each one.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = { refresh() }, enabled = !loading) { Text("Refresh") }
        }
        Spacer(Modifier.height(FtSpacing.sm))

        if (loading && rows == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(FtSpacing.xs))
                Text("Querying Windows…", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
        }
        error?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.error)
            Spacer(Modifier.height(FtSpacing.xs))
        }

        if (rows != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(FtSpacing.sm), modifier = Modifier.fillMaxWidth()) {
                StatChip("TCP listeners", list.count { it.protocol == "TCP" }.toString(), Modifier.weight(1f))
                StatChip("UDP endpoints", list.count { it.protocol == "UDP" }.toString(), Modifier.weight(1f))
                StatChip("Processes", byProcess.size.toString(), Modifier.weight(1f))
            }
            Spacer(Modifier.height(FtSpacing.sm))

            if (byProcess.isNotEmpty()) {
                FtCard(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        Text("Ports per process", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                        Spacer(Modifier.height(FtSpacing.xxs))
                        val max = byProcess.maxOf { it.second }.coerceAtLeast(1)
                        byProcess.take(10).forEach { (process, count) ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    process,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.width(150.dp),
                                )
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(scheme.surfaceVariant),
                                ) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth(count.toFloat() / max)
                                            .height(10.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(scheme.primary),
                                    )
                                }
                                Spacer(Modifier.width(FtSpacing.xs))
                                Text(count.toString(), style = MaterialTheme.typography.labelSmall, color = scheme.onSurface, modifier = Modifier.width(28.dp))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(FtSpacing.sm))
            }

            if (list.isEmpty() && !loading) {
                FtEmptyState(icon = FtIcons.Globe, title = "No listening ports reported", message = error ?: "Windows returned no TCP listeners or UDP endpoints.")
            } else {
                Row(Modifier.fillMaxWidth().padding(horizontal = FtSpacing.xs)) {
                    Text("Port", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, modifier = Modifier.width(70.dp))
                    Text("Proto", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, modifier = Modifier.width(50.dp))
                    Text("Address", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, modifier = Modifier.width(140.dp))
                    Text("Process", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    Text("PID", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                }
                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
                LazyColumn(Modifier.weight(1f)) {
                    items(list, key = { "${it.protocol}:${it.address}:${it.port}:${it.pid}" }) { row ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = FtSpacing.xs, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(row.port.toString(), style = MaterialTheme.typography.bodySmall, color = scheme.onSurface, modifier = Modifier.width(70.dp))
                            Text(
                                row.protocol,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (row.protocol == "TCP") scheme.primary else scheme.onSurfaceVariant,
                                modifier = Modifier.width(50.dp),
                            )
                            Text(row.address, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, modifier = Modifier.width(140.dp), maxLines = 1)
                            Text(row.process, style = MaterialTheme.typography.bodySmall, color = scheme.onSurface, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(row.pid.toString(), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatChip(label: String, value: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    FtCard(modifier = modifier) {
        Column {
            Text(value, style = MaterialTheme.typography.headlineSmall, color = scheme.primary)
            Text(label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
        }
    }
}
