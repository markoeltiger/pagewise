package com.pagewise.app.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import com.pagewise.data.AndroidBookImport
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
actual fun rememberPdfImport(onImported: (String) -> Unit): () -> Unit {
    val importer = koinInject<AndroidBookImport>()
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val result = importer.import(uri.toString())
                onImported(result.book.title)
            }
        }
    }
    return { launcher.launch(arrayOf("application/pdf")) }
}
