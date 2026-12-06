package com.pagewise.data

import com.pagewise.core.model.Book
import com.pagewise.core.model.ReadingProgress
import com.pagewise.core.model.ReadingStatus
import com.pagewise.database.BookEntity
import com.pagewise.database.ReadingProgressEntity
import kotlinx.datetime.Instant

fun BookEntity.toDomain(): Book = Book(
    id = id, title = title, author = author, description = description,
    fileId = filePath, coverId = null, totalPages = totalPages,
    readingStatus = runCatching { ReadingStatus.valueOf(readingStatus) }.getOrDefault(ReadingStatus.UNREAD),
    createdAt = Instant.fromEpochMilliseconds(createdAtEpochMs),
    updatedAt = Instant.fromEpochMilliseconds(updatedAtEpochMs),
)

fun ReadingProgressEntity.toDomain(): ReadingProgress = ReadingProgress(
    bookId = bookId, deviceId = deviceId, pageIndex = pageIndex,
    scrollOffset = scrollOffset, zoomScale = zoomScale,
    updatedAt = Instant.fromEpochMilliseconds(updatedAtEpochMs),
)

fun ReadingProgress.toEntity(): ReadingProgressEntity = ReadingProgressEntity(
    bookId = bookId, deviceId = deviceId, pageIndex = pageIndex,
    scrollOffset = scrollOffset, zoomScale = zoomScale,
    updatedAtEpochMs = updatedAt.toEpochMilliseconds(),
)
