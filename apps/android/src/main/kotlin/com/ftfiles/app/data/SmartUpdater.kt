package com.ftfiles.app.data

import android.content.Context
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class SmartUpdateCandidate(
    val relativePath: String,
    val sourceFile: String,
    val mirrorTarget: String,
    val sizeBytes: Long,
    val changedAtMillis: Long,
)

data class SmartUpdateResult(
    val scanned: Int,
    val copied: Int,
    val replaced: Int,
    val unchanged: Int,
    val skipped: Int,
    val failed: List<String>,
    val atMillis: Long,
)

data class SmartUpdaterState(
    val running: Boolean = false,
    val sourceRoot: String? = null,
    val lastResult: SmartUpdateResult? = null,
    val error: String? = null,
)

/**
 * Smart updates system: watches a chosen source root (e.g. a cloned FT-Files
 * repository checkout) for important project files that changed, clones the
 * changed file into an app-private mirror directory, and replaces any existing
 * copy there — automatically. State is durable across runs; scans are checksum
 * based (SHA-256), not just timestamps.
 *
 * Because Android apps cannot hot-swap their own compiled code or resources at
 * runtime, changed sources land in app-private storage mirrors; rebuilding the
 * app picks them up. Nothing is ever written back into the source checkout.
 */
class SmartUpdater(private val context: Context) {

    private val stateFile: File get() = File(context.filesDir, "smart_updater_state.json")
    val mirrorRoot: File get() = File(context.filesDir, "smart_mirror")

    /** Extensions considered "important project files". */
    private val importantExtensions = setOf(
        "kt", "kts", "java", "xml", "json", "jsonc", "toml", "md", "png", "webp", "jpg", "svg",
        "sh", "ps1", "py", "rs", "c", "cpp", "h", "hpp", "aidl", "pro", "gradle", "lock", "properties", "txt",
    )

    private val excludedDirNames = setOf(
        "build", ".git", ".gradle", ".kotlin", ".idea", ".opencode", "node_modules", "target", ".cxx", ".externalNativeBuild",
    )

    private val _state = MutableStateFlow(loadState())
    val state: StateFlow<SmartUpdaterState> = _state.asStateFlow()

    fun setSourceRoot(path: String?) {
        val next = _state.value.copy(sourceRoot = path?.takeIf { it.isNotBlank() }, error = null)
        _state.value = next
        saveState(next)
    }

    fun setRunning(running: Boolean) {
        _state.value = _state.value.copy(running = running)
    }

    /** Scan [root] (or persisted source root) for changed important files, syncing them. */
    suspend fun scanAndSync(root: String? = null): SmartUpdateResult = withContext(Dispatchers.IO) {
        val sourceRootPath = root?.takeIf { it.isNotBlank() } ?: _state.value.sourceRoot
            ?: throw IllegalStateException("Choose a source repository folder first.")
        _state.value = _state.value.copy(running = true, error = null)
        try {
            val sourceRoot = File(sourceRootPath)
            require(sourceRoot.isDirectory) { "Source folder does not exist: $sourceRootPath" }
            val checksumState = loadChecksums().toMutableMap()
            val result = scanAndSyncDir(sourceRoot, checksumState)
            saveChecksums(checksumState)
            val next = _state.value.copy(running = false, lastResult = result, sourceRoot = sourceRoot.absolutePath)
            _state.value = next
            saveState(next)
            result
        } catch (e: Exception) {
            val next = _state.value.copy(running = false, error = e.message ?: "Smart update failed")
            _state.value = next
            throw e
        }
    }

    private fun scanAndSyncDir(root: File, checksumState: MutableMap<String, String>): SmartUpdateResult {
        var scanned = 0
        var copied = 0
        var replaced = 0
        var unchanged = 0
        var skipped = 0
        val failed = mutableListOf<String>()
        mirrorRoot.mkdirs()
        val rootPath = root.canonicalFile.absolutePath + File.separator

        root.walkTopDown()
            .onEnter { dir -> dir.name !in excludedDirNames || dir == root }
            .forEach { file ->
                if (!file.isFile) return@forEach
                val ext = file.name.substringAfterLast('.', "").lowercase()
                if (ext !in importantExtensions) {
                    skipped++
                    return@forEach
                }
                scanned++
                runCatching {
                    val canonical = file.canonicalFile.absolutePath
                    if (!canonical.startsWith(rootPath)) return@forEach
                    val relative = canonical.removePrefix(rootPath).replace(File.separatorChar, '/')
                    val target = File(mirrorRoot, relative)
                    val sourceSha = sha256(file)
                    val previousSha = checksumState[relative]
                    val targetSha = if (target.exists()) sha256(target) else null
                    if (sourceSha == previousSha && targetSha == sourceSha) {
                        unchanged++
                    } else {
                        val existed = target.exists()
                        target.parentFile?.mkdirs()
                        // Clone source → app-data mirror, replacing any existing copy atomically.
                        val tmp = File(target.parentFile, target.name + ".smart-tmp")
                        file.inputStream().use { input -> tmp.outputStream().use { out -> input.copyTo(out, bufferSize = 64 * 1024) } }
                        if (target.exists() && !target.delete()) target.outputStream().use { out -> tmp.inputStream().use { it.copyTo(out) } }
                        if (tmp.exists() && !tmp.renameTo(target)) {
                            target.outputStream().use { out -> tmp.inputStream().use { it.copyTo(out, bufferSize = 64 * 1024) } }
                            tmp.delete()
                        }
                        if (existed) replaced++ else copied++
                        checksumState[relative] = sourceSha
                    }
                }.onFailure { failed += "${file.name}: ${it.message}" }
            }
        return SmartUpdateResult(
            scanned = scanned,
            copied = copied,
            replaced = replaced,
            unchanged = unchanged,
            skipped = skipped,
            failed = failed.take(20),
            atMillis = System.currentTimeMillis(),
        )
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            var read: Int
            while (input.read(buffer).also { read = it } != -1) {
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun loadChecksums(): Map<String, String> = try {
        val file = File(context.filesDir, "smart_updater_checksums.json")
        if (!file.exists()) emptyMap() else {
            val obj = JSONObject(file.readText(Charsets.UTF_8))
            val keys = obj.keys()
            val map = mutableMapOf<String, String>()
            while (keys.hasNext()) {
                val key = keys.next()
                map[key] = obj.optString(key)
            }
            map
        }
    } catch (_: Exception) {
        emptyMap()
    }

    private fun saveChecksums(map: Map<String, String>) {
        runCatching {
            val obj = JSONObject()
            map.forEach { (key, value) -> obj.put(key, value) }
            File(context.filesDir, "smart_updater_checksums.json").writeText(obj.toString(), Charsets.UTF_8)
        }
    }

    private fun loadState(): SmartUpdaterState = try {
        if (!stateFile.exists()) SmartUpdaterState() else {
            val obj = JSONObject(stateFile.readText(Charsets.UTF_8))
            SmartUpdaterState(sourceRoot = obj.optString("sourceRoot").ifBlank { null })
        }
    } catch (_: Exception) {
        SmartUpdaterState()
    }

    private fun saveState(state: SmartUpdaterState) {
        runCatching {
            val obj = JSONObject().put("sourceRoot", state.sourceRoot ?: "")
            stateFile.writeText(obj.toString(), Charsets.UTF_8)
        }
    }
}
