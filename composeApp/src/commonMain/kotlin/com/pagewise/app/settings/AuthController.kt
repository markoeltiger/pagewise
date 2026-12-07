package com.pagewise.app.settings

import com.pagewise.sync.SyncEngine
import com.pagewise.sync.auth.AuthApi
import com.pagewise.sync.auth.AuthException
import com.pagewise.sync.auth.SignUpResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** UI state for the settings sign-in card (PW-033). */
sealed interface AuthUiState {
    data object SignedOut : AuthUiState
    data object Busy : AuthUiState
    data class SignedIn(val email: String) : AuthUiState
    data class ConfirmationPending(val email: String) : AuthUiState
    data class Error(val message: String) : AuthUiState
}

/** Drives email/password auth from the settings screen. */
class AuthController(
    private val auth: AuthApi,
    private val syncEngine: SyncEngine,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow<AuthUiState>(
        auth.currentSession?.let { AuthUiState.SignedIn(it.user.email ?: "") } ?: AuthUiState.SignedOut
    )
    val state: StateFlow<AuthUiState> = _state

    fun signIn(email: String, password: String) = run {
        runCatching { auth.signIn(email.trim(), password) }
            .fold(
                onSuccess = {
                    // Kick a sync pass so the status indicator and library refresh immediately.
                    scope.launch { syncEngine.syncNow() }
                    AuthUiState.SignedIn(it.user.email ?: email.trim())
                },
                onFailure = ::toError,
            )
    }

    fun signUp(email: String, password: String) = run {
        runCatching { auth.signUp(email.trim(), password) }
            .fold(
                onSuccess = {
                    if (it is SignUpResult.Confirmed) scope.launch { syncEngine.syncNow() }
                    when (it) {
                        is SignUpResult.Confirmed -> AuthUiState.SignedIn(it.session.user.email ?: email.trim())
                        is SignUpResult.ConfirmationRequired -> AuthUiState.ConfirmationPending(it.email)
                    }
                },
                onFailure = ::toError,
            )
    }

    fun signOut() {
        scope.launch {
            auth.signOut()
            _state.value = AuthUiState.SignedOut
        }
    }

    private fun run(block: suspend () -> AuthUiState) {
        scope.launch {
            _state.value = AuthUiState.Busy
            _state.value = block()
        }
    }

    private fun toError(t: Throwable): AuthUiState = AuthUiState.Error(
        when (t) {
            is AuthException -> t.message ?: "Authentication failed"
            else -> "Unexpected error: ${t.message}"
        }
    )
}
