package com.ftfiles.app.data.vault

import android.content.Context
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import javax.crypto.AEADBadTagException
import javax.crypto.spec.SecretKeySpec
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
    private var unlockedKey: SecretKeySpec? = null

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
        readMeta()
        val keySalt = salt ?: throw IllegalStateException("Corrupt vault metadata")
        val key = VaultCrypto.deriveKey(password, keySalt, iterations)
        try {
            val manifestBytes = manifestFile.readBytes()
            val plain = VaultCrypto.decryptBytes(key, manifestBytes, VaultCrypto.MANIFEST_AAD)
            unlockedKey = key
            entries = parseManifest(String(plain, Charsets.UTF_8))
            entries
        } catch (e: AEADBadTagException) {
            VaultCrypto.wipe(key)
            throw VaultWrongPasswordException()
        } catch (e: Exception) {
            VaultCrypto.wipe(key)
            throw VaultWrongPasswordException()
        }
    }

    fun lock() {
        VaultCrypto.wipe(unlockedKey)
        unlockedKey = null
        entries = emptyList()
    }

    suspend fun importFile(name: String, mimeType: String?, input: InputStream, plainSizeHint: Long): VaultEntry =
        withContext(Dispatchers.IO) {
            val key = unlockedKey ?: throw IllegalStateException("Vault is locked")
            val id = UUID.randomUUID().toString()
            blobsDir.mkdirs()
            val blob = File(blobsDir, "$id.ftv")
            val plainBytes = FileOutputStream(blob).use { out ->
                var counted = 0L
                val counting = input
                VaultCrypto.encryptStream(key, id, counting, out)
                counted
            }
            @Suppress("UNUSED_EXPRESSION")
            plainBytes
            val entry = VaultEntry(
                id = id,
                name = name,
                sizeBytes = plainSizeHint.coerceAtLeast(0),
                mimeType = mimeType,
                addedAtMillis = System.currentTimeMillis(),
            )
            entries = entries + entry
            writeManifestLocked()
            entry
        }

    /** Decrypts [entry] into [output]. Throws on authentication failure (corruption/wrong key). */
    suspend fun exportEntry(entry: VaultEntry, output: OutputStream) = withContext(Dispatchers.IO) {
        val key = unlockedKey ?: throw IllegalStateException("Vault is locked")
        val blob = File(blobsDir, "${entry.id}.ftv")
        check(blob.exists()) { "Vault entry data is missing" }
        FileInputStream(blob).use { input ->
            VaultCrypto.decryptStream(key, entry.id, input, output)
        }
        output.flush()
        Unit
    }

    suspend fun deleteEntry(entry: VaultEntry) = withContext(Dispatchers.IO) {
        check(unlockedKey != null) { "Vault is locked" }
        File(blobsDir, "${entry.id}.ftv").delete()
        entries = entries.filterNot { it.id == entry.id }
        writeManifestLocked()
    }

    private fun writeMeta() {
        val meta = JSONObject()
            .put("version", 1)
            .put("kdf", VaultCrypto.KDF_ALGORITHM)
            .put("iterations", iterations)
            .put("saltBase64", android.util.Base64.encodeToString(salt ?: ByteArray(0), android.util.Base64.NO_WRAP))
        val tmp = File(storeDir, "meta.json.tmp")
        tmp.writeText(meta.toString())
        if (!tmp.renameTo(metaFile)) {
            metaFile.writeText(meta.toString())
            tmp.delete()
        }
    }

    private fun readMeta() {
        val meta = JSONObject(metaFile.readText())
        iterations = meta.optInt("iterations", VaultCrypto.ITERATIONS)
        val saltB64 = meta.optString("saltBase64", "")
        salt = if (saltB64.isEmpty()) null else android.util.Base64.decode(saltB64, android.util.Base64.NO_WRAP)
    }

    private fun writeManifestLocked() {
        val key = unlockedKey ?: throw IllegalStateException("Vault is locked")
        val arr = JSONArray()
        entries.forEach { e ->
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
        val tmp = File(storeDir, "manifest.enc.tmp")
        tmp.writeBytes(cipherText)
        if (!tmp.renameTo(manifestFile)) {
            manifestFile.writeBytes(cipherText)
            tmp.delete()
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
