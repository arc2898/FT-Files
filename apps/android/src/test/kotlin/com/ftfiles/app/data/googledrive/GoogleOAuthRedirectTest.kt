package com.ftfiles.app.data.googledrive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleOAuthRedirectTest {
    @Test
    fun parsesCompleteCustomSchemeRedirect() {
        val result = parseGoogleOAuthRedirect(
            "com.ftfiles.app:/oauth2redirect?code=auth-code-123&state=state-value",
        )

        assertEquals("auth-code-123", result.code)
        assertEquals("state-value", result.state)
    }

    @Test
    fun decodesQueryValues() {
        val result = parseGoogleOAuthRedirect(
            "com.ftfiles.app:/oauth2redirect?code=auth%2Bcode&state=state%2Fvalue",
        )

        assertEquals("auth+code", result.code)
        assertEquals("state/value", result.state)
    }

    @Test
    fun rejectsWrongRedirectTarget() {
        val error = runCatching {
            parseGoogleOAuthRedirect("https://example.com/callback?code=abc&state=xyz")
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun rejectsMissingCodeOrState() {
        assertTrue(
            runCatching { parseGoogleOAuthRedirect("com.ftfiles.app:/oauth2redirect?state=xyz") }.isFailure,
        )
        assertTrue(
            runCatching { parseGoogleOAuthRedirect("com.ftfiles.app:/oauth2redirect?code=abc") }.isFailure,
        )
    }

    @Test
    fun rejectsGoogleAuthorizationErrors() {
        val result = runCatching {
            parseGoogleOAuthRedirect("com.ftfiles.app:/oauth2redirect?error=access_denied&state=xyz")
        }
        assertFalse(result.isSuccess)
    }

    @Test
    fun rejectsDuplicateSecurityParameters() {
        assertTrue(
            runCatching {
                parseGoogleOAuthRedirect(
                    "com.ftfiles.app:/oauth2redirect?code=abc&state=first&state=second",
                )
            }.isFailure,
        )
    }

    @Test
    fun checksCallbackStateAndClientAgainstPendingRequest() {
        validateGoogleOAuthState(
            expectedClientId = "client-id",
            expectedState = "expected-state",
            actualClientId = "client-id",
            actualState = "expected-state",
        )

        assertTrue(
            runCatching {
                validateGoogleOAuthState(
                    expectedClientId = "client-id",
                    expectedState = "expected-state",
                    actualClientId = "client-id",
                    actualState = "attacker-state",
                )
            }.isFailure,
        )
        assertTrue(
            runCatching {
                validateGoogleOAuthState(
                    expectedClientId = "client-id",
                    expectedState = "expected-state",
                    actualClientId = "another-client",
                    actualState = "expected-state",
                )
            }.isFailure,
        )
    }
}
