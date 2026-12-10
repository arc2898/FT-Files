package com.ftfiles.app.data.plugins

import android.content.Context
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.ftfiles.engines.archive.ZipArchiveEngine
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Online plugin delivery (Milestone 7 foundation).
 *
 * Trust model: the index is fetched over HTTPS from the project's GitHub
 * repository (raw.githubusercontent.com). Every pack download is verified
 * against the SHA-256 published in the index before extraction, extraction
 * itself is zip-slip safe, and packs are declarative (manifest + assets) —
 * no downloaded code ever executes inside FT-Files.
 */
object PluginDefaults {
    /** Default online plugin index (the project's own GitHub repository). */
    const val DEFAULT_INDEX_URL = "https://raw.githubusercontent.com/arc2898/FT-Files/main/plugins/index.json"
    const val MAX_PACK_BYTES = 25L * 1024 * 1024
    const val MAX_INDEX_BYTES: Long = 1024L * 1024L
}

internal fun isValidPluginId(id: String): Boolean {
    if (id.length !in 1..128 || id.contains("..")) return false
    return PLUGIN_ID_PATTERN.matches(id)
}

internal fun isValidPluginSha256(value: String): Boolean =
    SHA256_PATTERN.matches(value)

private val PLUGIN_ID_PATTERN = Regex("[A-Za-z0-9](?:[A-Za-z0-9._-]{0,126}[A-Za-z0-9])?")
private val SHA256_PATTERN = Regex("[0-9a-fA-F]{64}")

internal inline fun <T> runPluginOperation(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (failure: Exception) {
    Result.failure(failure)
}

data class RemotePlugin(
    val id: String,
    val name: String,
    val version: String,
    val author: String,
    val description: String,
    val kind: String,
    val downloadUrl: String,
    val sha256: String,
    val sizeBytes: Long,
)

data class InstalledPlugin(
    val id: String,
    val name: String,
    val version: String,
    val author: String,
    val kind: String,
    val dir: File,
)

class PluginRepository(private val context: Context) {

    fun pluginsRoot(): File = File(context.filesDir, "plugins").apply { mkdirs() }

    fun indexUrl(configured: String): String = configured.ifBlank { PluginDefaults.DEFAULT_INDEX_URL }

    suspend fun fetchIndex(configuredUrl: String): Result<List<RemotePlugin>> = withContext(Dispatchers.IO) {
        val url = indexUrl(configuredUrl)
        val coroutineContext = currentCoroutineContext()
        runPluginOperation {
            coroutineContext.ensureActive()
            requireHttps(url)
            val text = httpGetText(url, PluginDefaults.MAX_INDEX_BYTES) { coroutineContext.ensureActive() }
            val root = JSONObject(text)
            val arr = root.optJSONArray("plugins")
                ?: return@runPluginOperation emptyList<RemotePlugin>()
            val results = mutableListOf<RemotePlugin>()
            val seenIds = mutableSetOf<String>()
            for (i in 0 until arr.length()) {
                coroutineContext.ensureActive()
                val entry = arr.optJSONObject(i) ?: continue
                val id = entry.optString("id")
                val downloadUrl = entry.optString("url")
                val sha = entry.optString("sha256")
                val sizeBytes = entry.optLong("sizeBytes", -1L)

                if (!isValidPluginId(id) || !seenIds.add(id)) continue
                if (!isValidPluginSha256(sha)) continue
                if (sizeBytes !in 1..PluginDefaults.MAX_PACK_BYTES) continue
                if (runCatching { requireHttps(downloadUrl) }.isFailure) continue

                results += RemotePlugin(
                    id = id,
                    name = entry.optString("name", id).take(MAX_METADATA_TEXT_LENGTH),
                    version = entry.optString("version", "?").take(MAX_METADATA_TEXT_LENGTH),
                    author = entry.optString("author", "").take(MAX_METADATA_TEXT_LENGTH),
                    description = entry.optString("description", "").take(MAX_METADATA_TEXT_LENGTH),
                    kind = entry.optString("kind", "icon-pack").take(MAX_METADATA_TEXT_LENGTH),
                    downloadUrl = downloadUrl,
                    sha256 = sha.lowercase(),
                    sizeBytes = sizeBytes,
                )
            }
            results
        }
    }

    suspend fun install(remote: RemotePlugin): Result<InstalledPlugin> = withContext(Dispatchers.IO) {
        val coroutineContext = currentCoroutineContext()
        runPluginOperation {
            coroutineContext.ensureActive()
            requireValidRemotePlugin(remote)
            requireHttps(remote.downloadUrl)

            val root = pluginsRoot()
            val stagingDownload = File(context.cacheDir, "plugin_dl_${remote.id}.zip")
            val stagingDir = File(root, ".staging-${remote.id}")
            val destDir = File(root, remote.id)

            try {
                downloadToFile(remote.downloadUrl, stagingDownload, PluginDefaults.MAX_PACK_BYTES) {
                    coroutineContext.ensureActive()
                }
                coroutineContext.ensureActive()
                require(stagingDownload.length() == remote.sizeBytes) {
                    "Downloaded size does not match the plugin index for ${remote.id}."
                }
                val actualSha = sha256File(stagingDownload) { coroutineContext.ensureActive() }
                require(actualSha.equals(remote.sha256, ignoreCase = true)) {
                    "Checksum mismatch for ${remote.id} — refusing to install (possible tampering or wrong index)."
                }

                stagingDir.deleteRecursively()
                check(stagingDir.mkdirs()) { "Could not create plugin staging directory" }
                coroutineContext.ensureActive()
                stagingDownload.inputStream().use { input ->
                    ZipArchiveEngine.extractToDirectory(input, stagingDir)
                }
                coroutineContext.ensureActive()

                val stagedManifest = parseManifest(stagingDir)
                require(stagedManifest.optString("id") == remote.id) {
                    "Plugin manifest ID does not match the signed index entry."
                }

                // Keep the old pack until the new, verified tree is ready to swap.
                val backupDir = File(root, ".backup-${remote.id}-${System.nanoTime()}")
                val hadPreviousInstall = destDir.exists()
                if (hadPreviousInstall) {
                    check(destDir.renameTo(backupDir)) { "Could not preserve the existing plugin before update" }
                }
                try {
                    check(stagingDir.renameTo(destDir)) { "Could not install pack files" }
                } catch (installFailure: Exception) {
                    if (hadPreviousInstall && backupDir.exists() && !backupDir.renameTo(destDir)) {
                        installFailure.addSuppressed(
                            IllegalStateException("The previous plugin is preserved at ${backupDir.absolutePath}"),
                        )
                    }
                    throw installFailure
                }

                if (hadPreviousInstall) backupDir.deleteRecursively()
                val manifest = parseManifest(destDir)
                InstalledPlugin(
                    id = remote.id,
                    name = manifest.optString("name", remote.id),
                    version = manifest.optString("version", remote.version),
                    author = manifest.optString("author", remote.author),
                    kind = manifest.optString("kind", remote.kind),
                    dir = destDir,
                )
            } finally {
                stagingDownload.delete()
                stagingDir.deleteRecursively()
            }
        }
    }

    private fun requireValidRemotePlugin(remote: RemotePlugin) {
        require(isValidPluginId(remote.id)) { "Invalid plugin ID" }
        require(isValidPluginSha256(remote.sha256)) { "Invalid plugin SHA-256 checksum" }
        require(remote.sizeBytes in 1..PluginDefaults.MAX_PACK_BYTES) {
            "Plugin size is missing or exceeds the ${PluginDefaults.MAX_PACK_BYTES / (1024 * 1024)} MiB safety limit"
        }
    }

    fun listInstalled(): List<InstalledPlugin> {
        val root = pluginsRoot()
        val dirs = root.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") } ?: return emptyList()
        return dirs.mapNotNull { dir ->
            runCatching {
                val manifest = parseManifest(dir)
                InstalledPlugin(
                    id = manifest.optString("id", dir.name),
                    name = manifest.optString("name", dir.name),
                    version = manifest.optString("version", "?"),
                    author = manifest.optString("author", ""),
                    kind = manifest.optString("kind", "icon-pack"),
                    dir = dir,
                )
            }.getOrNull()
        }.sortedBy { it.name.lowercase() }
    }

    /** Builds ImageVectors from a declarative icon-pack manifest (path-data glyphs). */
    fun loadIconMappings(pluginDir: File): Map<String, ImageVector> {
        val manifest = parseManifest(pluginDir)
        val icons = manifest.optJSONObject("icons") ?: return emptyMap()
        val mappings = mutableMapOf<String, ImageVector>()
        val keys = icons.keys()
        while (keys.hasNext()) {
            val semanticId = keys.next()
            val spec = icons.optJSONObject(semanticId) ?: continue
            val pathData = spec.optString("path")
            if (pathData.isBlank()) continue
            val strokeWidth = spec.optDouble("strokeWidth", 1.7).toFloat()
            val filled = spec.optBoolean("fill", false)
            runCatching {
                val nodes = androidx.compose.ui.graphics.vector.PathParser()
                    .parsePathString(pathData)
                    .toNodes()
                mappings[semanticId] = ImageVector.Builder(
                    name = semanticId,
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24f,
                    viewportHeight = 24f,
                ).addPath(
                    pathData = nodes,
                    fill = if (filled) SolidColor(Color.Black) else null,
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = strokeWidth,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                ).build()
            }
        }
        return mappings
    }

    fun removeInstalled(id: String): Boolean {
        if (!isValidPluginId(id)) return false
        val root = pluginsRoot().canonicalFile
        val dir = File(root, id)
        if (dir.canonicalFile.parentFile != root) return false
        return !dir.exists() || dir.deleteRecursively()
    }

    private fun parseManifest(dir: File): JSONObject {
        val manifestFile = File(dir, "manifest.json")
        require(manifestFile.exists()) { "Pack is missing manifest.json" }
        return JSONObject(manifestFile.readText(Charsets.UTF_8))
    }

    private fun requireHttps(rawUrl: String) {
        val url = URL(rawUrl)
        require(
            url.protocol.equals("https", ignoreCase = true) &&
                url.host.isNotBlank() &&
                url.userInfo == null,
        ) { "Only credential-free HTTPS URLs are accepted" }
    }

    private fun openHttpsConnection(
        rawUrl: String,
        acceptJson: Boolean = false,
        checkActive: () -> Unit = {},
    ): HttpURLConnection {
        var currentUrl = URL(rawUrl)
        repeat(MAX_HTTP_REDIRECTS + 1) {
            checkActive()
            requireHttps(currentUrl.toExternalForm())
            val connection = (currentUrl.openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = if (acceptJson) 15_000 else 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "FT-Files PluginClient")
                if (acceptJson) setRequestProperty("Accept", "application/json")
            }
            val responseCode = try {
                connection.responseCode
            } catch (failure: Throwable) {
                connection.disconnect()
                throw failure
            }

            if (responseCode in 300..399) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                require(!location.isNullOrBlank()) { "Plugin server returned a redirect without a Location header" }
                currentUrl = URL(currentUrl, location)
            } else {
                return connection
            }
        }
        throw IllegalArgumentException("Plugin server exceeded the redirect limit")
    }

    private fun httpGetText(
        url: String,
        maxBytes: Long,
        checkActive: () -> Unit,
    ): String {
        val connection = openHttpsConnection(url, acceptJson = true, checkActive = checkActive)
        try {
            val code = connection.responseCode
            require(code in 200..299) { "Plugin index request failed (HTTP $code)" }
            val bytes = connection.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0L
                var read: Int
                while (input.read(buffer).also { read = it } != -1) {
                    checkActive()
                    total += read
                    require(total <= maxBytes) { "Plugin index is unexpectedly large" }
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            }
            return String(bytes, Charsets.UTF_8)
        } finally {
            connection.disconnect()
        }
    }

    private fun downloadToFile(
        url: String,
        dest: File,
        maxBytes: Long,
        checkActive: () -> Unit,
    ) {
        val connection = openHttpsConnection(url, checkActive = checkActive)
        try {
            val code = connection.responseCode
            require(code in 200..299) { "Pack download failed (HTTP $code)" }
            connection.inputStream.use { input ->
                dest.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        checkActive()
                        total += read
                        require(total <= maxBytes) { "Pack exceeds the ${maxBytes / (1024 * 1024)} MiB safety limit" }
                        out.write(buffer, 0, read)
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val MAX_HTTP_REDIRECTS = 5
        const val MAX_METADATA_TEXT_LENGTH = 512
    }

    private fun sha256File(file: File, checkActive: () -> Unit): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            var read: Int
            while (input.read(buffer).also { read = it } != -1) {
                checkActive()
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}

/** Minimal SVG path parser (M/L/H/V/C/Z, absolute + relative) for pack glyphs. */
object SvgPathParser {

    fun parse(pathData: String): Path {
        val path = Path()
        val tokens = TOKEN_REGEX.findAll(pathData).map { it.value }.toList()
        var index = 0
        var currentX = 0f
        var currentY = 0f
        var startX = 0f
        var startY = 0f
        var command: Char = 'M'

        fun hasNumber(): Boolean = index < tokens.size && (tokens[index][0].isDigit() || tokens[index][0] == '.' || tokens[index][0] == '-')
        fun nextNumber(): Float = tokens[index++].toFloat()

        while (index < tokens.size) {
            val token = tokens[index]
            if (token.length == 1 && token[0].isLetter()) {
                command = token[0]
                index++
                if (command == 'Z' || command == 'z') {
                    path.close()
                    currentX = startX
                    currentY = startY
                    continue
                }
            }
            when (command) {
                'M', 'm' -> {
                    if (!hasNumber()) break
                    val x = nextNumber()
                    val y = nextNumber()
                    val nx = if (command == 'M') x else currentX + x
                    val ny = if (command == 'M') y else currentY + y
                    path.moveTo(nx, ny)
                    currentX = nx; currentY = ny; startX = nx; startY = ny
                    command = if (command == 'M') 'L' else 'l'
                }
                'L', 'l' -> {
                    if (!hasNumber()) break
                    val x = nextNumber()
                    val y = nextNumber()
                    val nx = if (command == 'L') x else currentX + x
                    val ny = if (command == 'L') y else currentY + y
                    path.lineTo(nx, ny)
                    currentX = nx; currentY = ny
                }
                'H', 'h' -> {
                    if (!hasNumber()) break
                    val x = nextNumber()
                    val nx = if (command == 'H') x else currentX + x
                    path.lineTo(nx, currentY)
                    currentX = nx
                }
                'V', 'v' -> {
                    if (!hasNumber()) break
                    val y = nextNumber()
                    val ny = if (command == 'V') y else currentY + y
                    path.lineTo(currentX, ny)
                    currentY = ny
                }
                'C', 'c' -> {
                    if (!hasNumber()) break
                    val x1 = nextNumber(); val y1 = nextNumber()
                    val x2 = nextNumber(); val y2 = nextNumber()
                    val x3 = nextNumber(); val y3 = nextNumber()
                    if (command == 'C') {
                        path.cubicTo(x1, y1, x2, y2, x3, y3)
                        currentX = x3; currentY = y3
                    } else {
                        path.cubicTo(currentX + x1, currentY + y1, currentX + x2, currentY + y2, currentX + x3, currentY + y3)
                        currentX += x3; currentY += y3
                    }
                }
                else -> {
                    // Unknown command letter: skip token to avoid looping forever.
                    if (index < tokens.size && tokens[index].length == 1 && tokens[index][0].isLetter()) index++ else break
                }
            }
        }
        return path
    }

    private val TOKEN_REGEX = Regex("[AaCcHhLlMmVvZz]|-?\\d*\\.?\\d+(?:e[-+]?\\d+)?")
}
