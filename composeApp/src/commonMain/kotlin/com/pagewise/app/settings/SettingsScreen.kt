package com.pagewise.app.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.pagewise.app.theme.*
import com.pagewise.sync.SyncEngine
import org.koin.compose.koinInject

/** Settings (PW-008 navigation destination). Preferences land with M3+; sync with M5. */
@Composable
fun SettingsScreen() {
    Column(
        Modifier.fillMaxSize().background(Ivory).verticalScroll(rememberScrollState())
            .padding(Spacing.lg),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineLarge, color = Ink)
        Spacer(Modifier.height(Spacing.lg))

        Section("Appearance") {
            Row2("Theme", "Follows the system; dark theme foundations are in place.")
        }
        Section("Sync") {
            val authController = koinInject<AuthController>()
            SignInCard(authController)
            Spacer(Modifier.height(Spacing.sm))
            val engine = koinInject<SyncEngine>()
            val status by engine.status.collectAsState()
            SyncStatusIndicator(status, onRetry = engine::retry)
        }
        Section("About") {
            Row2("Pagewise", "v0.1.0 · AGPL-3.0 · github.com/markoeltiger/pagewise")
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(title, style = MaterialTheme.typography.titleMedium, color = InkSecondary)
    Spacer(Modifier.height(Spacing.sm))
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Spacing.md), content = content)
    }
    Spacer(Modifier.height(Spacing.md))
}

@Composable
private fun Row2(label: String, value: String) {
    Row {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = Ink,
            modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = InkSecondary,
            modifier = Modifier.weight(1.4f))
    }
}
