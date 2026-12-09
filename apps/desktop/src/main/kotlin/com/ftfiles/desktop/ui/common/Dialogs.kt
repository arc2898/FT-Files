package com.ftfiles.desktop.ui.common

import java.io.File
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

/** Native Swing file dialogs shared by the desktop screens. */

fun chooseFiles(title: String, extensions: List<String> = emptyList()): List<File> {
    val chooser = JFileChooser().apply {
        dialogTitle = title
        isMultiSelectionEnabled = true
        fileSelectionMode = JFileChooser.FILES_AND_DIRECTORIES
        if (extensions.isNotEmpty()) fileFilter = FileNameExtensionFilter(extensions.joinToString(", ") { it.uppercase() }, *extensions.toTypedArray())
    }
    return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFiles.toList() else emptyList()
}

fun chooseDirectory(title: String): File? {
    val chooser = JFileChooser().apply {
        dialogTitle = title
        fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
    }
    return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
}

fun chooseSaveFile(title: String, defaultName: String, extensions: List<String> = emptyList()): File? {
    val chooser = JFileChooser().apply {
        dialogTitle = title
        selectedFile = File(defaultName)
        if (extensions.isNotEmpty()) fileFilter = FileNameExtensionFilter(extensions.joinToString(", ") { it.uppercase() }, *extensions.toTypedArray())
    }
    return if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
}
