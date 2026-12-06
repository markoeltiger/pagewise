package com.pagewise.app.notebook

import java.awt.FileDialog
import java.awt.Frame
import java.io.File

actual fun exportTextFile(suggestedName: String, content: String): Boolean {
    val dialog = FileDialog(null as Frame?, "Export notes", FileDialog.SAVE)
    dialog.file = suggestedName
    dialog.isVisible = true
    val file = dialog.file ?: return false
    val dir = dialog.directory ?: return false
    File(dir, file).writeText(content)
    return true
}
