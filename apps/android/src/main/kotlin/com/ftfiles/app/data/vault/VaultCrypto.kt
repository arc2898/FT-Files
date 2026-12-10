package com.ftfiles.app.data.vault

import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import java.util.Arrays

/**
 * Shadow Vault cryptography (spec §17).
 *
 *  - AES-256-GCM authenticated encryption, fresh random 96-bit IV per file/manifest.
 *  - PBKDF2-HMAC-SHA256 password derivation, 600,000 iterations (OWASP 2023+
 *    recommendation for PBKDF2-HMAC-SHA256), fresh 128-bit random salt per vault.
 *  - Passwords and derived keys are never persisted; keys live in memory only
 *    and are wiped on lock. No custom/invented algorithms.
 */
/**
 * Owns the vault's retained key bytes so lock can zero the actual backing
 * material. Cipher providers may still make internal copies during init; those
 * provider-owned copies cannot be reliably erased by application code.
 */
class VaultKey internal constructor(keyBytes: ByteArray) {
    private val material = keyBytes.copyOf()
    private var wiped = false

    @Synchronized
    internal fun toSecretKeySpec(): SecretKeySpec {
        check(!wiped) { "Vault key has been wiped" }
        val temporary = material.copyOf()
        return try {
            SecretKeySpec(temporary, "AES")
        } finally {
            Arrays.fill(temporary, 0)
        }
    }

    @Synchronized
    internal fun ensureUsable() {
        check(!wiped) { "Vault key was wiped while the operation was running" }
    }

    @Synchronized
    internal fun wipe() {
        Arrays.fill(material, 0)
        wiped = true
    }

    @Synchronized
    internal fun isWiped(): Boolean = wiped
}

object VaultCrypto {

    const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    const val ITERATIONS = 600_000
    const val SALT_BYTES = 16
    const val IV_BYTES = 12
    const val KEY_BITS = 256
    const val GCM_TAG_BITS = 128

    val MANIFEST_AAD: ByteArray = "FT-FILES-VAULT-MANIFEST-v1".toByteArray(Charsets.UTF_8)
    val ENTRY_AAD_PREFIX: ByteArray = "FT-FILES-VAULT-ENTRY-v1:".toByteArray(Charsets.UTF_8)

    private val random = SecureRandom()

    fun randomBytes(count: Int): ByteArray = ByteArray(count).also { random.nextBytes(it) }

    /** Derives an AES key from [password]. Caller owns wiping [password] afterwards. */
    fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int = ITERATIONS): VaultKey {
        val spec = PBEKeySpec(password, salt, iterations, KEY_BITS)
        try {
            val encoded = SecretKeyFactory.getInstance(KDF_ALGORITHM).generateSecret(spec).encoded
            try {
                return VaultKey(encoded)
            } finally {
                Arrays.fill(encoded, 0)
            }
        } finally {
            spec.clearPassword()
        }
    }

    fun entryAad(entryId: String): ByteArray = ENTRY_AAD_PREFIX + entryId.toByteArray(Charsets.UTF_8)

    fun encryptionCipher(key: VaultKey, iv: ByteArray, aad: ByteArray): Cipher =
        Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, key.toSecretKeySpec(), GCMParameterSpec(GCM_TAG_BITS, iv))
            updateAAD(aad)
        }

    fun decryptionCipher(key: VaultKey, iv: ByteArray, aad: ByteArray): Cipher =
        Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, key.toSecretKeySpec(), GCMParameterSpec(GCM_TAG_BITS, iv))
            updateAAD(aad)
        }

    /** Encrypts [plaintext] → IV(12) ‖ ciphertext+tag. For the small manifest only. */
    fun encryptBytes(key: VaultKey, plaintext: ByteArray, aad: ByteArray): ByteArray {
        key.ensureUsable()
        val iv = randomBytes(IV_BYTES)
        val cipher = encryptionCipher(key, iv, aad)
        val encrypted = cipher.doFinal(plaintext)
        key.ensureUsable()
        return iv + encrypted
    }

    /** Decrypts IV(12) ‖ ciphertext+tag. Throws [AEADBadTagException] on wrong key/tamper. */
    fun decryptBytes(key: VaultKey, blob: ByteArray, aad: ByteArray): ByteArray {
        require(blob.size > IV_BYTES) { "Vault blob too short" }
        key.ensureUsable()
        val iv = blob.copyOfRange(0, IV_BYTES)
        val cipher = decryptionCipher(key, iv, aad)
        val plaintext = cipher.doFinal(blob, IV_BYTES, blob.size - IV_BYTES)
        key.ensureUsable()
        return plaintext
    }

    /** Streaming encrypt: writes IV first, then ciphertext. Returns bytes written (ciphertext side). */
    fun encryptStream(key: VaultKey, entryId: String, input: InputStream, output: OutputStream): Long {
        val iv = randomBytes(IV_BYTES)
        output.write(iv)
        val cipher = encryptionCipher(key, iv, entryAad(entryId))
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        var read: Int
        while (input.read(buffer).also { read = it } != -1) {
            key.ensureUsable()
            val chunk = cipher.update(buffer, 0, read)
            if (chunk.isNotEmpty()) {
                output.write(chunk)
                total += chunk.size
            }
        }
        key.ensureUsable()
        key.ensureUsable()
        val finalChunk = cipher.doFinal()
        if (finalChunk.isNotEmpty()) {
            output.write(finalChunk)
            total += finalChunk.size
        }
        return total
    }

    /** Streaming decrypt of IV(12) ‖ ciphertext. Throws on authentication failure. */
    /**
     * Streaming decrypt primitive. AES-GCM may emit plaintext from update() before
     * doFinal() verifies the authentication tag; callers must write to private
     * staging storage and expose bytes only after this method returns successfully.
     */
    internal fun decryptStream(key: VaultKey, entryId: String, input: InputStream, output: OutputStream): Long {
        val iv = ByteArray(IV_BYTES)
        var readTotal = 0
        while (readTotal < IV_BYTES) {
            val read = input.read(iv, readTotal, IV_BYTES - readTotal)
            if (read == -1) throw AEADBadTagException("Truncated vault entry")
            readTotal += read
        }
        val cipher = decryptionCipher(key, iv, entryAad(entryId))
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        var read: Int
        while (input.read(buffer).also { read = it } != -1) {
            key.ensureUsable()
            val chunk = cipher.update(buffer, 0, read)
            if (chunk.isNotEmpty()) {
                output.write(chunk)
                total += chunk.size
            }
        }
        val finalChunk = cipher.doFinal()
        if (finalChunk.isNotEmpty()) {
            output.write(finalChunk)
            total += finalChunk.size
        }
        return total
    }

    fun wipe(key: VaultKey?) {
        key?.wipe()
    }
}
