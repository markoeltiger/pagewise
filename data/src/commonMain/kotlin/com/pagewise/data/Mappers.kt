package com.pagewise.data

import com.pagewise.core.model.Annotation
import com.pagewise.core.model.AnnotationType
import com.pagewise.core.model.Book
import com.pagewise.core.model.Bookmark
import com.pagewise.core.model.Collection
import com.pagewise.core.model.Note
import com.pagewise.core.model.PageRect
import com.pagewise.core.model.ReadingProgress
import com.pagewise.core.model.ReadingStatus
import com.pagewise.database.AnnotationEntity
import com.pagewise.database.BookEntity
import com.pagewise.database.BookmarkEntity
import com.pagewise.database.CollectionEntity
import com.pagewise.database.NoteEntity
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

private fun encodeBounds(bounds: List<PageRect>): String =
    bounds.joinToString(";") { "${'$'}{it.left},${'$'}{it.top},${'$'}{it.right},${'$'}{it.bottom}" }

private fun decodeBounds(encoded: String): List<PageRect> =
    encoded.split(';').filter { it.isNotBlank() }.mapNotNull { part ->
        val v = part.split(',')
        if (v.size != 4) null else PageRect(
            v[0].toFloatOrNull() ?: return@mapNotNull null,
            v[1].toFloatOrNull() ?: return@mapNotNull null,
            v[2].toFloatOrNull() ?: return@mapNotNull null,
            v[3].toFloatOrNull() ?: return@mapNotNull null,
        )
    }

fun AnnotationEntity.toDomain(): Annotation = Annotation(
    id = id, bookId = bookId, pageIndex = pageIndex,
    type = runCatching { AnnotationType.valueOf(type) }.getOrDefault(AnnotationType.HIGHLIGHT),
    selectedText = selectedText, color = color, note = note,
    bounds = decodeBounds(boundsEncoded),
    createdAt = Instant.fromEpochMilliseconds(createdAtEpochMs),
    updatedAt = Instant.fromEpochMilliseconds(updatedAtEpochMs),
)

fun Annotation.toEntity(): AnnotationEntity = AnnotationEntity(
    id = id, bookId = bookId, pageIndex = pageIndex, type = type.name,
    selectedText = selectedText, color = color, note = note,
    boundsEncoded = encodeBounds(bounds),
    createdAtEpochMs = createdAt.toEpochMilliseconds(),
    updatedAtEpochMs = updatedAt.toEpochMilliseconds(),
)

fun NoteEntity.toDomain(): Note = Note(
    id = id, bookId = bookId, pageIndex = pageIndex, content = content, revision = revision,
    createdAt = Instant.fromEpochMilliseconds(createdAtEpochMs),
    updatedAt = Instant.fromEpochMilliseconds(updatedAtEpochMs),
)

fun Note.toEntity(): NoteEntity = NoteEntity(
    id = id, bookId = bookId, pageIndex = pageIndex, content = content, revision = revision,
    createdAtEpochMs = createdAt.toEpochMilliseconds(),
    updatedAtEpochMs = updatedAt.toEpochMilliseconds(),
)

fun BookmarkEntity.toDomain(): Bookmark = Bookmark(
    id = id, bookId = bookId, pageIndex = pageIndex, label = label,
    createdAt = Instant.fromEpochMilliseconds(createdAtEpochMs),
)

fun Bookmark.toEntity(): BookmarkEntity = BookmarkEntity(
    id = id, bookId = bookId, pageIndex = pageIndex, label = label,
    createdAtEpochMs = createdAt.toEpochMilliseconds(),
)

fun CollectionEntity.toDomain(): Collection = Collection(
    id = id, name = name,
    createdAt = Instant.fromEpochMilliseconds(createdAtEpochMs),
    updatedAt = Instant.fromEpochMilliseconds(updatedAtEpochMs),
)
