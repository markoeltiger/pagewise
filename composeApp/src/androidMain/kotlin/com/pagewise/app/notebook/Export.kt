package com.pagewise.app.notebook

import android.content.Intent
import com.pagewise.app.di.AndroidContextHolder

actual fun exportTextFile(suggestedName: String, content: String): Boolean {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/markdown"
        putExtra(Intent.EXTRA_TITLE, suggestedName)
        putExtra(Intent.EXTRA_TEXT, content)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val chooser = Intent.createChooser(send, "Export notes").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    AndroidContextHolder.context.startActivity(chooser)
    return true
}
