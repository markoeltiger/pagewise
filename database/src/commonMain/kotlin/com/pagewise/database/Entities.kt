package com.pagewise.database

/**
 * Local persistence entities (TDD section 8). Room (KMP) is the store on Android and
 * JVM desktop; the browser uses an IndexedDB adapter behind the same repository
 * contracts. Room annotations and the web adapter land in PW-013.
 *
 * All locally authored content is persisted before any remote synchronization attempt.
 *
 * Planned entities:
 *  - BookEntity, CollectionEntity, CollectionBookEntity
 *  - ReadingProgressEntity (per-device)
 *  - AnnotationEntity, NoteEntity, BookmarkEntity
 *  - SyncOutboxEntity, SyncCursorEntity, SyncDeviceEntity
 */
internal object DatabaseSchemaMarker
