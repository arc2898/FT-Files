package com.ftfiles.app.data.googledrive

import com.ftfiles.core.model.FileEntry
import com.ftfiles.core.model.FileTypes
import com.ftfiles.core.model.Providers
import com.ftfiles.core.model.StorageCapability
import com.ftfiles.core.model.StorageError
import com.ftfiles.core.model.StorageResult
import com.ftfiles.storage.StorageProvider
import com.ftfiles.storage.StorageException
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val DRIVE_API = "https://www.googleapis.com/drive/v3"
private const val DRIVE_UPLOAD = "https://www.googleapis.com/upload/drive/v3"
private const val FOLDER_MIME = "application/vnd.google-apps.folder"

/**
 * Google Drive (API v3) storage provider. One provider instance serves every
 * mounted account; locators are `gdrive:<accountId>:<fileId>` with `root`
 * as the My Drive root. Google-native documents (Docs/Sheets/Slides) are
 * reported as unsupported for download until export formats land — listing
 * and metadata still work for them.
 */
class GoogleDriveProvider(
    private val accounts: GoogleDriveAccounts,
    private val credentials: () -> Pair<String, String>,
) : StorageProvider {

    override val providerId: String = Providers.GOOGLE_DRIVE

    override fun capabilities(): Set<StorageCapability> = setOf(
        StorageCapability.READ,
        StorageCapability.WRITE,
        StorageCapability.CREATE_DIRECTORY,
        StorageCapability.RENAME,
        StorageCapability.DELETE,
    )

    private data class ParsedLocator(val account: DriveAccount, val fileId: String)

    private fun parse(locator: String): ParsedLocator {
        val parts = locator.split(":", limit = 3)
        require(parts.size == 3 && parts[0] == "gdrive") { "Invalid Drive locator" }
        val account = accounts.accounts.value.firstOrNull { it.id == parts[1] }
            ?: throw StorageException(StorageError.PermissionDenied("Google Drive account no longer connected"))
        return ParsedLocator(account, parts[2])
    }

    private fun locatorFor(accountId: String, fileId: String): String = "gdrive:$accountId:$fileId"

    private suspend fun token(account: DriveAccount): String {
        val (clientId, secret) = credentials()
        if (clientId.isBlank()) {
            throw StorageException(StorageError.PermissionDenied("Google OAuth Client ID is not configured (Settings → Storage & USB → Google Drive)"))
        }
        return accounts.validAccessToken(account, clientId, secret)
    }

    private suspend fun apiGet(account: DriveAccount, url: String): JSONObject {
        val connection = openConnection(account, url, "GET")
        try {
            val text = readResponse(connection)
            return JSONObject(text)
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun apiSend(account: DriveAccount, url: String, method: String, body: JSONObject?): JSONObject {
        val connection = openConnection(account, url, method)
        try {
            if (body != null) {
                connection.setRequestProperty("Content-Type", "application/json")
                val bytes = body.toString().toByteArray(Charsets.UTF_8)
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.outputStream.use { it.write(bytes) }
            }
            val text = readResponse(connection)
            return if (text.isBlank()) JSONObject() else JSONObject(text)
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun openConnection(account: DriveAccount, url: String, method: String): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.requestMethod = method
        connection.connectTimeout = 10_000
        connection.readTimeout = 60_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("Authorization", "Bearer ${token(account)}")
        return connection
    }

    private fun readResponse(connection: HttpURLConnection): String {
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val text = stream?.readBytes()?.toString(Charsets.UTF_8) ?: ""
        if (code !in 200..299) {
            val message = runCatching { JSONObject(text).optJSONObject("error")?.optString("message") }.getOrNull()
            throw StorageException(
                when (code) {
                    401, 403 -> StorageError.PermissionDenied(message ?: "Google Drive denied access (HTTP $code)")
                    404 -> StorageError.NotFound("Drive file not found")
                    else -> StorageError.IoFailure(message ?: "Drive API error (HTTP $code)")
                },
            )
        }
        return text
    }

    private fun entryFromJson(accountId: String, json: JSONObject, parentLocator: String?): FileEntry {
        val mime = json.optString("mimeType")
        val isFolder = mime == FOLDER_MIME
        return FileEntry(
            name = json.optString("name"),
            locator = locatorFor(accountId, json.optString("id")),
            isDirectory = isFolder,
            providerId = providerId,
            sizeBytes = json.optString("size").toLongOrNull(),
            lastModifiedMillis = parseRfc3339(json.optString("modifiedTime")),
            mimeType = if (isFolder) null else mime.ifBlank { null },
            parentLocator = parentLocator,
        )
    }

    private fun parseRfc3339(value: String?): Long? {
        if (value.isNullOrBlank()) return null
        val patterns = listOf("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", "yyyy-MM-dd'T'HH:mm:ss'Z'")
        for (pattern in patterns) {
            val format = SimpleDateFormat(pattern, Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
            runCatching { return format.parse(value)?.time }
        }
        return null
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    override suspend fun listChildren(locator: String): StorageResult<List<FileEntry>> =
        withContext(Dispatchers.IO) {
            runDriveStorage {
                val parsed = parse(locator)
                val query = "'${parsed.fileId}' in parents and trashed = false"
                val url = "$DRIVE_API/files?q=${enc(query)}" +
                    "&fields=files(id,name,mimeType,size,modifiedTime,parents)" +
                    "&pageSize=200&supportsAllDrives=true&includeItemsFromAllDrives=true"
                val response = apiGet(parsed.account, url)
                val files = response.optJSONArray("files") ?: org.json.JSONArray()
                val results = mutableListOf<FileEntry>()
                for (i in 0 until files.length()) {
                    results += entryFromJson(parsed.account.id, files.getJSONObject(i), locator)
                }
                results
            }
        }

    override suspend fun getMetadata(locator: String): StorageResult<FileEntry> =
        withContext(Dispatchers.IO) {
            runDriveStorage {
                val parsed = parse(locator)
                val url = "$DRIVE_API/files/${enc(parsed.fileId)}?fields=id,name,mimeType,size,modifiedTime,parents&supportsAllDrives=true"
                entryFromJson(parsed.account.id, apiGet(parsed.account, url), parentLocator = null)
            }
        }

    override suspend fun openRead(locator: String): StorageResult<InputStream> =
        withContext(Dispatchers.IO) {
            runDriveStorage {
                val parsed = parse(locator)
                val metadataUrl = "$DRIVE_API/files/${enc(parsed.fileId)}?fields=id,mimeType,name&supportsAllDrives=true"
                val metadata = apiGet(parsed.account, metadataUrl)
                val mime = metadata.optString("mimeType")
                if (mime.startsWith("application/vnd.google-apps.")) {
                    throw StorageException(StorageError.Unsupported("Google-native document download (export)"))
                }
                val connection = openConnection(parsed.account, "$DRIVE_API/files/${enc(parsed.fileId)}?alt=media&supportsAllDrives=true", "GET")
                // Caller owns the stream (and the connection behind it).
                connection.inputStream
            }
        }

    override suspend fun openWrite(locator: String, truncate: Boolean): StorageResult<OutputStream> =
        withContext(Dispatchers.IO) {
            runDriveStorage {
                val parsed = parse(locator)
                object : ByteArrayOutputStream(64 * 1024) {
                    override fun close() {
                        super.close()
                        runBlocking(Dispatchers.IO) {
                            upload(parsed.account, parsed.fileId, toByteArray())
                        }
                    }
                }
            }
        }

    private suspend fun upload(account: DriveAccount, fileId: String, bytes: ByteArray) {
        val connection = openConnection(account, "$DRIVE_UPLOAD/files/${URLEncoder.encode(fileId, "UTF-8")}?uploadType=media&supportsAllDrives=true", "PATCH")
        try {
            connection.setRequestProperty("Content-Type", "application/octet-stream")
            connection.setFixedLengthStreamingMode(bytes.size)
            connection.outputStream.use { it.write(bytes) }
            readResponse(connection)
        } finally {
            connection.disconnect()
        }
    }

    override suspend fun createDirectory(parentLocator: String, name: String): StorageResult<FileEntry> =
        withContext(Dispatchers.IO) {
            runDriveStorage {
                val parsed = parse(parentLocator)
                val body = JSONObject()
                    .put("name", name)
                    .put("mimeType", FOLDER_MIME)
                    .put("parents", org.json.JSONArray().put(parsed.fileId))
                val created = apiSend(parsed.account, "$DRIVE_API/files?supportsAllDrives=true", "POST", body)
                entryFromJson(parsed.account.id, created, parentLocator)
            }
        }

    override suspend fun createFile(parentLocator: String, name: String, mimeType: String?): StorageResult<FileEntry> =
        withContext(Dispatchers.IO) {
            runDriveStorage {
                val parsed = parse(parentLocator)
                val mime = mimeType ?: FileTypes.mimeForExtension(FileTypes.extensionOf(name)) ?: "application/octet-stream"
                val body = JSONObject()
                    .put("name", name)
                    .put("mimeType", mime)
                    .put("parents", org.json.JSONArray().put(parsed.fileId))
                val created = apiSend(parsed.account, "$DRIVE_API/files?supportsAllDrives=true", "POST", body)
                entryFromJson(parsed.account.id, created, parentLocator)
            }
        }

    override suspend fun rename(locator: String, newName: String): StorageResult<FileEntry> =
        withContext(Dispatchers.IO) {
            runDriveStorage {
                val parsed = parse(locator)
                val body = JSONObject().put("name", newName)
                val updated = apiSend(parsed.account, "$DRIVE_API/files/${enc(parsed.fileId)}?supportsAllDrives=true", "PATCH", body)
                entryFromJson(parsed.account.id, updated, parentLocator = null)
            }
        }

    override suspend fun delete(locator: String): StorageResult<Unit> =
        withContext(Dispatchers.IO) {
            runDriveStorage {
                val parsed = parse(locator)
                apiSend(parsed.account, "$DRIVE_API/files/${enc(parsed.fileId)}?supportsAllDrives=true", "DELETE", null)
                Unit
            }
        }

    override suspend fun copy(
        sourceLocator: String,
        destinationDirectoryLocator: String,
        name: String?,
    ): StorageResult<FileEntry> = withContext(Dispatchers.IO) {
        runDriveStorage {
            val source = parse(sourceLocator)
            val dest = parse(destinationDirectoryLocator)
            require(source.account.id == dest.account.id) { "Cross-account Drive copy is not supported" }
            val sourceMeta = apiGet(source.account, "$DRIVE_API/files/${enc(source.fileId)}?fields=name&supportsAllDrives=true")
            val body = JSONObject()
                .put("name", name ?: sourceMeta.optString("name"))
                .put("parents", org.json.JSONArray().put(dest.fileId))
            val copied = apiSend(source.account, "$DRIVE_API/files/${enc(source.fileId)}/copy?supportsAllDrives=true", "POST", body)
            entryFromJson(source.account.id, copied, destinationDirectoryLocator)
        }
    }

    override suspend fun move(
        sourceLocator: String,
        destinationDirectoryLocator: String,
        name: String?,
    ): StorageResult<FileEntry> = withContext(Dispatchers.IO) {
        runDriveStorage {
            val source = parse(sourceLocator)
            val dest = parse(destinationDirectoryLocator)
            require(source.account.id == dest.account.id) { "Cross-account Drive move is not supported" }
            val meta = apiGet(source.account, "$DRIVE_API/files/${enc(source.fileId)}?fields=parents,name&supportsAllDrives=true")
            val parents = meta.optJSONArray("parents") ?: org.json.JSONArray()
            val previousParent = if (parents.length() > 0) parents.optString(0) else ""
            val url = "$DRIVE_API/files/${enc(source.fileId)}?supportsAllDrives=true" +
                "&addParents=${enc(dest.fileId)}" +
                (if (previousParent.isNotBlank()) "&removeParents=${enc(previousParent)}" else "")
            val body = JSONObject()
            if (name != null) body.put("name", name)
            val updated = apiSend(source.account, url, "PATCH", body)
            entryFromJson(source.account.id, updated, destinationDirectoryLocator)
        }
    }
}

private inline fun <T> runDriveStorage(block: () -> T): StorageResult<T> = try {
    StorageResult.Success(block())
} catch (e: StorageException) {
    StorageResult.Failure(e.error)
} catch (e: SecurityException) {
    StorageResult.Failure(StorageError.PermissionDenied(e.message ?: "Permission denied"))
} catch (e: Exception) {
    StorageResult.Failure(StorageError.IoFailure(e.message ?: e.javaClass.simpleName))
}
