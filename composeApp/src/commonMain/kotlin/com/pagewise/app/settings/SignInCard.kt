package com.pagewise.app.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.material3.OutlinedTextField
import com.pagewise.app.theme.*

/** Email/password sign-in card (PW-033) shown in Settings > Sync. */
@Composable
fun SignInCard(controller: AuthController) {
    val state by controller.state.collectAsState()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    Column(Modifier.fillMaxWidth().padding(Spacing.md)) {
        when (val s = state) {
            is AuthUiState.SignedIn -> {
                Text("Signed in as ${s.email}", style = MaterialTheme.typography.bodyLarge, color = Ink)
                TextButton(onClick = controller::signOut) { Text("Sign out") }
            }
            is AuthUiState.ConfirmationPending -> {
                Text(
                    "Confirm your email",
                    style = MaterialTheme.typography.titleMedium, color = Ink,
                )
                Text(
                    "We sent a confirmation link to ${s.email}. Confirm it, then sign in.",
                    style = MaterialTheme.typography.bodyMedium, color = InkSecondary,
                )
                TextButton(onClick = { controller.signOut() }) { Text("Back") }
            }
            else -> {
                OutlinedTextField(
                    value = email, onValueChange = { email = it },
                    label = { Text("Email") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(Spacing.sm))
                OutlinedTextField(
                    value = password, onValueChange = { password = it },
                    label = { Text("Password") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (s is AuthUiState.Error) {
                    Spacer(Modifier.height(Spacing.sm))
                    Text(s.message, style = MaterialTheme.typography.bodySmall, color = Terracotta)
                }
                Spacer(Modifier.height(Spacing.sm))
                Row {
                    AppPrimaryButton(
                        text = if (state == AuthUiState.Busy) "Working…" else "Sign in",
                        onClick = { controller.signIn(email, password) },
                        enabled = state != AuthUiState.Busy && email.isNotBlank() && password.isNotBlank(),
                    )
                    Spacer(Modifier.width(Spacing.sm))
                    TextButton(
                        onClick = { controller.signUp(email, password) },
                        enabled = state != AuthUiState.Busy && email.isNotBlank() && password.isNotBlank(),
                    ) { Text("Create account") }
                }
            }
        }
    }
}
