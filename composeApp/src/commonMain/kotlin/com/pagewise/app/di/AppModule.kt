package com.pagewise.app.di

import com.pagewise.core.usecase.GetLibrary
import com.pagewise.core.usecase.ImportBook
import com.pagewise.core.usecase.UpdateReadingProgress
import com.pagewise.sync.DeviceIdProvider
import com.pagewise.sync.ChangeDownloader
import com.pagewise.sync.OutboxUploader
import com.pagewise.sync.PostgRestTransport
import com.pagewise.sync.SyncEngine
import com.pagewise.sync.auth.AuthApi
import com.pagewise.sync.BookUploadService
import com.pagewise.sync.storage.StorageApi
import com.pagewise.sync.auth.SupabaseConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.dsl.module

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
    // SessionStorage comes from platformModule (file on desktop/Android, memory on web).
    single { AuthApi(get(), get()) }
    single { com.pagewise.app.settings.AuthController(get(), get(), CoroutineScope(SupervisorJob() + Dispatchers.Default)) }
    // OutboxStore/CursorStore come from platformModule (Room on desktop/Android, memory on web).
    single {
        PostgRestTransport(
            get(),
            accessToken = { get<AuthApi>().requireAccessToken() },
            ownerId = { get<AuthApi>().currentSession?.user?.id },
            afterTombstone = { type, id ->
                // Deleting a book also removes its cloud file (PW-042).
                val owner = get<AuthApi>().currentSession?.user?.id
                if (type == "book" && owner != null) {
                    val storage = get<StorageApi>()
                    storage.delete(storage.pathFor(owner, id))
                }
            },
        )
    }
    single { StorageApi(get(), accessToken = { get<AuthApi>().requireAccessToken() }) }
    single { com.pagewise.sync.CloudDataService(get(), accessToken = { get<AuthApi>().requireAccessToken() }, storage = get()) }
    single {
        BookUploadService(get(), get(), get(), CoroutineScope(SupervisorJob() + Dispatchers.Default))
    }
    single {
        SyncEngine(
            uploader = OutboxUploader(get(), get<PostgRestTransport>()),
            downloader = ChangeDownloader(
                get<PostgRestTransport>(), get(), get(),
                deviceId = get<DeviceIdProvider>().deviceId(),
                accessToken = { get<AuthApi>().requireAccessToken() },
            ),
            outbox = get(),
            hasSession = { get<AuthApi>().currentSession != null },
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        )
    }
}
