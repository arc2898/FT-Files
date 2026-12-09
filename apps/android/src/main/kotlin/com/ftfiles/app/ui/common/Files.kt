package com.ftfiles.app.ui.common

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.core.content.FileProvider
import com.ftfiles.core.model.FileEntry
import com.ftfiles.core.model.FileTypes
import com.ftfiles.storage.StorageProvider
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun formatDateTime(millis: Long?): String {
    if (millis == null || millis <= 0) return "Unknown"
    return SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(Date(millis))
}

fun formatDate(millis: Long?): String {
    if (millis == null || millis <= 0) return "Unknown"
    return SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(millis))
}

/**
 * Opens/shares real files through Android's intent system.
 *
 * Shared-storage files are exposed as ExternalStorageProvider document URIs
 * (or verified MediaStore URIs) — never raw file:// URIs, which stock Android
 * blocks across app boundaries. Returns success so callers can record real
 * history only when an app actually launched.
 */
object FileIntents {

    private fun volumeSegment(context: Context, rootLocator: String): String? {
        val primaryPath = Environment.getExternalStorageDirectory().absolutePath
        if (rootLocator == primaryPath) return "primary"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val sm = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
            val volume: StorageVolume? = sm?.storageVolumes?.firstOrNull { it.directory?.absolutePath == rootLocator }
            return volume?.uuid ?: if (rootLocator.startsWith("/storage/")) "primary" else null
        }
        return if (rootLocator.startsWith("/storage/")) "primary" else null
    }

    fun resolveUri(context: Context, entry: FileEntry, rootLocator: String?): Uri? {
        val locator = entry.locator
        if (locator.startsWith("content://")) return runCatching { Uri.parse(locator) }.getOrNull()
        val file = File(locator)
        if (!file.exists()) return null

        val internalRoots = listOfNotNull(
            context.filesDir,
            context.cacheDir,
            context.externalCacheDir,
            try { context.getExternalFilesDir(null) } catch (_: Exception) { null },
        )
        if (internalRoots.any { root -> file.absolutePath == root.absolutePath || file.absolutePath.startsWith(root.absolutePath + File.separator) }) {
            return runCatching {
                FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
            }.getOrNull()
        }

        if (rootLocator != null) {
            val segment = volumeSegment(context, rootLocator)
            val root = rootLocator.trimEnd('/')
            if (segment != null && file.absolutePath.startsWith(root + "/")) {
                val relative = file.absolutePath.removePrefix(root + "/")
                return runCatching {
                    DocumentsContract.buildDocumentUri(
                        "com.android.externalstorage.documents",
                        "$segment:$relative",
                    )
                }.getOrNull()
            }
        }

        // Best-effort MediaStore lookup by legacy DATA path.
        return runCatching {
            context.contentResolver.query(
                MediaStore.Files.getContentUri("external"),
                arrayOf(MediaStore.MediaColumns._ID),
                "${MediaStore.MediaColumns.DATA} = ?",
                arrayOf(file.absolutePath),
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) ContentUris.withAppendedId(MediaStore.Files.getContentUri("external"), cursor.getLong(0)) else null
            }
        }.getOrNull()
    }

    fun open(context: Context, entry: FileEntry, rootLocator: String?, onError: (String) -> Unit): Boolean {
        val uri = resolveUri(context, entry, rootLocator)
        if (uri == null) {
            onError("Android did not provide a shareable location for “${entry.name}”. Grant storage access or choose the folder in Settings.")
            return false
        }
        val mime = entry.mimeType ?: FileTypes.mimeForExtension(entry.extension) ?: "*/*"
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newUri(context.contentResolver, entry.name, uri)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            onError("No installed app can open “${entry.name}” ($mime).")
            false
        } catch (_: SecurityException) {
            onError("Android denied access to “${entry.name}”. The grant may have been revoked.")
            false
        } catch (_: Exception) {
            onError("Could not open “${entry.name}”.")
            false
        }
    }

    fun share(context: Context, entry: FileEntry, rootLocator: String?, onError: (String) -> Unit): Boolean {
        val uri = resolveUri(context, entry, rootLocator)
        if (uri == null) {
            onError("Android did not provide a shareable location for “${entry.name}”.")
            return false
        }
        val mime = entry.mimeType ?: FileTypes.mimeForExtension(entry.extension) ?: "*/*"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newUri(context.contentResolver, entry.name, uri)
        }
        return try {
            context.startActivity(Intent.createChooser(intent, "Share ${entry.name}"))
            true
        } catch (_: Exception) {
            onError("No app available to share “${entry.name}”.")
            false
        }
    }
}

/** Bounded in-memory thumbnail cache (sampled decodes only — originals are never fully loaded for lists). */
object ThumbCache {
    private val cache = object : LinkedHashMap<String, Bitmap>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean = size > 64
    }

    @Synchronized fun get(key: String): Bitmap? = cache[key]
    @Synchronized fun put(key: String, bitmap: Bitmap) { cache[key] = bitmap }
}

@Composable
fun rememberFileThumbnail(context: Context, entry: FileEntry, maxPx: Int = 320): State<Bitmap?> =
    rememberRichThumbnail(context, entry, maxPx)

/** Larger preview bitmap (image decode / video still / PDF first page / audio art). */
@Composable
fun rememberPreviewBitmap(context: Context, entry: FileEntry, maxPx: Int = 1024): State<Bitmap?> =
    rememberRichThumbnail(context, entry, maxPx)

/**
 * Rich thumbnail system: sampled image decodes, video frame grabs, audio
 * embedded artwork and PDF first-page renders — backed by a bounded memory
 * cache plus a disk cache in cacheDir/thumbs (cleanable in Device Care).
 * Originals are never fully decoded for list thumbnails.
 */
@Composable
fun rememberRichThumbnail(context: Context, entry: FileEntry, maxPx: Int = 320): State<Bitmap?> {
    val cacheKey = entry.locator + "|" + (entry.sizeBytes ?: -1L) + "|" + (entry.lastModifiedMillis ?: -1L) + "@" + maxPx
    return produceState<Bitmap?>(
        initialValue = ThumbCache.get(cacheKey),
        entry.locator,
        entry.providerId,
        maxPx,
        entry.sizeBytes,
        entry.lastModifiedMillis,
    ) {
        val memoryHit = ThumbCache.get(cacheKey)
        if (memoryHit != null) {
            value = memoryHit
            return@produceState
        }
        value = withContext(Dispatchers.IO) {
            val diskHit = readDiskThumb(context, cacheKey)
            if (diskHit != null) {
                ThumbCache.put(cacheKey, diskHit)
                return@withContext diskHit
            }
            val decoded = runCatching {
                when {
                    FileTypes.isImage(entry.name, entry.mimeType) -> decodeImageThumb(context, entry, maxPx)
                    FileTypes.isVideo(entry.name, entry.mimeType) -> videoThumb(context, entry, maxPx)
                    FileTypes.categoryFor(entry.name, entry.mimeType) == com.ftfiles.core.model.FileCategory.AUDIO ->
                        audioArtThumb(context, entry, maxPx)
                    FileTypes.isPdf(entry.name, entry.mimeType) -> pdfThumb(context, entry, maxPx)
                    else -> null
                }
            }.getOrNull()
            if (decoded != null) {
                ThumbCache.put(cacheKey, decoded)
                writeDiskThumb(context, cacheKey, decoded)
            }
            decoded
        }
    }
}

private fun openEntryStream(context: Context, entry: FileEntry): java.io.InputStream? =
    if (entry.locator.startsWith("content://")) {
        runCatching { context.contentResolver.openInputStream(Uri.parse(entry.locator)) }.getOrNull()
    } else {
        val file = File(entry.locator)
        if (file.exists() && file.isFile) runCatching { file.inputStream() }.getOrNull() else null
    }

private fun scaleToMax(decoded: Bitmap, maxPx: Int): Bitmap {
    val largest = maxOf(decoded.width, decoded.height)
    if (largest <= maxPx) return decoded
    val scale = maxPx.toFloat() / largest.toFloat()
    val w = (decoded.width * scale).toInt().coerceAtLeast(1)
    val h = (decoded.height * scale).toInt().coerceAtLeast(1)
    val scaled = Bitmap.createScaledBitmap(decoded, w, h, true)
    if (scaled !== decoded) decoded.recycle()
    return scaled
}

private fun decodeImageThumb(context: Context, entry: FileEntry, maxPx: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    openEntryStream(context, entry)?.use { stream -> BitmapFactory.decodeStream(stream, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    val largest = maxOf(bounds.outWidth, bounds.outHeight)
    while (largest / (sample * 2) >= maxPx && sample < 64) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    val decoded = openEntryStream(context, entry)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, opts)
    } ?: return null
    return scaleToMax(decoded, maxPx)
}

private fun withRetriever(context: Context, entry: FileEntry, block: (android.media.MediaMetadataRetriever) -> Bitmap?): Bitmap? {
    val retriever = android.media.MediaMetadataRetriever()
    return try {
        if (entry.locator.startsWith("content://")) {
            retriever.setDataSource(context, Uri.parse(entry.locator))
        } else {
            val file = File(entry.locator)
            if (!file.exists()) return null
            retriever.setDataSource(file.absolutePath)
        }
        block(retriever)
    } catch (_: Exception) {
        null
    } finally {
        runCatching { retriever.release() }
    }
}

private fun videoThumb(context: Context, entry: FileEntry, maxPx: Int): Bitmap? =
    withRetriever(context, entry) { retriever ->
        val frame = retriever.getFrameAtTime(1_000_000L, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        frame?.let { scaleToMax(it, maxPx) }
    }

private fun audioArtThumb(context: Context, entry: FileEntry, maxPx: Int): Bitmap? =
    withRetriever(context, entry) { retriever ->
        val picture = retriever.embeddedPicture ?: return@withRetriever null
        val decoded = BitmapFactory.decodeByteArray(picture, 0, picture.size) ?: return@withRetriever null
        scaleToMax(decoded, maxPx)
    }

private fun pdfThumb(context: Context, entry: FileEntry, maxPx: Int): Bitmap? {
    val fd: android.os.ParcelFileDescriptor = if (entry.locator.startsWith("content://")) {
        runCatching { context.contentResolver.openFileDescriptor(Uri.parse(entry.locator), "r") }.getOrNull() ?: return null
    } else {
        val file = File(entry.locator)
        if (!file.exists()) return null
        runCatching { android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY) }.getOrNull() ?: return null
    }
    var renderer: android.graphics.pdf.PdfRenderer? = null
    return try {
        renderer = android.graphics.pdf.PdfRenderer(fd)
        if (renderer.pageCount <= 0) return null
        renderer.openPage(0).use { page ->
            val ratio = page.height.toFloat() / page.width.toFloat().coerceAtLeast(1f)
            val widthPx = maxPx
            val heightPx = (widthPx * ratio).toInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(android.graphics.Color.WHITE)
            page.render(bitmap, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bitmap
        }
    } catch (_: Exception) {
        null
    } finally {
        runCatching { renderer?.close() }
        runCatching { fd.close() }
    }
}

private fun diskThumbFile(context: Context, cacheKey: String): File {
    val dir = File(context.cacheDir, "thumbs")
    if (!dir.exists()) dir.mkdirs()
    val digest = MessageDigest.getInstance("SHA-256")
    val hex = digest.digest(cacheKey.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    return File(dir, hex.take(40) + ".jpg")
}

private fun readDiskThumb(context: Context, cacheKey: String): Bitmap? = runCatching {
    val file = diskThumbFile(context, cacheKey)
    if (!file.exists() || file.length() == 0L) return null
    BitmapFactory.decodeFile(file.absolutePath)
}.getOrNull()

private fun writeDiskThumb(context: Context, cacheKey: String, bitmap: Bitmap) {
    runCatching {
        val file = diskThumbFile(context, cacheKey)
        file.outputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out) }
    }
}

/** Streaming SHA-256 of a real file through its provider. */
suspend fun sha256Hex(provider: StorageProvider, locator: String): String? = withContext(Dispatchers.IO) {
    val result = provider.openRead(locator)
    val input = result.valueOrNull() ?: return@withContext null
    input.use { stream ->
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        var read: Int
        while (stream.read(buffer).also { read = it } != -1) {
            digest.update(buffer, 0, read)
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }
}
