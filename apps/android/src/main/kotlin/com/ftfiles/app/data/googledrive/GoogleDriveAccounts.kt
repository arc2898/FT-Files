package com.ftfiles.app.data.googledrive

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.CancellationException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal fun validateGoogleOAuthState(
    expectedClientId: String,
    expectedState: String,
    actualClientId: String,
    actualState: String,
) {
    require(actualClientId == expectedClientId) {
        "The OAuth client changed during sign-in. Start sign-in again."
    }
    require(actualState.isNotBlank() && actualState == expectedState) {
        "Google sign-in state did not match. Rejecting this callback; start sign-in again."
    }
}

data class DriveAccount(
    val id: String,
    val email: String,
    /** Refresh token wrapped with an AndroidKeyStore AES key (Base64 IV‖ciphertext). */
    val refreshTokenWrapped: String,
    val pageToken: String? = null,
    val lastSyncMillis: Long = 0L,
)

/**
 * Google Drive accounts + OAuth2 (PKCE, installed-app flow).
 *
 * Refresh tokens are wrapped with an AndroidKeyStore-held AES key before
 * storage in app-private files; the key never leaves the device keystore.
 * Access tokens live in memory only and are refreshed proactively.
 */
class GoogleDriveAccounts(private val context: Context) {

    private val storeFile: File get() = File(context.filesDir, "drive_accounts.json")
    private val lock = Any()

    private val _accounts = MutableStateFlow<List<DriveAccount>>(loadFromDisk())
    val accounts: StateFlow<List<DriveAccount>> = _accounts.asStateFlow()

    private data class CachedToken(val accessToken: String, val expiresAtMillis: Long)
    private val tokenCache = mutableMapOf<String, CachedToken>()

    @Volatile
    private var pendingVerifier: String? = null

    @Volatile
    private var pendingClientId: String? = null

    fun summaries(): List<Pair<String, String>> =
        _accounts.value.map { it.id to "Google Drive · ${it.email}" }

    fun buildAuthUrl(clientId: String): String {
        require(clientId.isNotBlank()) { "Google OAuth Client ID must not be blank." }
        val verifier = randomToken(64)
        val challenge = base64Url(sha256(verifier.toByteArray(Charsets.US_ASCII)))
        val state = randomToken(24)
        synchronized(lock) {
            pendingVerifier = verifier
            pendingClientId = clientId
            pendingState = state
        }
        val params = linkedMapOf(
            "client_id" to clientId,
            "response_type" to "code",
            "redirect_uri" to REDIRECT_URI,
            "scope" to "https://www.googleapis.com/auth/drive https://www.googleapis.com/auth/userinfo.email",
            "code_challenge" to challenge,
            "code_challenge_method" to "S256",
            "access_type" to "offline",
            "prompt" to "consent",
            "state" to state,
        )
        return "https://accounts.google.com/o/oauth2/v2/auth?" + formEncode(params)
    }

    @Volatile
    private var pendingState: String? = null

    suspend fun completeAuth(
        clientId: String,
        clientSecret: String,
        code: String,
        state: String,
    ): Result<DriveAccount> = withContext(Dispatchers.IO) {
        try {
            require(code.isNotBlank()) { "Google did not return an authorization code." }
            val verifier = synchronized(lock) {
                val expectedVerifier = pendingVerifier
                    ?: throw IllegalStateException("Start sign-in again — no pending request found.")
                val expectedClientId = pendingClientId
                    ?: throw IllegalStateException("Start sign-in again — no pending client was recorded.")
                val expectedState = pendingState
                    ?: throw IllegalStateException("Start sign-in again — no pending state was recorded.")

                validateGoogleOAuthState(
                    expectedClientId = expectedClientId,
                    expectedState = expectedState,
                    actualClientId = clientId,
                    actualState = state,
                )

                // Consume exactly once after validating the callback. A failed token
                // exchange requires a fresh authorization request rather than replay.
                pendingVerifier = null
                pendingClientId = null
                pendingState = null
                expectedVerifier
            }

            val params = mutableMapOf(
                "grant_type" to "authorization_code",
                "code" to code,
                "redirect_uri" to REDIRECT_URI,
                "client_id" to clientId,
                "code_verifier" to verifier,
            )
            if (clientSecret.isNotBlank()) params["client_secret"] = clientSecret
            val tokenResponse = postForm("https://oauth2.googleapis.com/token", params)
            val accessToken = tokenResponse.optString("access_token")
            require(accessToken.isNotBlank()) { "Google did not return an access token" }
            val refreshToken = tokenResponse.optString("refresh_token")
            require(refreshToken.isNotBlank()) { "Google did not return a refresh token — revoke prior access at myaccount.google.com/permissions and retry." }
            val email = fetchEmail(accessToken)
            val expiresInSeconds = tokenResponse.optLong("expires_in", 3600)
            val accountId = UUID.randomUUID().toString()
            synchronized(lock) {
                tokenCache[accountId] =
                    CachedToken(accessToken, System.currentTimeMillis() + expiresInSeconds * 1000)
            }
            Result.success(
                DriveAccount(
                    id = accountId,
                    email = email.ifBlank { "Google Drive account" },
                    refreshTokenWrapped = wrapSecret(refreshToken),
                ),
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Result.failure(failure)
        }
    }

    fun addAccount(account: DriveAccount) {
        synchronized(lock) {
            val next = _accounts.value.filterNot { it.email == account.email } + account
            _accounts.value = next
            saveToDisk(next)
        }
    }

    fun removeAccount(id: String) {
        synchronized(lock) {
            val removed = _accounts.value.firstOrNull { it.id == id }
            val next = _accounts.value.filterNot { it.id == id }
            _accounts.value = next
            if (removed != null) tokenCache.remove(removed.id)
            saveToDisk(next)
        }
    }

    fun updateSyncState(accountId: String, pageToken: String?, lastSyncMillis: Long) {
        synchronized(lock) {
            val next = _accounts.value.map { account ->
                if (account.id == accountId) account.copy(pageToken = pageToken, lastSyncMillis = lastSyncMillis) else account
            }
            _accounts.value = next
            saveToDisk(next)
        }
    }

    suspend fun validAccessToken(account: DriveAccount, clientId: String, clientSecret: String): String =
        withContext(Dispatchers.IO) {
            val cached = synchronized(lock) { tokenCache[account.id] }
            val now = System.currentTimeMillis()
            if (cached != null && cached.expiresAtMillis > now + 60_000) {
                return@withContext cached.accessToken
            }
            val refreshToken = unwrapSecret(account.refreshTokenWrapped)
            val params = mutableMapOf(
                "grant_type" to "refresh_token",
                "refresh_token" to refreshToken,
                "client_id" to clientId,
            )
            if (clientSecret.isNotBlank()) params["client_secret"] = clientSecret
            val response = postForm("https://oauth2.googleapis.com/token", params)
            val accessToken = response.optString("access_token")
            require(accessToken.isNotBlank()) { "Google rejected the stored credentials — remove and re-add the account." }
            val expiresIn = response.optLong("expires_in", 3600)
            synchronized(lock) {
                tokenCache[account.id] = CachedToken(accessToken, now + expiresIn * 1000)
            }
            accessToken
        }

    private fun fetchEmail(accessToken: String): String {
        val connection = (URL("https://openidconnect.googleapis.com/v1/userinfo").openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("Authorization", "Bearer $accessToken")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) return ""
            val text = connection.inputStream.readBytes().toString(Charsets.UTF_8)
            return JSONObject(text).optString("email", "")
        } catch (_: Exception) {
            return ""
        } finally {
            connection.disconnect()
        }
    }

    private fun postForm(url: String, params: Map<String, String>): JSONObject {
        val body = formEncode(params).toByteArray(Charsets.UTF_8)
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 10_000
            readTimeout = 20_000
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            setFixedLengthStreamingMode(body.size)
        }
        try {
            connection.outputStream.use { it.write(body) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.readBytes()?.toString(Charsets.UTF_8) ?: ""
            require(code in 200..299) { "Google token endpoint failed (HTTP $code): ${text.take(300)}" }
            return JSONObject(text)
        } finally {
            connection.disconnect()
        }
    }

    private fun formEncode(params: Map<String, String>): String =
        params.entries.joinToString("&") { (key, value) ->
            "${URLEncoder.encode(key, "UTF-8")}=${URLEncoder.encode(value, "UTF-8")}"
        }

    private fun randomToken(bytes: Int): String {
        val raw = ByteArray(bytes).also { SecureRandom().nextBytes(it) }
        return base64Url(raw)
    }

    private fun base64Url(bytes: ByteArray): String =
        Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

    private fun sha256(data: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(data)

    // --- Keystore-wrapped secret storage ---

    private fun keystoreKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private fun wrapSecret(secret: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, keystoreKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(secret.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(iv + encrypted, Base64.NO_WRAP)
    }

    private fun unwrapSecret(wrapped: String): String {
        val bytes = Base64.decode(wrapped, Base64.NO_WRAP)
        require(bytes.size > 12) { "Stored Drive credentials are corrupt" }
        val iv = bytes.copyOfRange(0, 12)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, keystoreKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(bytes, 12, bytes.size - 12), Charsets.UTF_8)
    }

    private fun loadFromDisk(): List<DriveAccount> = try {
        val file = storeFile
        if (!file.exists()) emptyList() else {
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            val results = mutableListOf<DriveAccount>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                results += DriveAccount(
                    id = o.optString("id"),
                    email = o.optString("email"),
                    refreshTokenWrapped = o.optString("refreshTokenWrapped"),
                    pageToken = if (o.has("pageToken") && !o.isNull("pageToken")) o.optString("pageToken") else null,
                    lastSyncMillis = o.optLong("lastSyncMillis", 0L),
                )
            }
            results
        }
    } catch (_: Exception) {
        emptyList()
    }

    private fun saveToDisk(accounts: List<DriveAccount>) {
        try {
            val arr = JSONArray()
            accounts.forEach { account ->
                arr.put(
                    JSONObject()
                        .put("id", account.id)
                        .put("email", account.email)
                        .put("refreshTokenWrapped", account.refreshTokenWrapped)
                        .put("pageToken", account.pageToken ?: JSONObject.NULL)
                        .put("lastSyncMillis", account.lastSyncMillis),
                )
            }
            val tmp = File(storeFile.parentFile, "drive_accounts.json.tmp")
            tmp.writeText(arr.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(storeFile)) {
                storeFile.writeText(arr.toString(), Charsets.UTF_8)
                tmp.delete()
            }
        } catch (_: Exception) {
            // In-memory state still updated; persistence failure must not crash sign-in flow.
        }
    }

    companion object {
        const val REDIRECT_URI = "com.ftfiles.app:/oauth2redirect"
        private const val KEY_ALIAS = "ftfiles_drive_refresh_key"
    }
}
