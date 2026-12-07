package com.pagewise.app.di

import com.pagewise.core.usecase.GetLibrary
import com.pagewise.core.usecase.ImportBook
import com.pagewise.core.usecase.UpdateReadingProgress
import com.pagewise.sync.ChangeDownloader
import com.pagewise.sync.CursorStore
import com.pagewise.sync.InMemoryCursorStore
import com.pagewise.sync.InMemoryOutboxStore
import com.pagewise.sync.OutboxStore
import com.pagewise.sync.OutboxUploader
import com.pagewise.sync.PostgRestTransport
import com.pagewise.sync.RemoteChange
import com.pagewise.sync.RemoteChangeApplier
import com.pagewise.sync.SyncEngine
import com.pagewise.sync.auth.AuthApi
import com.pagewise.sync.auth.InMemorySessionStorage
import com.pagewise.sync.auth.SessionStorage
import com.pagewise.sync.auth.SupabaseConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.dsl.module

private val noopApplier = object : RemoteChangeApplier {
    // Real DB application lands with the sync adapters; downloads are inert until then.
    override suspend fun apply(changes: List<RemoteChange>) = Unit
}

/**
 * Shared Koin module (PW-009, ADR-0005). Repositories come from platformModule;
 * bindings are replaceable in tests via koin-test.
 */
val appModule = module {
    single { GetLibrary(get()) }
    single { ImportBook(get()) }
    single { UpdateReadingProgress(get()) }

    // Sync stack (PW-033/036/037/039). Inert until the user signs in: the
    // engine reports DISABLED and no network calls are made.
    single { SupabaseConfig.default() }
    single<SessionStorage> { InMemorySessionStorage() }
    single { AuthApi(get(), get()) }
    single { com.pagewise.app.settings.AuthController(get(), CoroutineScope(SupervisorJob() + Dispatchers.Default)) }
    single<OutboxStore> { InMemoryOutboxStore() }
    single<CursorStore> { InMemoryCursorStore() }
    single { PostgRestTransport(get(), accessToken = { get<AuthApi>().requireAccessToken() }) }
    single {
        SyncEngine(
            uploader = OutboxUploader(get(), get<PostgRestTransport>()),
            downloader = ChangeDownloader(
                get<PostgRestTransport>(), get(), noopApplier,
                deviceId = "device-local",
                accessToken = { get<AuthApi>().requireAccessToken() },
            ),
            outbox = get(),
            hasSession = { get<AuthApi>().currentSession != null },
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        )
    }
}
