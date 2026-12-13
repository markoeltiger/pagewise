package com.pagewise.app.di

import com.pagewise.core.repository.AnnotationRepository
import com.pagewise.core.repository.BookmarkRepository
import com.pagewise.core.repository.CollectionRepository
import com.pagewise.core.repository.BookRepository
import com.pagewise.core.repository.NoteRepository
import com.pagewise.core.repository.ReadingProgressRepository
import com.pagewise.data.DesktopBookFiles
import com.pagewise.data.DesktopBookImport
import com.pagewise.data.BookFileFetcher
import com.pagewise.data.StorageReconciler
import com.pagewise.data.roomBookFileFetcher
import com.pagewise.data.RoomAnnotationRepository
import com.pagewise.data.RoomBookRepository
import com.pagewise.data.RoomBookmarkRepository
import com.pagewise.data.RoomCollectionRepository
import com.pagewise.data.RoomNoteRepository
import com.pagewise.data.RoomReadingProgressRepository
import com.pagewise.database.PagewiseDatabase
import com.pagewise.database.createDatabase
import com.pagewise.data.RoomChangeApplier
import com.pagewise.data.RoomOutboxStore
import com.pagewise.sync.BookFileSource
import com.pagewise.sync.CursorStore
import com.pagewise.sync.DeviceIdProvider
import com.pagewise.sync.FileDeviceIdProvider
import com.pagewise.sync.InMemoryCursorStore
import com.pagewise.sync.OutboxStore
import com.pagewise.sync.PostSyncTask
import com.pagewise.sync.RemoteChangeApplier
import com.pagewise.sync.auth.FileSessionStorage
import com.pagewise.sync.auth.SessionStorage
import org.koin.dsl.module

actual val platformModule = module {
    single<PagewiseDatabase> { createDatabase() }
    single<BookRepository> { RoomBookRepository(get()) }
    single<ReadingProgressRepository> { RoomReadingProgressRepository(get()) }
    single<AnnotationRepository> { RoomAnnotationRepository(get()) }
    single<NoteRepository> { RoomNoteRepository(get()) }
    single<BookmarkRepository> { RoomBookmarkRepository(get()) }
    single<CollectionRepository> { RoomCollectionRepository(get()) }
    single { DesktopBookImport(get(), get()) }
    single<OutboxStore> { RoomOutboxStore(get()) }
    single<RemoteChangeApplier> { RoomChangeApplier(get()) }
    single<PostSyncTask> {
        StorageReconciler(get(), get(), get(), DesktopBookFiles(),
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default))
    }
    single<BookFileFetcher> {
        roomBookFileFetcher(get(), get(), get(), DesktopBookFiles())
    }
    single<CursorStore> { InMemoryCursorStore() }
    single<SessionStorage> {
        FileSessionStorage(java.io.File(System.getProperty("user.home"), ".pagewise/session.json"))
    }
    single<DeviceIdProvider> {
        FileDeviceIdProvider(java.io.File(System.getProperty("user.home"), ".pagewise/device-id"))
    }
    single<BookFileSource> {
        object : BookFileSource {
            override suspend fun bytesFor(fileId: String): ByteArray? =
                runCatching { java.io.File(fileId).readBytes() }.getOrNull()
        }
    }
}
