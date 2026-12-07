package com.pagewise.sync.auth

import kotlinx.serialization.Serializable

/** An authenticated Supabase session (PW-033). */
@Serializable
data class AuthSession(
    val accessToken: String,
    val refreshToken: String,
    val expiresInSeconds: Long,
    val tokenType: String,
    val user: AuthUser,
)

@Serializable
data class AuthUser(
    val id: String,
    val email: String? = null,
)

/** Result of a registration: a session, or a pending email confirmation. */
sealed interface SignUpResult {
    data class Confirmed(val session: AuthSession) : SignUpResult
    data class ConfirmationRequired(val email: String) : SignUpResult
}

/** Typed auth failures so callers can render real messages (PW-033 error handling). */
sealed class AuthException(message: String) : Exception(message) {
    class InvalidCredentials : AuthException("Invalid email or password")
    class UserAlreadyExists : AuthException("An account with this email already exists")
    class WeakPassword(reason: String) : AuthException("Password rejected: $reason")
    class EmailNotConfirmed : AuthException("Email address is not confirmed yet")
    class NotAuthenticated : AuthException("No active session")
    class Network(cause: Throwable) : AuthException("Network error: ${cause.message}")
    class Unknown(val status: Int, body: String) : AuthException("Auth failed (HTTP $status): $body")
}

/** Persists a session so it survives restarts (session restoration, PW-033). */
interface SessionStorage {
    suspend fun load(): AuthSession?
    suspend fun save(session: AuthSession?)
}

class InMemorySessionStorage(private var session: AuthSession? = null) : SessionStorage {
    override suspend fun load(): AuthSession? = session
    override suspend fun save(session: AuthSession?) {
        this.session = session
    }
}
