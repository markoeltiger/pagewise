package com.pagewise.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.pagewise.app.di.initPagewiseAndroid

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        StartupTiming.begin()
        super.onCreate(savedInstanceState)
        initPagewiseAndroid(this)
        enableEdgeToEdge()
        // Cold start: the app may be launching because another app asked it to open a
        // document, in which case there is no state yet (PW-065).
        captureIncomingDocument(intent)
        setContent { App() }
    }

    /**
     * Warm start: the app is already running and another app hands over a second document.
     * singleTop in the manifest routes that here instead of starting a second window.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureIncomingDocument(intent)
    }
}
