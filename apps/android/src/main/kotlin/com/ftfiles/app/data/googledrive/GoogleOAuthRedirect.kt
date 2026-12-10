package com.ftfiles.app.data.googledrive

import java.net.URI
import java.net.URLDecoder

internal data class GoogleOAuthRedirect(
    val code: String,
    val state: String,
)

/** Parse only the exact custom-scheme redirect registered in Google OAuth. */
internal fun parseGoogleOAuthRedirect(rawValue: String): GoogleOAuthRedirect {
    val uri = try {
        URI(rawValue.trim())
    } catch (failure: Exception) {
        throw IllegalArgumentException("Paste the complete Google redirect URL from your browser address bar.", failure)
    }

    val expectedBase = GoogleDriveAccounts.REDIRECT_URI
    val actualBase = "${uri.scheme.orEmpty()}:${uri.rawPath.orEmpty()}"
    require(actualBase == expectedBase && uri.rawQuery != null && uri.rawFragment == null) {
        "The pasted URL is not the FT-Files Google sign-in redirect."
    }

    val parameters = linkedMapOf<String, String>()
    uri.rawQuery.split('&').forEach { part ->
        if (part.isBlank()) return@forEach
        val separator = part.indexOf('=')
        val rawKey = if (separator >= 0) part.substring(0, separator) else part
        val rawContent = if (separator >= 0) part.substring(separator + 1) else ""
        val key = URLDecoder.decode(rawKey, "UTF-8")
        val content = URLDecoder.decode(rawContent, "UTF-8")
        require(!parameters.containsKey(key)) { "The Google redirect contains a duplicate '$key' parameter." }
        parameters[key] = content
    }

    parameters["error"]?.takeIf { it.isNotBlank() }?.let { error ->
        throw IllegalArgumentException("Google sign-in was not completed: $error")
    }

    val code = parameters["code"].orEmpty()
    val state = parameters["state"].orEmpty()
    require(code.isNotBlank()) { "The Google redirect URL does not contain an authorization code." }
    require(state.isNotBlank()) { "The Google redirect URL does not contain the sign-in state." }
    return GoogleOAuthRedirect(code = code, state = state)
}
