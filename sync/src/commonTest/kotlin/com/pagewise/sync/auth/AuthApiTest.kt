package com.pagewise.sync.auth

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AuthApiTest {

    private val config = SupabaseConfig("https://test.supabase.co", "sb_publishable_test")

    private fun jsonHeaders() = headersOf("Content-Type", ContentType.Application.Json.toString())

    private fun sessionJson(access: String = "access-1", refresh: String = "refresh-1") = """
        {
          "access_token": "$access",
          "refresh_token": "$refresh",
          "expires_in": 3600,
          "token_type": "bearer",
          "user": {"id": "user-1", "email": "mark@example.com"}
        }
    """.trimIndent()

    private fun api(
        status: HttpStatusCode = HttpStatusCode.OK,
        body: String = sessionJson(),
        storage: SessionStorage = InMemorySessionStorage(),
        onRequest: (String) -> Unit = {},
    ): AuthApi {
        val engine = MockEngine { request ->
            onRequest(request.url.encodedPath + "?" + request.url.encodedQuery)
            respond(body, status, jsonHeaders())
        }
        val client = HttpClient(engine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
        return AuthApi(config, storage, client)
    }

    @Test
    fun signUpConfirmedReturnsSessionAndPersists() = runTest {
        val storage = InMemorySessionStorage()
        val result = api(storage = storage).signUp("mark@example.com", "secret-pw")
        val confirmed = assertIs<SignUpResult.Confirmed>(result)
        assertEquals("access-1", confirmed.session.accessToken)
        assertEquals("user-1", confirmed.session.user.id)
        assertEquals("access-1", storage.load()?.accessToken)
    }

    @Test
    fun signUpPendingConfirmationHasNoSession() = runTest {
        val userOnly = """{"id": "user-1", "email": "mark@example.com"}"""
        val result = api(body = userOnly).signUp("mark@example.com", "secret-pw")
        assertIs<SignUpResult.ConfirmationRequired>(result)
    }

    @Test
    fun signInHitsPasswordGrant() = runTest {
        var seen = ""
        val session = api(onRequest = { seen = it }).signIn("mark@example.com", "secret-pw")
        assertEquals("refresh-1", session.refreshToken)
        assertTrue(seen.contains("grant_type=password"))
    }

    @Test
    fun invalidCredentialsMapsToTypedError() = runTest {
        val err = """{"error":"invalid_grant","error_description":"Invalid login credentials"}"""
        assertFailsWith<AuthException.InvalidCredentials> {
            api(status = HttpStatusCode.BadRequest, body = err).signIn("a@b.c", "wrong")
        }
    }

    @Test
    fun weakPasswordMapsToTypedError() = runTest {
        val err = """{"code":422,"error_code":"weak_password","msg":"Password should be at least 6 characters"}"""
        assertFailsWith<AuthException.WeakPassword> {
            api(status = HttpStatusCode.UnprocessableEntity, body = err).signUp("a@b.c", "123")
        }
    }

    @Test
    fun restoreSessionWithoutStoredSessionIsNull() = runTest {
        assertNull(api().restoreSession())
    }

    @Test
    fun restoreSessionRefreshesStoredTokens() = runTest {
        val storage = InMemorySessionStorage(
            AuthSession("old-access", "old-refresh", 3600, "bearer", AuthUser("user-1"))
        )
        var seen = ""
        val restored = api(
            body = sessionJson(access = "new-access", refresh = "new-refresh"),
            storage = storage,
            onRequest = { seen = it },
        ).restoreSession()
        assertEquals("new-access", restored?.accessToken)
        assertTrue(seen.contains("grant_type=refresh_token"))
    }

    @Test
    fun failedRefreshClearsStoredSession() = runTest {
        val storage = InMemorySessionStorage(
            AuthSession("old-access", "old-refresh", 3600, "bearer", AuthUser("user-1"))
        )
        val err = """{"error":"invalid_grant","error_description":"Invalid Refresh Token"}"""
        val restored = api(status = HttpStatusCode.BadRequest, body = err, storage = storage).restoreSession()
        assertNull(restored)
        assertNull(storage.load())
    }

    @Test
    fun signOutClearsPersistedSession() = runTest {
        val storage = InMemorySessionStorage()
        val a = api(storage = storage)
        a.signIn("mark@example.com", "secret-pw")
        a.signOut()
        assertNull(storage.load())
        assertNull(a.currentSession)
    }

    @Test
    fun requireAccessTokenWithoutSessionThrows() = runTest {
        assertFailsWith<AuthException.NotAuthenticated> { api().requireAccessToken() }
    }
}
