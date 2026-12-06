# Pagewise — Product Requirements Document (PRD)

Status: Draft v0.1  
Project: Pagewise  
Product type: Open-source, cross-platform reading and knowledge workspace  
License proposal: AGPL-3.0  
Platforms: Android, macOS, Web  
Initial audience: Students, researchers and self-learners

---

## 1. Product vision

Pagewise is an open-source reading workspace that allows people to read, annotate, organize and retain knowledge from their books and documents across devices.

It combines a digital library, a PDF reader, a personal notebook and cross-device synchronization into one cohesive experience.

### Product promise

Never lose your place, your highlights or your thoughts again.

### Problem statement

People frequently read documents across different devices. Their reading progress, annotations and notes become fragmented across applications and platforms.

Existing solutions often specialize in only one part of the workflow:

- Reading documents.
- Managing research papers.
- Taking notes.
- Organizing digital libraries.
- Synchronizing documents.

Pagewise aims to connect these activities in one consistent experience.

## 2. Target users

### Primary: Students

People reading textbooks, lecture materials, academic papers and technical documentation.

Needs:
- Organize materials by subject.
- Highlight important passages.
- Take notes linked to specific pages.
- Continue reading across devices.

### Secondary: Self-learners

People reading technical books, personal development books and other educational material.

Needs:
- Maintain a reading habit.
- Organize a personal library.
- Capture ideas.
- Revisit previously highlighted information.

### Tertiary: Researchers

People working with research papers and technical documents.

Needs:
- Annotate PDFs.
- Organize research materials.
- Search annotations.
- Export notes.

## 3. Product principles

1. Reading comes first.
2. Offline functionality is fundamental.
3. User documents and notes belong to the user.
4. Synchronization must be reliable and transparent.
5. The interface should feel like a personal library, not enterprise document software.
6. Essential functionality must remain available in the open-source edition.
7. Accessibility and performance are product requirements, not optional enhancements.

## 4. Platforms

| Platform | MVP target |
|---|---|
| Android | Primary mobile application |
| macOS | Native desktop application |
| Web | Browser-based application |
| Windows | Future desktop support |
| Linux | Future desktop support |
| iOS | Future mobile support |

The initial release must establish a shared Kotlin codebase while allowing platform-specific implementations where necessary.

## 5. Functional requirements

### FR-01: Authentication

- Register an account.
- Sign in and sign out.
- Recover account access.
- Support local guest usage where feasible.
- Associate cloud data with the authenticated user.

Acceptance criteria:
- Users can access their own synchronized library.
- Authentication failures are handled gracefully.
- Private documents are never exposed to other users.

### FR-02: Personal library

- Import PDF documents.
- Display book covers or generated thumbnails.
- Store title, author and description.
- Create categories and collections.
- Add custom tags.
- Search the library.
- Track reading status: unread, reading, completed.

Acceptance criteria:
- Imported PDFs remain accessible offline after successful import.
- Documents can be removed from the library.
- Users can organize documents without modifying the original files.

### FR-03: PDF reader

- Open PDF documents.
- Navigate between pages.
- Zoom and scroll.
- Remember the last reading position.
- Restore reading position after application restart.
- Support bookmarks.
- Support text selection where the PDF permits it.

Acceptance criteria:
- Reopening a document restores its last saved position.
- Progress is saved locally without requiring connectivity.
- Reader navigation remains responsive on reasonably sized documents.

### FR-04: Annotations

Supported initial annotation types:

- Text highlights.
- Underlines.
- Highlight comments.
- Page-linked notes.
- Bookmarks.

Acceptance criteria:
- Annotations persist after closing and reopening a document.
- Annotations are associated with the correct document and page.
- Annotation data remains separate from the original PDF.
- Annotation coordinates remain aligned after zooming and reopening on another platform.

Freehand drawing is a candidate for a subsequent MVP increment after the core annotation system is validated.

### FR-05: Notebook

- Create notes for individual books.
- Link notes to specific pages.
- Display all highlights belonging to a book.
- Search notes.
- Export notes in Markdown.

Acceptance criteria:
- Notes are editable.
- Notes remain accessible offline.
- Notes preserve their relationship to their original book.

### FR-06: Synchronization

Synchronize:

- Library metadata.
- Collections and tags.
- Reading progress.
- Bookmarks.
- Highlights.
- Notes.

Requirements:

- Offline changes must be preserved.
- Synchronization must be resumable.
- Duplicate operations must not create duplicate records.
- Deletions must propagate across devices.
- Conflicts must not silently destroy user-authored notes.

Acceptance criteria:
- A user can annotate a book on Android and see the annotation on macOS and Web.
- A user can resume reading from another device.
- Temporary connectivity loss does not destroy local work.
- Synchronization failures are visible and recoverable.

### FR-07: File management

- Upload documents to configured cloud storage.
- Support local-only documents.
- Download documents for offline use.
- Display storage usage.
- Export original documents and user-generated data.
- Support account-level data deletion.

### FR-08: Settings

- Account management.
- Theme selection.
- Reading preferences.
- Synchronization settings.
- Storage management.
- Data export.

## 6. Non-functional requirements

| Area | Requirement |
|---|---|
| Performance | Responsive library and reader interactions |
| Reliability | No silent loss of user annotations |
| Security | Authenticated access and database isolation |
| Privacy | No document contents used for advertising |
| Offline | Core reading and annotation work offline |
| Accessibility | Keyboard navigation and scalable text |
| Maintainability | Modular architecture and automated tests |
| Portability | Platform-independent domain logic |

## 7. MVP exclusions

Not included in the initial release:

- AI document chat.
- AI summaries.
- EPUB support.
- Social reading.
- Shared annotations.
- Collaborative editing.
- OCR.
- Handwriting recognition.
- Advanced PDF text editing.
- Subscription billing.

These features require separate product validation.

## 8. Design direction

Visual reference: Ronas IT — Reading Web App UI Design.

Design principles:
- Warm ivory backgrounds.
- Elegant editorial typography.
- Terracotta and muted gold accents.
- Generous whitespace.
- Minimalist navigation.
- Book-focused visual hierarchy.
- Calm reading environment.

The interface must adapt to Android, desktop and browser interaction patterns without losing visual consistency.

## 9. Product success metrics

Initial release targets (proposed, not measured):

- Successful import and reopening of supported PDFs.
- Reading position restored correctly in cross-device tests.
- No lost annotations in synchronization test scenarios.
- All core reading operations work offline.
- Successful export of a user's library metadata, notes and annotations.
- First-time users can import and open a PDF without assistance.

Future product metrics:
- Weekly active readers.
- Books started and completed.
- Reading sessions per user.
- Cross-device usage.
- Seven-day and thirty-day retention.
- Annotation and note creation.

## 10. Release strategy

### v0.1 — Foundation
KMP project, shared architecture, design system and platform launch.

### v0.2 — Personal library
Authentication, PDF import, metadata, collections and local persistence.

### v0.3 — Reading workspace
PDF reader, bookmarks, progress and annotations.

### v0.4 — Knowledge notebook
Book notes, highlights management and export.

### v0.5 — Synchronization
Cloud storage, offline queue and multi-device synchronization.

### v1.0 — Public release
Android, macOS and Web, documentation, security review and self-hosting instructions.

## 11. Open-source commitment

The core application will be released under AGPL-3.0, subject to a dependency-license audit.

Community commitments:
- Public roadmap.
- Transparent issue tracking.
- Contribution guidelines.
- Documented architecture decisions.
- Security vulnerability reporting.
- Reproducible development setup.
- User data export and deletion.

The application must remain independently useful without a Pagewise Cloud subscription.

## 12. Product risks

| Risk | Mitigation |
|---|---|
| PDF rendering differences | Platform-specific engine adapters |
| Wasm limitations | Early browser proof of concept |
| Sync conflicts | Versioning and explicit conflict handling |
| Large documents | Streaming, caching and background downloads |
| Feature creep | Strict MVP scope |
| Existing competitors | Focus on continuity and knowledge retention |

## 13. Definition of MVP completion

Pagewise MVP is complete when a user can:

1. Import a PDF.
2. Organize it in a personal library.
3. Read it on Android.
4. Highlight passages and add notes.
5. Close the application.
6. Reopen the document and restore progress.
7. Open the same document on macOS and Web.
8. See synchronized annotations and notes.
9. Continue reading offline.
10. Export their data.

The MVP is a reliable reading workspace, not a feature-complete document editor.
