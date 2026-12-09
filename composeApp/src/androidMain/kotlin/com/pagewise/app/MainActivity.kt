package com.pagewise.app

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
        setContent { App() }
    }
}
