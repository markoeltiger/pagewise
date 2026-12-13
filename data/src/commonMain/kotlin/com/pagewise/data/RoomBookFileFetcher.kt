package com.pagewise.data

import com.pagewise.database.PagewiseDatabase
import com.pagewise.sync.BookFileFetcher
import com.pagewise.sync.auth.AuthApi
import com.pagewise.sync.storage.StorageApi

/**
 * Room-backed fetcher for Android and desktop: the local path lives on the book
 * row, and a download writes the file then records its path (device-local state,
 * never through the outbox). The web build wires the same [BookFileFetcher] over
 * IndexedDB in its own module.
 */
fun roomBookFileFetcher(
    db: PagewiseDatabase,
    storage: StorageApi,
    auth: AuthApi,
    files: PlatformBookFiles,
): BookFileFetcher = BookFileFetcher(
    localPath = { bookId -> db.bookDao().getById(bookId)?.let { files.localPath(it) } },
    fetchBytes = { bookId ->
        auth.currentSession?.user?.id?.let { owner ->
            runCatching { storage.download(storage.pathFor(owner, bookId)) }.getOrNull()
        }
    },
    save = { bookId, bytes ->
        db.bookDao().getById(bookId)?.let { book ->
            files.writeForBook(book, bytes)?.also { path -> db.bookDao().updateFilePath(bookId, path) }
        }
    },
)
