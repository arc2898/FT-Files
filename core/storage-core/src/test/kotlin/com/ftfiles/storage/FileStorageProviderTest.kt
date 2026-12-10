package com.ftfiles.storage

import com.ftfiles.core.model.StorageResult
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeNoException
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FileStorageProviderTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val provider = FileStorageProvider()

    @Test
    fun copyRecursivelyCopiesNestedFilesWithoutChangingSource() = runBlocking {
        val source = temporaryFolder.newFolder("source")
        val nested = File(source, "nested").apply { mkdir() }
        File(nested, "payload.txt").writeText("FT-Files storage integrity")

        val destination = temporaryFolder.newFolder("destination")
        val result = provider.copy(source.absolutePath, destination.absolutePath)

        assertTrue("copy should succeed: ${result.errorOrNull()?.message}", result is StorageResult.Success)
        assertEquals("FT-Files storage integrity", File(File(destination, "source"), "nested/payload.txt").readText())
        assertTrue(File(nested, "payload.txt").isFile)
    }

    @Test
    fun copyRejectsDirectoryIntoItsOwnDescendant() = runBlocking {
        val source = temporaryFolder.newFolder("source")
        File(source, "payload.txt").writeText("keep")
        val descendant = File(source, "child").apply { mkdir() }

        val result = provider.copy(source.absolutePath, descendant.absolutePath)

        assertTrue(result is StorageResult.Failure)
        assertTrue(File(source, "payload.txt").isFile)
        assertFalse(File(descendant, "source").exists())
    }

    @Test
    fun moveRejectsDirectoryIntoItsOwnDescendantAndPreservesSource() = runBlocking {
        val source = temporaryFolder.newFolder("move-source")
        File(source, "payload.txt").writeText("must remain")
        val descendant = File(source, "child").apply { mkdir() }

        val result = provider.move(source.absolutePath, descendant.absolutePath)

        assertTrue(result is StorageResult.Failure)
        assertEquals("must remain", File(source, "payload.txt").readText())
        assertFalse(File(descendant, "move-source").exists())
    }

    @Test
    fun copyRejectsSymbolicLinksWithoutFollowingThemOrLeavingPartialTarget() = runBlocking {
        val outside = temporaryFolder.newFile("outside.txt").apply { writeText("outside") }
        val source = temporaryFolder.newFolder("link-source")
        File(source, "ordinary.txt").writeText("ordinary")
        val link = File(source, "linked.txt")
        try {
            Files.createSymbolicLink(link.toPath(), outside.toPath())
        } catch (failure: Exception) {
            assumeNoException("Symbolic links are not available on this test host", failure)
        }

        val destination = temporaryFolder.newFolder("link-destination")
        val result = provider.copy(source.absolutePath, destination.absolutePath)

        assertTrue(result is StorageResult.Failure)
        assertFalse("partial destination must be rolled back", File(destination, "link-source").exists())
        assertEquals("outside", outside.readText())
    }

    @Test
    fun moveDoesNotDeleteSourceWhenDestinationIsInvalid() = runBlocking {
        val source = temporaryFolder.newFile("source.txt").apply { writeText("preserve") }
        val destinationFile = temporaryFolder.newFile("not-a-directory")

        val result = provider.move(source.absolutePath, destinationFile.absolutePath)

        assertTrue(result is StorageResult.Failure)
        assertEquals("preserve", source.readText())
    }

    @Test
    fun runStorageDoesNotSwallowCoroutineCancellation() {
        try {
            runStorage<Int> { throw CancellationException("cancelled") }
            throw AssertionError("CancellationException should be rethrown")
        } catch (expected: CancellationException) {
            assertEquals("cancelled", expected.message)
        }
    }
}
