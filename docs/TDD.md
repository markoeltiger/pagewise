# Pagewise — Technical Design Document (TDD)

Status: Draft v0.1  
Architecture: Kotlin Multiplatform + Compose Multiplatform  
Backend: Supabase  
Storage strategy: Offline-first with cloud synchronization  
Targets: Android, macOS, Web

---

## 1. Architecture overview

Pagewise uses a modular, offline-first architecture.

The application shares:
- Domain models.
- Business logic.
- Repository contracts.
- Use cases.
- Application state.
- Synchronization logic.
- Shared UI where appropriate.

Platform-specific implementations provide:
- PDF rendering.
- File system access.
- Native document pickers.
- Local database adapters.
- Background execution.
- Platform-specific drawing and selection integration.

### High-level architecture


             PAGEWISE CLIENTS
  ┌────────────┬────────────┬────────────┐
  │  Android   │  Desktop   │    Web     │
  │  Compose   │  Compose   │ Compose/Wasm│
  └─────┬──────┴──────┬─────┴──────┬─────┘
        │             │            │
        └─────────────┼────────────┘
                      │
             SHARED APPLICATION
  ┌─────────────────────────────────────┐
  │ Presentation / MVI                  │
  │ Domain / Use Cases                  │
  │ Repository Interfaces              │
  │ Synchronization Engine              │
  │ PDF Abstractions                    │
  └──────────────────┬──────────────────┘
                     │
          PLATFORM DATA ADAPTERS
  ┌────────────┬────────────┬────────────┐
  │ Room       │ Room       │ IndexedDB  │
  │ Android    │ JVM        │ Web        │
  └────────────┴────────────┴────────────┘
                     │
                SUPABASE
  ┌─────────────────────────────────────┐
  │ PostgreSQL                          │
  │ Auth                                │
  │ Object Storage                      │
  │ Synchronization API                 │
  └─────────────────────────────────────┘


## 2. Technology decisions

| Concern | Technology |
|---|---|
| Language | Kotlin |
| UI | Compose Multiplatform |
| Android | Android target |
| Desktop | Compose Desktop / JVM |
| Browser | Compose Multiplatform / Wasm |
| Architecture | Clean Architecture + MVI |
| DI | Koin |
| Networking | Ktor |
| Serialization | Kotlinx Serialization |
| Database Android | Room |
| Database Desktop | Room JVM |
| Database Web | IndexedDB adapter |
| Async | Coroutines + Flow |
| Backend | Supabase |
| Backend database | PostgreSQL |
| File storage | Supabase Storage |
| PDF Android | Android PdfRenderer initially |
| PDF Desktop | PDFBox or native PDFKit adapter |
| PDF Web | PDF.js |

Versions must be selected and pinned during project initialization after checking compatibility between Kotlin, Compose, Gradle and the relevant libraries.

## 3. Gradle project structure


pagewise/
├── composeApp/
│   └── src/
│       ├── commonMain/
│       ├── androidMain/
│       ├── desktopMain/
│       └── wasmJsMain/
│
├── core/
│   └── src/commonMain/
│
├── data/
│   └── src/
│       ├── commonMain/
│       ├── androidMain/
│       ├── desktopMain/
│       └── wasmJsMain/
│
├── database/
│   └── src/
│       ├── commonMain/
│       ├── androidMain/
│       ├── desktopMain/
│       └── wasmJsMain/
│
├── sync/
│   └── src/commonMain/
│
├── pdf/
│   └── src/
│       ├── commonMain/
│       ├── androidMain/
│       ├── desktopMain/
│       └── wasmJsMain/
│
├── backend/
│   └── supabase/
│       ├── migrations/
│       └── policies/
│
└── gradle/
    └── libs.versions.toml


Keep the module count intentionally small. Additional feature modules can be introduced when code ownership or build performance justifies them.

## 4. Architectural layers

### Presentation

Responsibilities:
- Compose UI.
- Screen state.
- User interactions.
- Navigation.
- ViewModels or presentation state holders.

Use MVI with:
- State.
- Intent.
- Reducer.
- Side effects.

### Domain

Responsibilities:
- Business rules.
- Entities.
- Repository interfaces.
- Use cases.

Example use cases:
- ImportBook.
- GetLibrary.
- UpdateReadingProgress.
- CreateHighlight.
- AddBookNote.
- SynchronizeLibrary.

The domain layer must not depend on Android, Compose, Supabase or PDF renderer implementations.

### Data

Responsibilities:
- Repository implementations.
- Database access.
- Remote data sources.
- DTO mapping.
- File metadata management.

### Sync

Responsibilities:
- Local change outbox.
- Remote upload.
- Change downloads.
- Conflict detection.
- Retry handling.
- Tombstones.

## 5. Domain models

### Book


data class Book(
    val id: String,
    val title: String,
    val author: String?,
    val description: String?,
    val fileId: String,
    val coverId: String?,
    val totalPages: Int?,
    val readingStatus: ReadingStatus,
    val createdAt: Instant,
    val updatedAt: Instant
)


### Reading progress


data class ReadingProgress(
    val bookId: String,
    val deviceId: String,
    val pageIndex: Int,
    val scrollOffset: Float,
    val zoomScale: Float,
    val updatedAt: Instant
)


### Annotation


data class Annotation(
    val id: String,
    val bookId: String,
    val pageIndex: Int,
    val type: AnnotationType,
    val selectedText: String?,
    val color: String,
    val note: String?,
    val bounds: List<PageRect>,
    val createdAt: Instant,
    val updatedAt: Instant
)


### PageRect

Coordinates must use a consistent page-space convention and be normalized or transformed against the original PDF page dimensions.


data class PageRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)


Do not use device screen coordinates for persistent annotations.

## 6. Repository interfaces


interface BookRepository {
    fun observeBooks(): Flow<List<Book>>

    suspend fun getBook(id: String): Book?

    suspend fun importBook(
        input: BookImportInput
    ): Book

    suspend fun deleteBook(id: String)
}



interface ReadingProgressRepository {
    suspend fun saveProgress(
        progress: ReadingProgress
    )

    suspend fun getProgress(
        bookId: String,
        deviceId: String
    ): ReadingProgress?
}



interface AnnotationRepository {
    fun observeAnnotations(
        bookId: String
    ): Flow<List<Annotation>>

    suspend fun create(
        annotation: Annotation
    )

    suspend fun update(
        annotation: Annotation
    )

    suspend fun delete(id: String)
}


Implementations should be injected through Koin.

## 7. PDF engine

Define a common contract:


interface PdfDocument {
    val pageCount: Int

    suspend fun renderPage(
        pageIndex: Int,
        scale: Float
    ): PdfPage

    suspend fun extractText(
        pageIndex: Int
    ): String

    suspend fun search(
        query: String
    ): List<PdfSearchResult>
}


A platform-specific factory opens documents.


interface PdfEngine {
    suspend fun open(
        source: PdfSource
    ): PdfDocument
}


Initial adapters:

- Android: PdfRenderer.
- Desktop: PDFBox or PDFKit through an appropriate JVM/native adapter.
- Web: PDF.js integration.

Rendering should support caching, cancellation, incremental page loading and memory limits.

Text selection and annotations should be validated separately from basic page rendering.

The PDF engine must preserve original documents. Annotation persistence belongs to Pagewise.

## 8. Local persistence

Room Multiplatform is the preferred database for Android and JVM desktop.

The browser requires a separate IndexedDB implementation behind the same repository contracts.

Core local entities:
- BookEntity.
- CollectionEntity.
- CollectionBookEntity.
- ReadingProgressEntity.
- AnnotationEntity.
- NoteEntity.
- BookmarkEntity.
- SyncOutboxEntity.
- SyncCursorEntity.
- SyncDeviceEntity.

All locally authored content must be persisted before attempting remote synchronization.

## 9. Backend design

Supabase services:

- Authentication.
- PostgreSQL.
- Object Storage.
- Row Level Security.

Suggested schema:

### profiles
- id UUID, references auth.users.
- display_name.
- created_at.

### books
- id UUID.
- owner_id UUID.
- title.
- author.
- description.
- file_path.
- file_hash.
- total_pages.
- reading_status.
- created_at.
- updated_at.
- deleted_at.

### collections
- id UUID.
- owner_id UUID.
- name.
- created_at.
- updated_at.

### collection_books
- collection_id UUID.
- book_id UUID.
- created_at.

### reading_progress
- id UUID.
- owner_id UUID.
- book_id UUID.
- device_id UUID.
- page_index.
- scroll_offset.
- zoom_scale.
- updated_at.

Use per-device progress records and a separately computed latest reading position. Do not blindly overwrite one device's position with a stale session from another.

### annotations
- id UUID.
- owner_id UUID.
- book_id UUID.
- page_index.
- type.
- selected_text.
- color.
- note.
- bounds JSONB.
- revision.
- created_at.
- updated_at.
- deleted_at.

### notes
- id UUID.
- owner_id UUID.
- book_id UUID.
- content.
- revision.
- created_at.
- updated_at.
- deleted_at.

### bookmarks
- id UUID.
- owner_id UUID.
- book_id UUID.
- page_index.
- label.
- created_at.

### sync_devices
- id UUID.
- owner_id UUID.
- last_seen_at.
- client_platform.

Add appropriate indexes and foreign keys.

All user-owned records must be protected by RLS. Validate ownership through the authenticated user ID, not client-supplied owner IDs.

## 10. Synchronization protocol

Use an offline-first model.

### Local write

1. User performs an operation.
2. Update local database transactionally.
3. Record an outbox operation.
4. Update the UI immediately.
5. Synchronize when connectivity is available.

### Upload

1. Read pending operations.
2. Send changes with unique operation IDs.
3. Apply server-side validation.
4. Acknowledge successful operations.
5. Remove acknowledged operations from the pending outbox.

### Download

1. Request changes after the stored server cursor.
2. Apply changes to the local database transactionally.
3. Process tombstones.
4. Update the cursor only after successful application.

### Conflict policies

- Reading progress: retain per-device positions.
- Highlights: merge independent annotation records.
- Notes: revision-based optimistic concurrency.
- Collection membership: merge independent membership operations.
- Metadata: version checks and explicit resolution when necessary.

Never silently discard a conflicting user-authored note.

### Retry strategy

- Exponential backoff.
- Idempotency keys.
- Bounded retry policy.
- Visible synchronization status.
- Manual retry.

## 11. File storage

PDF documents are stored separately from metadata.

Recommended structure:


storage/
└── documents/
    └── {user_id}/
        └── {book_id}/
            └── original.pdf


Requirements:
- Private buckets.
- Authenticated uploads.
- Signed downloads or equivalent authenticated access.
- File size limits.
- MIME validation.
- File hash verification.
- Upload retry and recovery.
- Local offline cache.

Use content hashes for duplicate detection within the same user's library.

For large documents, use resumable upload/download mechanisms where supported.

## 12. Design system

Shared Compose components:

- AppScaffold.
- NavigationSidebar.
- BottomNavigation.
- BookCard.
- BookGrid.
- CollectionCard.
- ReaderToolbar.
- ReaderPage.
- HighlightToolbar.
- AnnotationCard.
- NotebookEditor.
- ReadingProgressIndicator.

Visual tokens:
- Warm ivory background.
- Ink typography.
- Terracotta primary accent.
- Muted gold secondary accent.
- Consistent spacing and typography scales.

The design system must adapt to touch, mouse, keyboard and different window sizes.

## 13. Security

- Supabase Auth for cloud identity.
- RLS for user-owned records.
- Private document storage.
- No service-role keys in client applications.
- Secure local credential storage.
- HTTPS.
- Input and file validation.
- Dependency vulnerability checks.
- User-controlled export and deletion.
- Document privacy by default.

Self-hosting documentation must clearly explain secret management, backups and database migrations.

## 14. Testing strategy

### Common tests
- Domain use cases.
- Repository contracts.
- Sync operation handling.
- Conflict policies.
- Annotation transformations.

### Android tests
- PDF rendering.
- Import workflow.
- Offline behavior.
- Reader UI.
- Database persistence.

### Desktop tests
- File access.
- PDF rendering.
- Window resizing.
- Keyboard navigation.

### Web tests
- PDF.js integration.
- IndexedDB persistence.
- Browser storage limits.
- Reload and recovery.
- Browser compatibility.

### Integration tests
- Two-device synchronization.
- Duplicate operation handling.
- Offline changes.
- Conflicting note edits.
- File upload interruptions.
- Data export and restoration.

## 15. Architecture decisions

Initial ADRs to create:

- ADR-001: Kotlin Multiplatform and Compose Multiplatform.
- ADR-002: Offline-first application architecture.
- ADR-003: Supabase as initial backend.
- ADR-004: Platform-specific PDF rendering.
- ADR-005: Repository abstraction for platform storage.
- ADR-006: Synchronization and conflict resolution.
- ADR-007: AGPL-3.0 licensing.
- ADR-008: Open-source core and optional hosted service.

## 16. Technical risks and validation gates

Before declaring architecture production-ready, validate:

1. Compose Wasm launch and browser compatibility.
2. PDF.js integration with the shared reader model.
3. Android and desktop PDF annotation coordinate consistency.
4. Room JVM and IndexedDB adapter behavior.
5. Offline outbox recovery after application termination.
6. Concurrent edits and conflict recovery.
7. Large PDF memory usage.

No architecture decision should be considered validated merely because the application compiles.

Definition of technical success: one Kotlin domain model and synchronization protocol working reliably across Android, macOS and browser clients, with platform-appropriate storage and PDF rendering.
