package com.ftfiles.app.data.googledrive

import com.ftfiles.app.data.FtSettings
import com.ftfiles.app.data.HistoryRepository
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Near-real-time Drive sync: polls `changes.list` per account on the
 * configured interval (Drive push webhooks require a public server, which
 * FT-Files deliberately does not operate). Detected changes are recorded
 * in the tool-event log; file operations themselves always read live API
 * state through GoogleDriveProvider, so the cache here is only a cursor.
 */
class GoogleDriveSyncManager(
    private val accounts: GoogleDriveAccounts,
    private val history: HistoryRepository,
    private val settingsState: StateFlow<FtSettings?>,
) {
    fun start(scope: CoroutineScope) {
        scope.launch(Dispatchers.IO) {
            while (true) {
                try {
                    pollOnce()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Polling failures are retried next tick; sign-in problems
                    // surface in the provider when the user actually browses.
                }
                delay(30_000)
            }
        }
    }

    private suspend fun pollOnce() = withContext(Dispatchers.IO) {
        val settings = settingsState.value ?: return@withContext
        val intervalMinutes = settings.driveSyncMinutes
        if (intervalMinutes <= 0) return@withContext
        val clientId = settings.googleOAuthClientId
        if (clientId.isBlank()) return@withContext
        val now = System.currentTimeMillis()
        for (account in accounts.accounts.value) {
            if (account.lastSyncMillis > 0 && now - account.lastSyncMillis < intervalMinutes * 60_000L) continue
            runCatching {
                val token = accounts.validAccessToken(account, clientId, settings.googleOAuthClientSecret)
                var pageToken = account.pageToken
                if (pageToken.isNullOrBlank()) {
                    val start = apiGetJson(token, "https://www.googleapis.com/drive/v3/changes/startPageToken")
                    pageToken = start.optString("startPageToken")
                }
                var changeCount = 0
                var guard = 0
                while (!pageToken.isNullOrBlank() && guard < 5) {
                    guard++
                    val url = "https://www.googleapis.com/drive/v3/changes?pageToken=${URLEncoder.encode(pageToken, "UTF-8")}" +
                        "&pageSize=100&fields=nextPageToken,newStartPageToken,changes(removed,fileId)"
                    val response = apiGetJson(token, url)
                    val changes = response.optJSONArray("changes") ?: org.json.JSONArray()
                    changeCount += changes.length()
                    val next = response.optString("nextPageToken").ifBlank { response.optString("newStartPageToken") }
                    pageToken = next.ifBlank { null }
                    if (response.optString("nextPageToken").isBlank()) break
                }
                accounts.updateSyncState(account.id, pageToken, System.currentTimeMillis())
                if (changeCount > 0) {
                    history.recordToolEvent("Google Drive sync (${account.email}): $changeCount change(s)")
                }
            }
        }
    }

    private fun apiGetJson(accessToken: String, url: String): JSONObject {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 20_000
            connection.setRequestProperty("Authorization", "Bearer $accessToken")
            val code = connection.responseCode
            val text = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.readBytes()?.toString(Charsets.UTF_8) ?: ""
            require(code in 200..299) { "Drive changes request failed (HTTP $code)" }
            return JSONObject(text)
        } finally {
            connection.disconnect()
        }
    }
}
