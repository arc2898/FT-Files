package com.ftfiles.app.data.plugins

import java.util.concurrent.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginRepositoryValidationTest {
    @Test
    fun acceptsSafeReverseDnsAndSimplePluginIds() {
        assertTrue(isValidPluginId("com.example.pack.neon"))
        assertTrue(isValidPluginId("ft-classic"))
        assertTrue(isValidPluginId("FT_Line-1"))
    }

    @Test
    fun rejectsPathTraversalAndFilesystemSeparators() {
        assertFalse(isValidPluginId("../escape"))
        assertFalse(isValidPluginId(".."))
        assertFalse(isValidPluginId(".hidden"))
        assertFalse(isValidPluginId("nested/plugin"))
        assertFalse(isValidPluginId("nested\\plugin"))
        assertFalse(isValidPluginId("a..b"))
        assertFalse(isValidPluginId("plugin:alternate-stream"))
    }

    @Test
    fun enforcesPluginIdLengthAndSafeBoundaries() {
        assertFalse(isValidPluginId("a".repeat(129)))
        assertFalse(isValidPluginId("-starts-with-hyphen"))
        assertFalse(isValidPluginId("ends-with-dot."))
        assertTrue(isValidPluginId("a".repeat(128)))
    }

    @Test
    fun acceptsOnlyCompleteSha256HexDigests() {
        assertTrue(isValidPluginSha256("a".repeat(64)))
        assertTrue(isValidPluginSha256("0123456789abcdef".repeat(4)))
        assertFalse(isValidPluginSha256("a".repeat(63)))
        assertFalse(isValidPluginSha256("g".repeat(64)))
        assertFalse(isValidPluginSha256("a".repeat(65)))
    }

    @Test
    fun pluginOperationsRethrowCoroutineCancellation() {
        try {
            runPluginOperation<Int> { throw CancellationException("cancelled") }
            throw AssertionError("CancellationException should be rethrown")
        } catch (expected: CancellationException) {
            assertEquals("cancelled", expected.message)
        }
    }

}
