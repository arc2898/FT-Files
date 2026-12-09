package com.ftfiles.desktop.storage

import java.awt.Desktop
import java.io.File

/** OS-level file actions through the real Windows shell. Failures are returned, never hidden. */
object ShellIntegration {

    fun open(path: File): Result<Unit> = runCatching {
        require(path.exists()) { "Path does not exist: ${path.path}" }
        if (path.isDirectory) openInExplorer(path)
        else Desktop.getDesktop().open(path)
    }

    fun openInExplorer(directory: File): Result<Unit> = runCatching {
        require(directory.isDirectory) { "Not a directory: ${directory.path}" }
        ProcessBuilder("explorer.exe", directory.absolutePath).start()
    }

    /** Opens Explorer with [path] selected. */
    fun reveal(path: File): Result<Unit> = runCatching {
        require(path.exists()) { "Path does not exist: ${path.path}" }
        ProcessBuilder("explorer.exe", "/select,${path.absolutePath}").start()
    }

    fun openTerminal(directory: File): Result<Unit> = runCatching {
        ProcessBuilder("cmd.exe", "/c", "start", "cmd.exe", "/k", "cd /d \"${directory.absolutePath}\"").start()
    }
}
