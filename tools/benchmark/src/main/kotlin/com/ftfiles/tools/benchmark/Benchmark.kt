package com.ftfiles.tools.benchmark

import com.ftfiles.core.model.StorageResult
import com.ftfiles.storage.FileStorageProvider
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking

/**
 * Measures the shared storage layer against JVM baselines on a real directory.
 * Usage: `gradlew :tools:benchmark:run --args="C:\some\folder"`.
 * No numbers are invented: every figure below is timed here and now.
 */
fun main(args: Array<String>) {
    val root = File(args.firstOrNull() ?: System.getProperty("user.home"))
    require(root.isDirectory) { "Not a directory: ${root.absolutePath}" }
    println("FT-Files storage benchmark")
    println("Target: ${root.absolutePath}")
    println("JVM: ${System.getProperty("java.version")} · OS: ${System.getProperty("os.name")} ${System.getProperty("os.version")}")
    println("=".repeat(78))

    val provider = FileStorageProvider()

    // W1: single-folder enumeration.
    if (root.listFiles()?.isNotEmpty() == true) {
        val ours = medianMs(5) {
            runBlocking { provider.listChildren(root.absolutePath) }
        }
        val javaIo = medianMs(5) { root.listFiles() }
        val nio = medianMs(5) { Files.newDirectoryStream(root.toPath()).use { stream -> stream.count() } }
        println("W1 enumerate ${root.list().size} entries    ft=%.2f ms  java.io=%.2f ms  nio=%.2f ms".format(ours, javaIo, nio))
    }

    // W2: recursive walk (bounded to keep the run short on huge trees).
    val walkRoot = root
    val oursWalk = medianMs(3) { countViaProvider(provider, walkRoot.absolutePath, limit = 50_000) }
    val javaWalk = medianMs(3) { countViaJavaIo(walkRoot, limit = 50_000) }
    println("W2 walk (max 50k)            ft=%.2f ms  java.io=%.2f ms".format(oursWalk, javaWalk))

    // W7: name search over the same bounded walk.
    val needle = "a"
    val oursSearch = medianMs(3) { searchViaWalk(walkRoot, needle, limit = 50_000) }
    println("W7 search \"$needle\" (max 50k)  ft=%.2f ms".format(oursSearch))

    // W3: copy throughput with a generated file.
    runCopyBenchmark(provider)
    println("=".repeat(78))
    println("Done. Record these figures in docs/performance/RESULTS.md with the machine details.")
}

private fun runCopyBenchmark(provider: FileStorageProvider) {
    val work = Files.createTempDirectory("ft-bench").toFile()
    try {
        val sizeBytes = 256L * 1024 * 1024
        val source = File(work, "source.bin")
        source.outputStream().buffered(1 shl 20).use { out ->
            val chunk = ByteArray(1 shl 20) { (it * 31).toByte() }
            var written = 0L
            while (written < sizeBytes) {
                out.write(chunk)
                written += chunk.size
            }
        }
        val destDir = File(work, "dest").apply { mkdirs() }

        fun copyOurs(name: String): Long {
            val started = System.nanoTime()
            val result = runBlocking { provider.copy(source.absolutePath, destDir.absolutePath, name) }
            check(result is StorageResult.Success) { "copy failed: ${result.errorOrNull()?.message}" }
            return System.nanoTime() - started
        }

        fun copyNio(name: String): Long {
            val started = System.nanoTime()
            Files.copy(source.toPath(), File(destDir, name).toPath())
            return System.nanoTime() - started
        }

        fun copyChannel(name: String): Long {
            val started = System.nanoTime()
            java.io.FileInputStream(source).channel.use { input ->
                java.io.FileOutputStream(File(destDir, name)).channel.use { output ->
                    var position = 0L
                    while (position < source.length()) {
                        position += input.transferTo(position, source.length() - position, output)
                    }
                }
            }
            return System.nanoTime() - started
        }

        val ours = medianSampleNanos(3) { copyOurs("ours-$it.bin") }
        val nio = medianSampleNanos(3) { copyNio("nio-$it.bin") }
        val channel = medianSampleNanos(3) { copyChannel("chan-$it.bin") }
        fun mibPerSec(nanos: Long) = (sizeBytes / 1024.0 / 1024.0) / (nanos / 1e9)
        println(
            "W3 copy 256 MiB            ft=%.0f MiB/s  Files.copy=%.0f MiB/s  FileChannel=%.0f MiB/s"
                .format(mibPerSec(ours), mibPerSec(nio), mibPerSec(channel)),
        )
    } finally {
        work.deleteRecursively()
    }
}

private fun countViaProvider(provider: FileStorageProvider, path: String, limit: Int): Int = runBlocking {
    var count = 0
    val stack = ArrayDeque<String>().apply { add(path) }
    while (stack.isNotEmpty() && count < limit) {
        val dir = stack.removeLast()
        when (val result = provider.listChildren(dir)) {
            is StorageResult.Success -> result.value.forEach { entry ->
                count++
                if (entry.isDirectory) stack.add(entry.locator)
            }
            is StorageResult.Failure -> Unit
        }
    }
    count
}

private fun countViaJavaIo(root: File, limit: Int): Int {
    var count = 0
    root.walkTopDown().forEach {
        if (count < limit) count++
    }
    return count
}

private fun searchViaWalk(root: File, needle: String, limit: Int): Int {
    var hits = 0
    var visited = 0
    root.walkTopDown().forEach { file ->
        if (visited < limit) {
            visited++
            if (file.name.contains(needle, ignoreCase = true)) hits++
        }
    }
    return hits
}

private fun medianMs(runs: Int, block: () -> Unit): Double = medianTimedNanos(runs, block) / 1e6

/** Times each run and returns the median duration in nanoseconds. */
private fun medianTimedNanos(runs: Int, block: () -> Unit): Long {
    val samples = (0 until runs).map {
        val started = System.nanoTime()
        block()
        System.nanoTime() - started
    }.sorted()
    return samples[samples.size / 2]
}

/** Median of durations the block measured itself (e.g. a copy timer). */
private fun medianSampleNanos(runs: Int, block: (run: Int) -> Long): Long {
    val samples = (0 until runs).map { block(it) }.sorted()
    return samples[samples.size / 2]
}
