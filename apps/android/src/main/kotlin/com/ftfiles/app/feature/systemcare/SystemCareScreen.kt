package com.ftfiles.app.feature.systemcare

import android.app.ActivityManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.os.storage.StorageManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ftfiles.app.data.AppGraph
import com.ftfiles.app.ui.common.FtSubHeader
import com.ftfiles.app.ui.common.formatDateTime
import com.ftfiles.core.model.SizeFormat
import com.ftfiles.designsystem.components.FtCard
import com.ftfiles.designsystem.components.FtCircleIconButton
import com.ftfiles.designsystem.components.FtSectionHeader
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtRadii
import com.ftfiles.designsystem.theme.FtSpacing
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class CacheCategory(
    val id: String,
    val label: String,
    val detail: String,
    val dirs: List<File>,
    var sizeBytes: Long = -1L,
)

private data class CpuSample(
    val busyPercent: Float?,
    val load1: String?,
    val coreMaxMhz: List<Int?>,
    val coreCurMhz: List<Int?>,
)

private data class OtherAppCache(val label: String, val packageName: String, val cacheBytes: Long)

/**
 * Device Care: real cache accounting/cleaning plus live RAM/CPU/process
 * telemetry from Android APIs and /proc. Nothing here is estimated —
 * unknown values are shown as unknown.
 */
@Composable
fun SystemCareScreen(graph: AppGraph, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val snackbarHostState = remember { SnackbarHostState() }
    var tick by remember { mutableIntStateOf(0) }
    var cleaningId by remember { mutableStateOf<String?>(null) }

    val categoriesState = produceState<List<CacheCategory>>(initialValue = emptyList(), tick) {
        value = withContext(Dispatchers.IO) { computeCacheCategories(context) }
    }
    val categories = categoriesState.value
    val totalCache = categories.filter { it.sizeBytes > 0 }.sumOf { it.sizeBytes }

    val memoryInfoState = produceState<ActivityManager.MemoryInfo?>(initialValue = null, tick) {
        value = withContext(Dispatchers.IO) {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        }
    }
    val memoryInfo = memoryInfoState.value

    val processMemState = produceState<String?>(initialValue = null, tick) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                val infos = am.getProcessMemoryInfo(intArrayOf(Process.myPid()))
                if (infos.isNullOrEmpty()) null else {
                    val info = infos[0]
                    "Total PSS ${SizeFormat.format(info.totalPss * 1024L)} · Native ${SizeFormat.format(info.nativePss * 1024L)} · Dalvik ${SizeFormat.format(info.dalvikPss * 1024L)}"
                }
            }.getOrNull()
        }
    }

    val cpuState = produceState<CpuSample?>(initialValue = null, tick) {
        value = withContext(Dispatchers.IO) { sampleCpu(context) }
    }
    val cpu = cpuState.value

    val ownStatsState = produceState<String?>(initialValue = null, tick) {
        value = withContext(Dispatchers.IO) { ownStorageStatsText(context) }
    }

    val usageAccessGranted = remember(tick) { hasUsageAccess(context) }
    val otherAppsState = produceState<List<OtherAppCache>>(initialValue = emptyList(), tick, usageAccessGranted) {
        value = if (!usageAccessGranted) emptyList() else withContext(Dispatchers.IO) { topOtherAppCaches(context) }
    }

    fun clean(category: CacheCategory) {
        cleaningId = category.id
        scope.launch(Dispatchers.IO) {
            val before = category.sizeBytes.coerceAtLeast(0)
            var freed = 0L
            category.dirs.forEach { dir ->
                dir.listFiles()?.forEach { child ->
                    if (child.deleteRecursively()) freed += child.length().let { if (child.isDirectory) 0 else it }
                }
            }
            // Recompute precisely after cleaning.
            val refreshed = computeCacheCategories(context)
            val after = refreshed.firstOrNull { it.id == category.id }?.sizeBytes?.coerceAtLeast(0) ?: 0
            withContext(Dispatchers.Main) {
                cleaningId = null
                tick++
                val shownFreed = (before - after).coerceAtLeast(0)
                snackbarHostState.showSnackbar("Cleaned ${category.label} · freed ${SizeFormat.format(shownFreed)}")
            }
            @Suppress("UNUSED_EXPRESSION")
            freed
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            FtSubHeader(
                title = "Device Care",
                subtitle = "Cache, memory and processor — measured live",
                onBack = onBack,
                actions = {
                    FtCircleIconButton(icon = FtIcons.Refresh, contentDescription = "Refresh measurements", onClick = { tick++ })
                },
            )
            LazyColumn(
                contentPadding = PaddingValues(FtSpacing.md),
                verticalArrangement = Arrangement.spacedBy(FtSpacing.lg),
                modifier = Modifier.fillMaxSize(),
            ) {
                item {
                    FtSectionHeader(title = "Cache")
                    Spacer(Modifier.height(FtSpacing.sm))
                    FtCard {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier.size(46.dp).clip(RoundedCornerShape(FtRadii.control)).background(scheme.primary.copy(alpha = 0.13f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(FtIcons.Trash, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(24.dp))
                                }
                                Spacer(Modifier.width(FtSpacing.md))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("FT-Files cache", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                                    Text(
                                        if (categories.isEmpty()) "Measuring…" else "${SizeFormat.format(totalCache)} across ${categories.size} areas",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                                Button(
                                    onClick = { categories.forEach { clean(it) } },
                                    enabled = cleaningId == null && totalCache > 0,
                                ) { Text("Clean all") }
                            }
                            Spacer(Modifier.height(FtSpacing.sm))
                            categories.forEachIndexed { index, category ->
                                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = FtSpacing.sm),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(category.label, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface)
                                        Text(category.detail, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                                    }
                                    Text(
                                        if (category.sizeBytes < 0) "…" else SizeFormat.format(category.sizeBytes),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = scheme.onSurfaceVariant,
                                    )
                                    Spacer(Modifier.width(FtSpacing.sm))
                                    OutlinedButton(
                                        onClick = { clean(category) },
                                        enabled = cleaningId == null && category.sizeBytes > 0,
                                    ) {
                                        Text(if (cleaningId == category.id) "Cleaning…" else "Clean")
                                    }
                                }
                                @Suppress("UNUSED_EXPRESSION")
                                index
                            }
                        }
                    }
                    Spacer(Modifier.height(FtSpacing.xs))
                    Text(
                        ownStatsState.value ?: "Storage statistics for FT-Files are unavailable on this device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }

                item {
                    FtSectionHeader(title = "Memory (RAM)")
                    Spacer(Modifier.height(FtSpacing.sm))
                    FtCard {
                        val info = memoryInfo
                        if (info == null) {
                            Text("Reading memory…", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                        } else {
                            val used = (info.totalMem - info.availMem).coerceAtLeast(0)
                            val fraction = if (info.totalMem > 0) used.toFloat() / info.totalMem.toFloat() else 0f
                            Column {
                                UsageBar(fraction = fraction)
                                Spacer(Modifier.height(FtSpacing.sm))
                                CareRow("Total RAM", SizeFormat.format(info.totalMem))
                                CareRow("Available", SizeFormat.format(info.availMem))
                                CareRow("In use (incl. caches)", "${SizeFormat.format(used)} · ${(fraction * 100).toInt()}%")
                                CareRow("Low-memory threshold", SizeFormat.format(info.threshold))
                                CareRow("System low on memory", if (info.lowMemory) "Yes" else "No")
                                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f), modifier = Modifier.padding(vertical = FtSpacing.xs))
                                Text("FT-Files process", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                                Text(
                                    processMemState.value ?: "Process memory unavailable",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = scheme.onSurface,
                                )
                            }
                        }
                    }
                }

                item {
                    FtSectionHeader(title = "Processor")
                    Spacer(Modifier.height(FtSpacing.sm))
                    FtCard {
                        Column {
                            CareRow("CPU cores", Runtime.getRuntime().availableProcessors().toString())
                            CareRow("Architecture", Build.SUPPORTED_ABIS.joinToString(", ").ifBlank { "Unknown" })
                            val sample = cpu
                            if (sample == null) {
                                CareRow("Live utilisation", "Sampling…")
                            } else {
                                CareRow("Live utilisation", sample.busyPercent?.let { "%.0f%% busy".format(it) } ?: "Not readable on this device")
                                CareRow("Load average (1 min)", sample.load1 ?: "Not readable")
                            }
                            Spacer(Modifier.height(FtSpacing.xs))
                            Text("Per-core frequency (max / current)", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                            Spacer(Modifier.height(FtSpacing.xs))
                            sample?.coreMaxMhz?.forEachIndexed { index, maxMhz ->
                                val curMhz = sample.coreCurMhz.getOrNull(index)
                                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("CPU${index + 1}", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, modifier = Modifier.weight(0.25f))
                                    Text(
                                        when {
                                            maxMhz == null && curMhz == null -> "Frequency not exposed"
                                            else -> "${curMhz?.let { "$it MHz" } ?: "—"} / ${maxMhz?.let { "$it MHz" } ?: "—"}"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurface,
                                        modifier = Modifier.weight(0.75f),
                                    )
                                }
                            } ?: Text("Reading frequencies…", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                        }
                    }
                }

                item {
                    FtSectionHeader(title = "Other apps' caches")
                    Spacer(Modifier.height(FtSpacing.sm))
                    if (!usageAccessGranted) {
                        FtCard {
                            Column {
                                Row(verticalAlignment = Alignment.Top) {
                                    Icon(FtIcons.Lock, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(22.dp))
                                    Spacer(Modifier.width(FtSpacing.md))
                                    Text(
                                        "Android only reveals other apps' cache sizes with Usage Access permission. Grant it and FT-Files can list the biggest caches (cleaning still happens in each app's own settings — Android allows no direct clear).",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.height(FtSpacing.sm))
                                OutlinedButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                            )
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text("Open Usage Access settings") }
                            }
                        }
                    } else {
                        val others = otherAppsState.value
                        FtCard(contentPadding = FtSpacing.xs) {
                            Column {
                                if (others.isEmpty()) {
                                    Text("No other app caches measured yet.", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.padding(FtSpacing.md))
                                } else {
                                    others.forEachIndexed { index, app ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = FtSpacing.md, vertical = FtSpacing.sm),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(app.label, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface, maxLines = 1)
                                                Text(app.packageName, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1)
                                            }
                                            Text(SizeFormat.format(app.cacheBytes), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                                            Spacer(Modifier.width(FtSpacing.xs))
                                            FtCircleIconButton(
                                                icon = FtIcons.OpenExternal,
                                                contentDescription = "Open settings for ${app.label}",
                                                onClick = {
                                                    runCatching {
                                                        context.startActivity(
                                                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                                                .setData(android.net.Uri.parse("package:" + app.packageName))
                                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                                        )
                                                    }
                                                },
                                                containerColor = scheme.surfaceVariant.copy(alpha = 0.6f),
                                            )
                                        }
                                        if (index < others.lastIndex) {
                                            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(FtSpacing.xs))
                    Text(
                        "Measured at ${formatDateTime(System.currentTimeMillis())} · " +
                            "Android reports caches approximately; totals elsewhere may differ slightly.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(FtSpacing.xl))
                }
            }
        }
        SnackbarHost(hostState = snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = FtSpacing.xxl))
    }
}

@Composable
private fun UsageBar(fraction: Float) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(percent = 50)).background(scheme.surfaceVariant),
    ) {
        if (fraction > 0f) {
            Box(
                modifier = Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(8.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(scheme.primary),
            )
        }
    }
}

@Composable
private fun CareRow(label: String, value: String) {
    val scheme = MaterialTheme.colorScheme
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = FtSpacing.xs)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant, modifier = Modifier.weight(0.45f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, modifier = Modifier.weight(0.55f))
    }
}

private fun dirSize(dir: File): Long {
    if (!dir.exists()) return 0L
    return runCatching { dir.walkTopDown().filter { it.isFile }.sumOf { it.length() } }.getOrDefault(0L)
}

private fun computeCacheCategories(context: Context): List<CacheCategory> {
    val cache = context.cacheDir
    val thumbs = File(cache, "thumbs")
    val tempNames = listOf("compress_tmp", "archive_pick")
    val tempDirs = mutableListOf<File>()
    tempNames.forEach { name -> File(cache, name).takeIf { it.exists() }?.let { tempDirs += it } }
    cache.listFiles()?.filter { it.isDirectory && it.name.startsWith("extract_stage_") }?.let { tempDirs += it }
    val excluded = setOf(thumbs.absolutePath) + tempDirs.map { it.absolutePath }
    val appCacheOnly = cache.listFiles()?.filter { it.absolutePath !in excluded }?.sumOf { entry ->
        if (entry.isDirectory) dirSize(entry) else entry.length()
    } ?: 0L

    val categories = mutableListOf(
        CacheCategory(
            id = "app_cache",
            label = "App cache",
            detail = "Downloaded/in-flight working files (excludes thumbnails + temps)",
            dirs = cache.listFiles()?.filter { it.absolutePath !in excluded }?.toList() ?: emptyList(),
            sizeBytes = appCacheOnly,
        ),
        CacheCategory(
            id = "thumbs",
            label = "Thumbnail cache",
            detail = "Disk-cached previews for images, video, audio and PDFs",
            dirs = listOf(thumbs),
            sizeBytes = dirSize(thumbs),
        ),
        CacheCategory(
            id = "temp_work",
            label = "Temporary work files",
            detail = "Compression staging and archive extraction leftovers",
            dirs = tempDirs,
            sizeBytes = tempDirs.sumOf { dirSize(it) },
        ),
        CacheCategory(
            id = "code_cache",
            detail = "Generated code cache (rebuilt automatically)",
            label = "Code cache",
            dirs = listOfNotNull(context.codeCacheDir),
            sizeBytes = context.codeCacheDir?.let { dirSize(it) } ?: 0L,
        ),
    )
    context.externalCacheDir?.let { external ->
        categories += CacheCategory(
            id = "external_cache",
            label = "External cache",
            detail = "Shared-storage cache directory for this app",
            dirs = listOf(external),
            sizeBytes = dirSize(external),
        )
    }
    return categories
}

private fun readProcStatValues(): Pair<Long, Long>? = runCatching {
    val line = File("/proc/stat").readLines().firstOrNull { it.startsWith("cpu ") } ?: return null
    val parts = line.split(Regex("\\s+")).filter { it.isNotEmpty() }
    // cpu user nice system idle iowait irq softirq steal ...
    val numbers = parts.drop(1).mapNotNull { it.toLongOrNull() }
    if (numbers.size < 4) return null
    val idleAll = numbers[3] + numbers.getOrElse(4) { 0L }
    numbers.sum() to idleAll
}.getOrNull()

private suspend fun sampleCpu(context: Context): CpuSample = withContext(Dispatchers.IO) {
    val cores = Runtime.getRuntime().availableProcessors().coerceIn(1, 32)
    val maxFreq = (0 until cores).map { index ->
        runCatching {
            File("/sys/devices/system/cpu/cpu$index/cpufreq/scaling_max_freq").readText().trim().toIntOrNull()?.div(1000)
        }.getOrNull()
    }
    val curFreq = (0 until cores).map { index ->
        runCatching {
            File("/sys/devices/system/cpu/cpu$index/cpufreq/scaling_cur_freq").readText().trim().toIntOrNull()?.div(1000)
        }.getOrNull()
    }
    val load1 = runCatching {
        File("/proc/loadavg").readText().trim().split(Regex("\\s+")).firstOrNull()
    }.getOrNull()
    val first = readProcStatValues()
    delay(600)
    val second = readProcStatValues()
    var busy: Float? = null
    if (first != null && second != null) {
        val totalDelta = second.first - first.first
        val idleDelta = second.second - first.second
        if (totalDelta > 0) {
            busy = ((totalDelta - idleDelta).toFloat() / totalDelta.toFloat()) * 100f
        }
    }
    @Suppress("UNUSED_EXPRESSION")
    context
    CpuSample(busyPercent = busy, load1 = load1, coreMaxMhz = maxFreq, coreCurMhz = curFreq)
}

private fun hasUsageAccess(context: Context): Boolean = runCatching {
    val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as android.app.AppOpsManager
    val mode = appOps.checkOpNoThrow(
        android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
        Process.myUid(),
        context.packageName,
    )
    mode == android.app.AppOpsManager.MODE_ALLOWED
}.getOrDefault(false)

private fun ownStorageStatsText(context: Context): String? = runCatching {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
    val statsManager = context.getSystemService(Context.STORAGE_STATS_SERVICE) as StorageStatsManager
    val stats = statsManager.queryStatsForUid(StorageManager.UUID_DEFAULT, Process.myUid())
    "Android reports for FT-Files: app ${SizeFormat.format(stats.appBytes)} · data ${SizeFormat.format(stats.dataBytes)} · cache ${SizeFormat.format(stats.cacheBytes)}"
}.getOrNull()

private fun topOtherAppCaches(context: Context): List<OtherAppCache> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return emptyList()
    val statsManager = context.getSystemService(Context.STORAGE_STATS_SERVICE) as? StorageStatsManager ?: return emptyList()
    val pm = context.packageManager
    val apps = runCatching { pm.getInstalledApplications(0) }.getOrDefault(emptyList())
    val results = mutableListOf<OtherAppCache>()
    for (appInfo in apps) {
        if (appInfo.packageName == context.packageName) continue
        val cacheBytes = runCatching {
            statsManager.queryStatsForUid(StorageManager.UUID_DEFAULT, appInfo.uid).cacheBytes
        }.getOrNull() ?: continue
        if (cacheBytes <= 0) continue
        val label = runCatching { pm.getApplicationLabel(appInfo).toString() }.getOrDefault(appInfo.packageName)
        results += OtherAppCache(label = label, packageName = appInfo.packageName, cacheBytes = cacheBytes)
        if (results.size >= 200) break
    }
    return results.sortedByDescending { it.cacheBytes }.take(15)
}
