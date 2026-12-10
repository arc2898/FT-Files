package com.ftfiles.app.data.vault

import android.content.Context
import android.util.AtomicFile
import java.io.File
import java.io.FilterInputStream
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import javax.crypto.AEADBadTagException
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Shadow Vault storage (app-private only).
 *
 * Layout under filesDir/vault_store/:
 *  - meta.json      plaintext KDF parameters only (version, iterations, salt). NO secrets.
 *  - manifest.enc   IV ‖ AES-256-GCM( JSON entry list ), AAD-bound.
 *  - blobs/<uuid>.ftv  IV ‖ AES-256-GCM(file bytes), AAD-bound to the entry id.
 *
 * Entry names/sizes live only inside the encrypted manifest. The derived key
 * exists in memory only while unlocked and is wiped on lock.
 */
data class VaultEntry(
    val id: String,
    val name: String,
    val sizeBytes: Long,
    val mimeType: String?,
    val addedAtMillis: Long,
)

class VaultWrongPasswordException : Exception("Incorrect vault password")

class VaultManager(private val context: Context) {

    private val storeDir: File get() = File(context.filesDir, "vault_store")
    private val blobsDir: File get() = File(storeDir, "blobs")
    private val metaFile: File get() = File(storeDir, "meta.json")
    private val manifestFile: File get() = File(storeDir, "manifest.enc")

    @Volatile
    private var unlockedKey: VaultKey? = null

    @Volatile
    private var salt: ByteArray? = null

    @Volatile
    private var iterations: Int = VaultCrypto.ITERATIONS

    var entries: List<VaultEntry> = emptyList()
        private set

    val isUnlocked: Boolean get() = unlockedKey != null
    val vaultExists: Boolean get() = metaFile.exists()

    val vaultSizeBytes: Long
        get() = if (storeDir.exists()) {
            storeDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        } else 0L

    suspend fun create(password: CharArray): List<VaultEntry> = withContext(Dispatchers.IO) {
        check(!vaultExists) { "A vault already exists" }
        require(password.size >= 8) { "Password must be at least 8 characters" }
        storeDir.mkdirs()
        blobsDir.mkdirs()
        val newSalt = VaultCrypto.randomBytes(VaultCrypto.SALT_BYTES)
        iterations = VaultCrypto.ITERATIONS
        salt = newSalt
        val key = VaultCrypto.deriveKey(password, newSalt, iterations)
        unlockedKey = key
        entries = emptyList()
        writeMeta()
        writeManifestLocked()
        entries
    }

    suspend fun unlock(password: CharArray): List<VaultEntry> = withContext(Dispatchers.IO) {
        check(vaultExists) { "No vault exists" }
        check(!isUnlocked) { "Vault is already unlocked" }
        readMeta()
        val keySalt = salt ?: throw IllegalStateException("Corrupt vault metadata")
        val key = VaultCrypto.deriveKey(password, keySalt, iterations)
        try {
            val manifestBytes = manifestFile.readBytes()
            val plain = VaultCrypto.decryptBytes(key, manifestBytes, VaultCrypto.MANIFEST_AAD)
            val parsedEntries = parseManifest(String(plain, Charsets.UTF_8))
            unlockedKey = key
            entries = parsedEntries
            entries
        } catch (e: AEADBadTagException) {
            VaultCrypto.wipe(key)
            throw VaultWrongPasswordException()
        } catch (e: Exception) {
            VaultCrypto.wipe(key)
            throw e
        }
    }

    fun lock() {
        VaultCrypto.wipe(unlockedKey)
        unlockedKey = null
        entries = emptyList()
    }

    suspend fun importFile(name: String, mimeType: String?, input: InputStream): VaultEntry =
        withContext(Dispatchers.IO) {
            val key = unlockedKey ?: throw IllegalStateException("Vault is locked")
            val id = UUID.randomUUID().toString()
            check(blobsDir.exists() || blobsDir.mkdirs()) { "Cannot create the vault blob directory" }
            val stagedBlob = File(blobsDir, ".$id.ftv.tmp")
            val finalBlob = File(blobsDir, "$id.ftv")
            val countingInput = CountingInputStream(input)

            try {
                FileOutputStream(stagedBlob).use { out ->
                    VaultCrypto.encryptStream(key, id, countingInput, out)
                    out.fd.sync()
                }
                key.ensureUsable()
                val entry = VaultEntry(
                    id = id,
                    name = name,
                    sizeBytes = countingInput.bytesRead,
                    mimeType = mimeType,
                    addedAtMillis = System.currentTimeMillis(),
                )
                check(stagedBlob.renameTo(finalBlob)) { "Cannot commit the encrypted vault blob" }
                val nextEntries = entries + entry
                try {
                    writeManifestLocked(nextEntries)
                } catch (failure: Exception) {
                    finalBlob.delete()
                    throw failure
                }
                entries = nextEntries
                entry
            } finally {
                stagedBlob.delete()
            }
        }

    /**
     * Decrypts [entry] only into a private staging file until AES-GCM verifies
     * its final authentication tag. No unauthenticated plaintext is sent to
     * the caller-provided output stream.
     */
    suspend fun exportEntry(entry: VaultEntry, output: OutputStream) = withContext(Dispatchers.IO) {
        val key = unlockedKey ?: throw IllegalStateException("Vault is locked")
        val blob = File(blobsDir, "${entry.id}.ftv")
        check(blob.exists()) { "Vault entry data is missing" }
        val stagedPlaintext = File(context.cacheDir, "vault-export-${UUID.randomUUID()}.tmp")
        try {
            FileInputStream(blob).use { input ->
                FileOutputStream(stagedPlaintext).use { stagedOutput ->
                    VaultCrypto.decryptStream(key, entry.id, input, stagedOutput)
                    stagedOutput.fd.sync()
                }
            }
            FileInputStream(stagedPlaintext).use { verifiedInput ->
                verifiedInput.copyTo(output, bufferSize = 64 * 1024)
            }
            output.flush()
        } finally {
            // Best-effort removal of the private plaintext staging file.
            stagedPlaintext.delete()
        }
        Unit
    }

    suspend fun deleteEntry(entry: VaultEntry) = withContext(Dispatchers.IO) {
        check(unlockedKey != null) { "Vault is locked" }
        val nextEntries = entries.filterNot { it.id == entry.id }
        if (nextEntries.size == entries.size) return@withContext
        // Commit the authenticated index first. If persistence fails, keep the
        // encrypted blob referenced so the user can still export it.
        writeManifestLocked(nextEntries)
        entries = nextEntries

        val blob = File(blobsDir, "${entry.id}.ftv")
        if (blob.exists() && !blob.delete()) {
            throw IOException("Entry was removed from the vault index, but its encrypted blob could not be deleted.")
        }
    }

    private fun writeMeta() {
        val meta = JSONObject()
            .put("version", 1)
            .put("kdf", VaultCrypto.KDF_ALGORITHM)
            .put("iterations", iterations)
            .put("saltBase64", android.util.Base64.encodeToString(salt ?: ByteArray(0), android.util.Base64.NO_WRAP))
        atomicWrite(metaFile, meta.toString().toByteArray(Charsets.UTF_8))
    }

    private fun readMeta() {
        val meta = JSONObject(metaFile.readText())
        iterations = meta.optInt("iterations", VaultCrypto.ITERATIONS)
        val saltB64 = meta.optString("saltBase64", "")
        salt = if (saltB64.isEmpty()) null else android.util.Base64.decode(saltB64, android.util.Base64.NO_WRAP)
    }

    private fun writeManifestLocked(manifestEntries: List<VaultEntry> = entries) {
        val key = unlockedKey ?: throw IllegalStateException("Vault is locked")
        val arr = JSONArray()
        manifestEntries.forEach { e ->
            arr.put(
                JSONObject()
                    .put("id", e.id)
                    .put("name", e.name)
                    .put("sizeBytes", e.sizeBytes)
                    .put("mimeType", e.mimeType ?: JSONObject.NULL)
                    .put("addedAtMillis", e.addedAtMillis),
            )
        }
        val plain = JSONObject().put("version", 1).put("entries", arr).toString().toByteArray(Charsets.UTF_8)
        val cipherText = VaultCrypto.encryptBytes(key, plain, VaultCrypto.MANIFEST_AAD)
        atomicWrite(manifestFile, cipherText)
    }

    private fun atomicWrite(destination: File, bytes: ByteArray) {
        val atomicFile = AtomicFile(destination)
        var stream: FileOutputStream? = null
        try {
            stream = atomicFile.startWrite()
            stream.write(bytes)
            atomicFile.finishWrite(stream)
        } catch (failure: Exception) {
            if (stream != null) atomicFile.failWrite(stream)
            throw failure
        }
    }

    private class CountingInputStream(input: InputStream) : FilterInputStream(input) {
        var bytesRead: Long = 0L
            private set

        override fun read(): Int {
            val value = super.read()
            if (value >= 0) bytesRead++
            return value
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            val count = super.read(buffer, offset, length)
            if (count > 0) bytesRead += count
            return count
        }
    }

    private fun parseManifest(json: String): List<VaultEntry> {
        val root = JSONObject(json)
        val arr = root.optJSONArray("entries") ?: return emptyList()
        val results = mutableListOf<VaultEntry>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            results += VaultEntry(
                id = o.optString("id"),
                name = o.optString("name"),
                sizeBytes = o.optLong("sizeBytes"),
                mimeType = if (o.has("mimeType") && !o.isNull("mimeType")) o.optString("mimeType") else null,
                addedAtMillis = o.optLong("addedAtMillis"),
            )
        }
        return results
    }
}
