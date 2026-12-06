package com.pagewise.app.notebook

import kotlin.js.JsFun

// Browser export (PW-031 web part): downloads the markdown as a Blob.
@JsFun("(name, text) => window.pagewiseFiles.download(name, text)")
private external fun downloadFile(name: String, text: String): Boolean

actual fun exportTextFile(suggestedName: String, content: String): Boolean =
    runCatching { downloadFile(suggestedName, content) }.getOrDefault(false)
