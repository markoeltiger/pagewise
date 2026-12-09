package com.pagewise.app

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    StartupTiming.begin()
    ComposeViewport { App() }
}
