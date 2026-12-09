package com.ftfiles.desktop.storage

import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Runs real PowerShell queries against Windows and returns parsed rows.
 *
 * This is genuine operating-system data (Win32/CIM), never sample content.
 * Every failure mode returns null or an empty list so callers can show an
 * honest "not available" state instead of guessing.
 */
object PowerShell {

    data class Result(val rows: List<Map<String, String>>, val error: String?)

    suspend fun queryCsv(script: String, timeoutSeconds: Long = 20): Result = withContext(Dispatchers.IO) {
        try {
            val command = listOf(
                "powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
                "-Command",
                "\$OutputEncoding=[Console]::OutputEncoding=[Text.Encoding]::UTF8; $script | ConvertTo-Csv -NoTypeInformation",
            )
            val process = ProcessBuilder(command).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                return@withContext Result(emptyList(), "PowerShell timed out")
            }
            if (process.exitValue() != 0) {
                return@withContext Result(emptyList(), output.trim().take(400).ifBlank { "PowerShell failed" })
            }
            Result(parseCsv(output), null)
        } catch (e: Exception) {
            Result(emptyList(), e.message ?: "PowerShell unavailable")
        }
    }

    /** Runs a command whose output is a single plain string (e.g. True/False). */
    suspend fun queryText(script: String, timeoutSeconds: Long = 15): String? = withContext(Dispatchers.IO) {
        try {
            val command = listOf(
                "powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
                "-Command", script,
            )
            val process = ProcessBuilder(command).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                return@withContext null
            }
            if (process.exitValue() != 0) null else output.trim().ifBlank { null }
        } catch (_: Exception) {
            null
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
