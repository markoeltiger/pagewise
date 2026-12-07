package com.pagewise.sync.auth

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Email/password authentication against the Supabase GoTrue REST API (PW-033).
 *
 * Covers registration, sign-in, sign-out, session restoration (refresh-token
 * exchange) and typed error handling. All calls carry the publishable key;
 * there is no service key anywhere in the client.
 */
class AuthApi(
    private val config: SupabaseConfig,
    private val storage: SessionStorage,
    client: HttpClient? = null,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = client ?: HttpClient {
        install(ContentNegotiation) { json(this@AuthApi.json) }
    }
    private val ownsClient = client == null
    private val refreshMutex = Mutex()

    private var session: AuthSession? = null

    val currentSession: AuthSession? get() = session

    private fun authUrl(path: String) = "${config.url}/auth/v1/$path"

    /** Registration. Returns Confirmed when email confirmation is off. */
    suspend fun signUp(email: String, password: String): SignUpResult {
        val response = try {
            client.post(authUrl("signup")) {
                header("apikey", config.publishableKey)
                contentType(ContentType.Application.Json)
                setBody(mapOf("email" to email, "password" to password))
            }
        } catch (t: Throwable) {
            throw AuthException.Network(t)
        }
        if (!response.status.isSuccess()) throw response.toAuthException()
        val body = response.body<JsonObject>()
        // With email confirmation enabled, GoTrue returns a user object and no access token.
        val accessToken = body["access_token"]?.jsonPrimitive?.content
        return if (accessToken != null) {
            val s = parseSession(body)
            persist(s)
            SignUpResult.Confirmed(s)
        } else {
            SignUpResult.ConfirmationRequired(email)
        }
    }

    suspend fun signIn(email: String, password: String): AuthSession {
        val response = try {
            client.post(authUrl("token?grant_type=password")) {
                header("apikey", config.publishableKey)
                contentType(ContentType.Application.Json)
                setBody(mapOf("email" to email, "password" to password))
            }
        } catch (t: Throwable) {
            throw AuthException.Network(t)
        }
        if (!response.status.isSuccess()) throw response.toAuthException()
        val s = parseSession(response.body())
        persist(s)
        return s
    }

    suspend fun signOut() {
        val s = session ?: return
        try {
            client.post(authUrl("logout")) {
                header("apikey", config.publishableKey)
                header(HttpHeaders.Authorization, "Bearer ${s.accessToken}")
            }
        } catch (_: Throwable) {
            // Local sign-out still happens; the token will expire on its own.
        }
        persist(null)
    }

    /**
     * Session restoration: load the persisted session and exchange its
     * refresh token for fresh tokens. Returns null when there is no stored
     * session or the refresh token is no longer valid.
     */
    suspend fun restoreSession(): AuthSession? {
        val stored = storage.load() ?: return null
        return try {
            refresh(stored.refreshToken)
        } catch (e: AuthException.Network) {
            // Transient failure: keep the stored session so the next launch can retry.
            null
        } catch (e: AuthException) {
            persist(null)
            null
        }
    }

    /** A valid access token, refreshing the stored session when needed. */
    suspend fun requireAccessToken(): String {
        val s = session ?: storage.load() ?: throw AuthException.NotAuthenticated()
        val issued = sessionIssuedAtMs
        if (session != null && issued != null &&
            nowMs() < issued + (s.expiresInSeconds - 60) * 1000
        ) return s.accessToken
        return refresh(s.refreshToken).accessToken
    }

    private suspend fun refresh(refreshToken: String): AuthSession = refreshMutex.withLock {
        val response = try {
            client.post(authUrl("token?grant_type=refresh_token")) {
                header("apikey", config.publishableKey)
                contentType(ContentType.Application.Json)
                setBody(mapOf("refresh_token" to refreshToken))
            }
        } catch (t: Throwable) {
            throw AuthException.Network(t)
        }
        if (!response.status.isSuccess()) throw response.toAuthException()
        val s = parseSession(response.body())
        persist(s)
        s
    }

    /** The authenticated user for the current access token. */
    suspend fun currentUser(): AuthUser {
        val token = requireAccessToken()
        val response = try {
            client.get(authUrl("user")) {
                header("apikey", config.publishableKey)
                header(HttpHeaders.Authorization, "Bearer $token")
            }
        } catch (t: Throwable) {
            throw AuthException.Network(t)
        }
        if (!response.status.isSuccess()) throw response.toAuthException()
        val body = response.body<JsonObject>()
        return AuthUser(
            id = body["id"]!!.jsonPrimitive.content,
            email = body["email"]?.jsonPrimitive?.content,
        )
    }

    private var sessionIssuedAtMs: Long? = null
    private fun nowMs(): Long = kotlin.time.Clock.System.now().toEpochMilliseconds()

    private suspend fun persist(s: AuthSession?) {
        session = s
        sessionIssuedAtMs = if (s != null) nowMs() else null
        storage.save(s)
    }

    private fun parseSession(body: JsonObject): AuthSession {
        val userObj = body["user"] as? JsonObject
        return AuthSession(
            accessToken = body["access_token"]!!.jsonPrimitive.content,
            refreshToken = body["refresh_token"]!!.jsonPrimitive.content,
            expiresInSeconds = body["expires_in"]!!.jsonPrimitive.content.toLong(),
            tokenType = body["token_type"]?.jsonPrimitive?.content ?: "bearer",
            user = AuthUser(
                id = userObj?.get("id")!!.jsonPrimitive.content,
                email = userObj["email"]?.jsonPrimitive?.content,
            ),
        )
    }

    private suspend fun HttpResponse.toAuthException(): AuthException {
        val text = bodyAsText()
        val obj = runCatching { json.parseToJsonElement(text) as JsonObject }.getOrNull()
        val code = obj?.get("error_code")?.jsonPrimitive?.content
            ?: obj?.get("code")?.jsonPrimitive?.content
            ?: obj?.get("error")?.jsonPrimitive?.content
            ?: ""
        val msg = obj?.get("msg")?.jsonPrimitive?.content
            ?: obj?.get("message")?.jsonPrimitive?.content
            ?: obj?.get("error_description")?.jsonPrimitive?.content
            ?: text
        return when {
            code == "invalid_credentials" || msg.contains("Invalid login", ignoreCase = true) ->
                AuthException.InvalidCredentials()
            code == "user_already_exists" || msg.contains("already registered", ignoreCase = true) ->
                AuthException.UserAlreadyExists()
            code == "weak_password" -> AuthException.WeakPassword(msg)
            code == "email_not_confirmed" -> AuthException.EmailNotConfirmed()
            status.value == 401 || status.value == 403 -> AuthException.Unknown(status.value, msg)
            else -> AuthException.Unknown(status.value, msg)
        }
    }

    fun close() {
        if (ownsClient) client.close()
    }
}
