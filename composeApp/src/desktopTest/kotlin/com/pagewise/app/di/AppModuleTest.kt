package com.pagewise.app.di

import com.pagewise.core.model.Book
import com.pagewise.core.model.ReadingStatus
import com.pagewise.core.repository.BookImportInput
import com.pagewise.core.repository.BookRepository
import com.pagewise.core.usecase.GetLibrary
import com.pagewise.sync.CursorStore
import com.pagewise.sync.auth.SessionStorage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.Instant
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame

/**
 * PW-009: the shared Koin module is the app's wiring, and a test can replace any
 * binding in it. These run on the desktop target, which is the JVM the CI tests
 * already use.
 */
class AppModuleTest {
    private val now = Instant.parse("2026-12-09T09:00:00Z")
    private val book = Book(
        id = "b1", title = "Dune", author = "Frank Herbert", description = null,
        fileId = "f1", coverId = null, totalPages = 412,
        readingStatus = ReadingStatus.UNREAD, createdAt = now, updatedAt = now,
    )

    private class FakeBookRepository(private val books: List<Book>) : BookRepository {
        override fun observeBooks(): Flow<List<Book>> = flowOf(books)
        override suspend fun getBook(id: String): Book? = books.firstOrNull { it.id == id }
        override suspend fun importBook(input: BookImportInput): Book =
            error("the fake never imports")
        override suspend fun updateBook(book: Book) = Unit
        override suspend fun deleteBook(id: String) = Unit
    }

    @Test
    fun sharedModuleResolvesWithARepositorySwappedForATestDouble() = runBlocking {
        val app = koinApplication {
            modules(
                appModule,
                module { single<BookRepository> { FakeBookRepository(listOf(book)) } },
            )
        }
        try {
            val library = app.koin.get<GetLibrary>()
            assertEquals(listOf("Dune"), library().first().map { it.title })
            // Declared single: every screen gets the same instance.
            assertSame(library, app.koin.get<GetLibrary>())
        } finally {
            app.close()
        }
    }

    @Test
    fun desktopPlatformModuleSuppliesThePlatformBindings() {
        val app = koinApplication { modules(appModule, platformModule) }
        try {
            assertNotNull(app.koin.get<CursorStore>())
            assertNotNull(app.koin.get<SessionStorage>())
        } finally {
            app.close()
        }
    }
}
