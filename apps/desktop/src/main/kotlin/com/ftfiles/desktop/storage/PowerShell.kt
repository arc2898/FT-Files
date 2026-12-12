package com.ftfiles.desktop.storage

import java.io.File
import java.util.concurrent.CancellationException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

/**
 * Runs real PowerShell queries against Windows and returns parsed rows.
 *
 * Output is redirected to a temporary file so a full pipe cannot block the
 * child before the timeout is evaluated. The process wait is cancellable and
 * the child is terminated on timeout or coroutine cancellation.
 */
object PowerShell {

    data class Result(val rows: List<Map<String, String>>, val error: String?)

    private data class ProcessResult(
        val exitCode: Int?,
        val output: String,
        val error: String?,
    )

    private const val MAX_OUTPUT_BYTES = 8L * 1024 * 1024

    suspend fun queryCsv(script: String, timeoutSeconds: Long = 20): Result = withContext(Dispatchers.IO) {
        val command = listOf(
            "powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
            "-Command",
            "\$OutputEncoding=[Console]::OutputEncoding=[Text.Encoding]::UTF8; $script | ConvertTo-Csv -NoTypeInformation",
        )
        val execution = execute(command, timeoutSeconds)
        when {
            execution.error != null -> Result(emptyList(), execution.error)
            execution.exitCode != 0 -> Result(
                emptyList(),
                execution.output.trim().take(400).ifBlank { "PowerShell failed" },
            )
            else -> Result(parseCsv(execution.output), null)
        }
    }

    /** Runs a command whose output is a single plain string (e.g. True/False). */
    suspend fun queryText(script: String, timeoutSeconds: Long = 15): String? = withContext(Dispatchers.IO) {
        val command = listOf(
            "powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
            "-Command", script,
        )
        val execution = execute(command, timeoutSeconds)
        if (execution.error != null || execution.exitCode != 0) null
        else execution.output.trim().ifBlank { null }
    }

    private suspend fun execute(command: List<String>, timeoutSeconds: Long): ProcessResult {
        require(timeoutSeconds > 0) { "Process timeout must be positive" }
        val outputFile = File.createTempFile("ftfiles-powershell-", ".out")
        var process: Process? = null
        return try {
            val startedProcess = ProcessBuilder(command)
                .redirectErrorStream(true)
                .redirectOutput(outputFile)
                .start()
            process = startedProcess

            val completed = try {
                runInterruptible {
                    startedProcess.waitFor(timeoutSeconds, TimeUnit.SECONDS)
                }
            } catch (cancelled: CancellationException) {
                terminate(startedProcess)
                throw cancelled
            }

            if (!completed) {
                terminate(startedProcess)
                return ProcessResult(
                    exitCode = null,
                    output = "",
                    error = "PowerShell timed out after $timeoutSeconds seconds",
                )
            }

            if (outputFile.length() > MAX_OUTPUT_BYTES) {
                return ProcessResult(
                    exitCode = startedProcess.exitValue(),
                    output = "",
                    error = "PowerShell output exceeded the ${MAX_OUTPUT_BYTES / (1024 * 1024)} MiB safety limit",
                )
            }

            val output = outputFile.readText(Charsets.UTF_8)
            ProcessResult(
                exitCode = startedProcess.exitValue(),
                output = output,
                error = null,
            )
        } catch (cancelled: CancellationException) {
            process?.let(::terminate)
            throw cancelled
        } catch (failure: Exception) {
            ProcessResult(
                exitCode = null,
                output = "",
                error = failure.message ?: "PowerShell unavailable",
            )
        } finally {
            process?.let { if (it.isAlive) terminate(it) }
            outputFile.delete()
        }
    }

    private fun terminate(process: Process) {
        if (!process.isAlive) return
        runCatching {
            process.toHandle().descendants().forEach { child -> child.destroyForcibly() }
        }
        process.destroy()
        if (!runCatching { process.waitFor(250, TimeUnit.MILLISECONDS) }.getOrDefault(false)) {
            process.destroyForcibly()
            runCatching { process.waitFor(2, TimeUnit.SECONDS) }
        }
    }

    /** Runs a command for its effect. Returns success or the real OS error output. */
    suspend fun execute(script: String, timeoutSeconds: Long = 20): kotlin.Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val command = listOf(
                "powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
                "-Command", script,
            )
            val process = ProcessBuilder(command).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                error("PowerShell timed out after ${timeoutSeconds}s")
            }
            if (process.exitValue() != 0) error(output.trim().ifBlank { "PowerShell failed" })
            output.trim()
        }
    }

    /** Minimal RFC-4180 CSV parser for ConvertTo-Csv output (quotes doubled inside fields). */
    fun parseCsv(text: String): List<Map<String, String>> {
        val records = mutableListOf<List<String>>()
        val field = StringBuilder()
        val record = mutableListOf<String>()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                inQuotes && c == '"' && i + 1 < text.length && text[i + 1] == '"' -> { field.append('"'); i++ }
                c == '"' -> inQuotes = !inQuotes
                !inQuotes && c == ',' -> { record.add(field.toString()); field.clear() }
                !inQuotes && (c == '\n' || c == '\r') -> {
                    if (c == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++
                    record.add(field.toString()); field.clear()
                    if (record.any { it.isNotBlank() }) records.add(record.toList())
                    record.clear()
                }
                else -> field.append(c)
            }
            i++
        }
        if (field.isNotEmpty() || record.isNotEmpty()) {
            record.add(field.toString())
            if (record.any { it.isNotBlank() }) records.add(record)
        }
        if (records.isEmpty()) return emptyList()
        val header = records.first().map { it.trim() }
        return records.drop(1).mapNotNull { row ->
            if (row.size != header.size) null
            else header.zip(row).toMap()
        }
    }

    /** True when a directory can actually be listed. Used for honest access states. */
    fun canList(directory: File): Boolean = try {
        directory.isDirectory && directory.list() != null
    } catch (_: Exception) {
        false
    }
}
