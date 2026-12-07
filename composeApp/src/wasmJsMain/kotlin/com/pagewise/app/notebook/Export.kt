package com.pagewise.app.notebook


// Browser export (PW-031 web part): downloads the markdown as a Blob.
private external fun pagewiseDownload(name: String, text: String): Boolean

actual fun exportTextFile(suggestedName: String, content: String): Boolean =
    runCatching { pagewiseDownload(suggestedName, content) }.getOrDefault(false)
