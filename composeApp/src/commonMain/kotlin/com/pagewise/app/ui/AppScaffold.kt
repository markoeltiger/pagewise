package com.pagewise.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.pagewise.app.navigation.Destination

/**
 * Shared app shell (PW-007 design system, PW-008 navigation).
 * Destinations are placeholders until M2-M4 features land.
 */
@Composable
fun AppScaffold(
    current: Destination,
    onNavigate: (Destination) -> Unit,
) {
    Scaffold(
        bottomBar = {
            NavigationBar {
                Destination.entries.forEach { dest ->
                    NavigationBarItem(
                        selected = dest == current,
                        onClick = { onNavigate(dest) },
                        icon = { },
                        label = { Text(dest.label) },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            when (current) {
                Destination.Library -> Text("Your library is empty. Import a PDF to get started.")
                Destination.Reader -> Text("Open a book to start reading.")
                Destination.Notebook -> Text("Your highlights and notes will live here.")
                Destination.Settings -> Text("Settings")
            }
        }
    }
}
