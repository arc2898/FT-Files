package com.ftfiles.app

import com.ftfiles.app.data.vault.VaultCrypto
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.crypto.AEADBadTagException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultCryptoTest {

    @Test fun roundTripsBytes() {
        val salt = VaultCrypto.randomBytes(VaultCrypto.SALT_BYTES)
        val key = VaultCrypto.deriveKey("correct horse battery staple".toCharArray(), salt, iterations = 10_000)
        val plain = "vault manifest payload".toByteArray()
        val encrypted = VaultCrypto.encryptBytes(key, plain, VaultCrypto.MANIFEST_AAD)
        val decrypted = VaultCrypto.decryptBytes(key, encrypted, VaultCrypto.MANIFEST_AAD)
        assertArrayEquals(plain, decrypted)
    }

    @Test fun wrongPasswordFailsAuthentication() {
        val salt = VaultCrypto.randomBytes(VaultCrypto.SALT_BYTES)
        val key = VaultCrypto.deriveKey("right password".toCharArray(), salt, iterations = 10_000)
        val wrongKey = VaultCrypto.deriveKey("wrong password".toCharArray(), salt, iterations = 10_000)
        val encrypted = VaultCrypto.encryptBytes(key, "secret".toByteArray(), VaultCrypto.MANIFEST_AAD)
        assertThrows(AEADBadTagException::class.java) {
            VaultCrypto.decryptBytes(wrongKey, encrypted, VaultCrypto.MANIFEST_AAD)
        }
    }

    @Test fun tamperedCiphertextFailsAuthentication() {
        val salt = VaultCrypto.randomBytes(VaultCrypto.SALT_BYTES)
        val key = VaultCrypto.deriveKey("password123".toCharArray(), salt, iterations = 10_000)
        val encrypted = VaultCrypto.encryptBytes(key, "secret".toByteArray(), VaultCrypto.MANIFEST_AAD)
        val tampered = encrypted.copyOf()
        tampered[tampered.lastIndex] = (tampered[tampered.lastIndex].toInt() xor 0xFF).toByte()
        assertThrows(AEADBadTagException::class.java) {
            VaultCrypto.decryptBytes(key, tampered, VaultCrypto.MANIFEST_AAD)
        }
    }

    @Test fun streamsRoundTripWithEntryBinding() {
        val salt = VaultCrypto.randomBytes(VaultCrypto.SALT_BYTES)
        val key = VaultCrypto.deriveKey("stream password".toCharArray(), salt, iterations = 10_000)
        val plain = ByteArray(200_000) { (it % 251).toByte() }
        val encryptedOut = ByteArrayOutputStream()
        VaultCrypto.encryptStream(key, "entry-1", ByteArrayInputStream(plain), encryptedOut)
        val decryptedOut = ByteArrayOutputStream()
        VaultCrypto.decryptStream(key, "entry-1", ByteArrayInputStream(encryptedOut.toByteArray()), decryptedOut)
        assertArrayEquals(plain, decryptedOut.toByteArray())
        // A different entry id must not decrypt (AAD binding)
        assertThrows(AEADBadTagException::class.java) {
            VaultCrypto.decryptStream(key, "entry-2", ByteArrayInputStream(encryptedOut.toByteArray()), ByteArrayOutputStream())
        }
    }

    @Test fun wipingVaultKeyRemovesRetainedKeyMaterial() {
        val salt = VaultCrypto.randomBytes(VaultCrypto.SALT_BYTES)
        val key = VaultCrypto.deriveKey("wipe test password".toCharArray(), salt, iterations = 10_000)
        val iv = VaultCrypto.randomBytes(VaultCrypto.IV_BYTES)
        VaultCrypto.encryptionCipher(key, iv, VaultCrypto.MANIFEST_AAD)

        VaultCrypto.wipe(key)

        assertThrows(IllegalStateException::class.java) {
            VaultCrypto.encryptionCipher(key, iv, VaultCrypto.MANIFEST_AAD)
        }
        assertTrue(key.isWiped())
    }


}
