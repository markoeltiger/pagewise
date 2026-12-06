package com.pagewise.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.pagewise.app.navigation.Destination
import com.pagewise.app.theme.PagewiseTheme
import com.pagewise.app.di.appModule
import com.pagewise.app.ui.AppScaffold
import org.koin.compose.KoinApplication

@Composable
fun App() {
    KoinApplication(application = { modules(appModule) }) {
        PagewiseTheme {
            var current by remember { mutableStateOf(Destination.Library) }
            AppScaffold(current = current, onNavigate = { current = it })
        }
    }
}
