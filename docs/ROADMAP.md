# Pagewise — GitHub Project Roadmap

Status: Proposed backlog v0.1  
Planning method: Milestones + Epics + Issues  
Issue convention: One independently testable engineering task per issue.

---

## 1. GitHub project configuration

### Repository

pagewise

Suggested description:

> An open-source, cross-platform reading and knowledge workspace built with Kotlin Multiplatform. Read, annotate, organize and synchronize your books across devices.

Suggested topics:

kotlin kotlin-multiplatform compose-multiplatform pdf-reader open-source offline-first knowledge-management supabase

### Labels

Type
- type:feature
- type:bug
- type:chore
- type:documentation
- type:security
- type:research

Area
- area:android
- area:desktop
- area:web
- area:shared
- area:pdf
- area:sync
- area:backend
- area:design

Priority
- priority:critical
- priority:high
- priority:medium
- priority:low

Community
- good first issue
- help wanted
- blocked
- needs discussion

---

## 2. Milestones

| Milestone | Objective |
|---|---|
| M0 — Project foundation | Architecture and repository setup |
| M1 — Platform foundation | Android, desktop and web launch |
| M2 — Personal library | Import and organize PDFs |
| M3 — Reading experience | Reader, progress and bookmarks |
| M4 — Knowledge workspace | Highlights, annotations and notes |
| M5 — Synchronization | Offline-first multi-device experience |
| M6 — Public beta | Quality, documentation and deployment |
| M7 — v1.0 | Production-ready public release |

---

# M0 — Project foundation

Goal: Establish the project identity and development standards.

### PW-001 — Create public GitHub repository
Labels: type:chore, priority:critical

Acceptance criteria:
- Repository created.
- Project description and topics configured.
- Default branch protected.
- Issue and pull request templates configured.
- Initial README published.

### PW-002 — Add product documentation
Labels: type:documentation, priority:critical

Acceptance criteria:
- PRD committed.
- TDD committed.
- Roadmap committed.
- Documentation versioned.

### PW-003 — Add open-source license
Labels: type:chore, priority:high

Acceptance criteria:
- AGPL-3.0 license reviewed and added.
- Dependency license policy documented.
- Third-party notices strategy established.

### PW-004 — Establish contribution guidelines
Labels: type:documentation, priority:medium

Acceptance criteria:
- CONTRIBUTING.md.
- CODE_OF_CONDUCT.md.
- SECURITY.md.
- Issue templates.
- Pull request template.

### PW-005 — Create architecture decision records
Labels: type:documentation, area:shared

Acceptance criteria:
- Initial ADRs published.
- Architecture decisions include rationale and alternatives.
- Superseded decisions can be tracked.

---

# M1 — Platform foundation

Goal: Launch the shared application on all three target platforms.

### PW-006 — Initialize Kotlin Multiplatform project
Labels: type:chore, area:shared, priority:critical

Acceptance criteria:
- Android target builds.
- JVM desktop target builds.
- Wasm browser target builds.
- Shared Compose UI renders.
- Gradle dependencies are centralized.

### PW-007 — Establish shared design system
Labels: type:feature, area:design

Acceptance criteria:
- Color tokens.
- Typography.
- Spacing.
- Buttons.
- Cards.
- Inputs.
- Light theme.
- Dark theme foundations.

### PW-008 — Implement application navigation
Labels: type:feature, area:shared

Acceptance criteria:
- Library destination.
- Reader destination.
- Notebook destination.
- Settings destination.
- Platform-adaptive navigation.

### PW-009 — Set up dependency injection
Labels: type:chore, area:shared

Acceptance criteria:
- Koin configured.
- Platform-specific bindings supported.
- Dependencies can be replaced in tests.

### PW-010 — Establish automated build pipeline
Labels: type:chore, area:shared

Acceptance criteria:
- Gradle build workflow.
- Common unit tests.
- Android build.
- Desktop build.
- Web compilation.
- Build results reported on pull requests.

### PW-011 — Validate Compose Wasm browser support
Labels: type:research, area:web, priority:critical

Acceptance criteria:
- Browser application launches.
- Navigation works.
- Browser compatibility documented.
- IndexedDB feasibility tested.
- PDF.js integration feasibility investigated.

This is a technical validation gate, not a cosmetic task.

---

# M2 — Personal library

Goal: Import and organize documents locally.

### PW-012 — Design domain models
Labels: type:feature, area:shared

Acceptance criteria:
- Book.
- Collection.
- Tag.
- ReadingStatus.
- File metadata.
- Common serialization.

### PW-013 — Implement local persistence
Labels: type:feature, area:shared

Acceptance criteria:
- Room Android implementation.
- Room JVM implementation.
- IndexedDB browser adapter.
- Common repository contracts.
- Database migration strategy.

### PW-014 — Implement PDF file import
Labels: type:feature, area:pdf

Acceptance criteria:
- Android document picker.
- Desktop file picker.
- Browser file picker.
- Import validation.
- Local file persistence.
- Duplicate detection.

### PW-015 — Implement library screen
Labels: type:feature, area:design

Acceptance criteria:
- Book grid and list views.
- Book cards.
- Search.
- Empty state.
- Loading and error states.

### PW-016 — Implement collections and categories
Labels: type:feature, area:shared

Acceptance criteria:
- Create collection.
- Rename collection.
- Delete collection.
- Add and remove books.
- Filter library by collection.

### PW-017 — Implement book metadata editing
Labels: type:feature, area:shared

Acceptance criteria:
- Edit title.
- Edit author.
- Edit description.
- Update reading status.
- Persist changes locally.

---

# M3 — Reading experience

Goal: Deliver a reliable cross-platform PDF reader.

### PW-018 — Define PDF engine abstraction
Labels: type:feature, area:pdf, priority:critical

Acceptance criteria:
- Common PdfEngine interface.
- Common PdfDocument interface.
- Page model.
- Rendering result model.
- Error handling.
- Platform adapter contracts.

### PW-019 — Implement Android PDF renderer
Labels: type:feature, area:android, area:pdf

Acceptance criteria:
- Open supported PDFs.
- Render individual pages.
- Zoom and scroll.
- Release native resources.
- Handle invalid documents.

### PW-020 — Implement macOS PDF renderer
Labels: type:feature, area:desktop, area:pdf

Acceptance criteria:
- Open local PDFs.
- Render pages.
- Zoom and scroll.
- Efficient page loading.
- Documented renderer choice.

### PW-021 — Integrate PDF.js with Web
Labels: type:feature, area:web, area:pdf

Acceptance criteria:
- Load imported PDFs.
- Render pages.
- Navigate documents.
- Zoom.
- Browser resource lifecycle handled.
- PDF.js integration documented.

### PW-022 — Implement reading progress
Labels: type:feature, area:shared

Acceptance criteria:
- Save page index.
- Save scroll position.
- Save zoom state.
- Restore progress after restart.
- Save without internet connectivity.

### PW-023 — Implement bookmarks
Labels: type:feature, area:shared

Acceptance criteria:
- Add bookmark.
- Rename bookmark.
- Remove bookmark.
- Navigate to bookmarked page.

### PW-024 — Optimize PDF rendering
Labels: type:feature, area:pdf

Acceptance criteria:
- Page rendering cache.
- Lazy loading.
- Cancellation of unnecessary rendering work.
- Memory usage monitored.
- Large-document test cases.

---

# M4 — Knowledge workspace

Goal: Transform the PDF reader into a reading and annotation workspace.

### PW-025 — Implement annotation domain model
Labels: type:feature, area:shared

Acceptance criteria:
- Annotation types.
- Page coordinates.
- Color representation.
- Selected text.
- Comment model.
- Creation and update timestamps.

### PW-026 — Implement text highlighting
Labels: type:feature, area:pdf

Acceptance criteria:
- Select text.
- Create highlight.
- Change highlight color.
- Remove highlight.
- Reopen document and restore highlight.

### PW-027 — Implement annotation positioning
Labels: type:feature, area:pdf, priority:high

Acceptance criteria:
- Persist page-space geometry.
- Normalize coordinate transformations.
- Preserve alignment after zooming.
- Validate cross-platform rendering.

### PW-028 — Implement highlight comments
Labels: type:feature, area:shared

Acceptance criteria:
- Add comment to highlight.
- Edit comment.
- Delete comment.
- Display comments in context.

### PW-029 — Implement book notebook
Labels: type:feature, area:shared

Acceptance criteria:
- Create book notes.
- Edit notes.
- Associate notes with pages.
- Persist offline.
- Display notes by book.

### PW-030 — Implement unified highlights view
Labels: type:feature, area:design

Acceptance criteria:
- List highlights by book.
- Show selected text.
- Display page reference.
- Navigate to original location.
- Filter by color.

### PW-031 — Implement notes search and export
Labels: type:feature, area:shared

Acceptance criteria:
- Search notes.
- Search highlights.
- Export Markdown.
- Preserve book and page references.

---

# M5 — Synchronization

Goal: Make the same reading workspace available everywhere.

### PW-032 — Initialize Supabase backend
Labels: type:chore, area:backend, priority:critical

Acceptance criteria:
- Development project.
- Database migrations.
- Authentication configured.
- Storage buckets.
- Environment configuration.

### PW-033 — Implement authentication
Labels: type:feature, area:backend

Acceptance criteria:
- Registration.
- Sign-in.
- Sign-out.
- Session restoration.
- Error handling.

### PW-034 — Implement database RLS policies
Labels: type:security, area:backend, priority:critical

Acceptance criteria:
- User ownership enforced.
- Private document storage.
- Unauthorized cross-user access tests.
- Migration and policy tests.

### PW-035 — Implement cloud file upload
Labels: type:feature, area:backend

Acceptance criteria:
- Authenticated upload.
- File hash validation.
- Upload recovery.
- Private storage.
- Metadata persistence.

### PW-036 — Implement synchronization outbox
Labels: type:feature, area:sync, priority:critical

Acceptance criteria:
- Transactional local operations.
- Unique operation identifiers.
- Pending operation tracking.
- Retry handling.
- Acknowledgement handling.

### PW-037 — Implement remote change download
Labels: type:feature, area:sync

Acceptance criteria:
- Cursor-based synchronization.
- Incremental updates.
- Transactional application.
- Tombstone handling.
- Recovery after interruption.

### PW-038 — Implement conflict resolution
Labels: type:feature, area:sync, priority:critical

Acceptance criteria:
- Per-device reading progress.
- Revision-based note updates.
- Annotation merge.
- Collection membership merge.
- No silent loss of user-authored content.

### PW-039 — Implement sync status UI
Labels: type:feature, area:design

Acceptance criteria:
- Synced state.
- Pending changes.
- Offline state.
- Failed synchronization.
- Retry action.

### PW-040 — Implement cross-device integration tests
Labels: type:feature, area:sync, priority:critical

Acceptance criteria:
- Android to desktop.
- Desktop to web.
- Web to Android.
- Offline editing.
- Concurrent note editing.
- Interrupted upload.
- Application restart during synchronization.

---

# M6 — Public beta

Goal: Prepare a stable release for early adopters.

### PW-041 — Implement data export
Labels: type:feature, area:shared

Acceptance criteria:
- Export library metadata.
- Export notes.
- Export annotations.
- Preserve original documents.
- Document export format.

### PW-042 — Implement data deletion
Labels: type:feature, area:backend

Acceptance criteria:
- Delete individual documents.
- Delete account data.
- Clean up cloud files.
- Propagate deletion.
- Document retention behavior.

### PW-043 — Accessibility and usability audit
Labels: type:chore, area:design

Acceptance criteria:
- Keyboard navigation.
- Scalable typography.
- Accessible labels.
- Contrast verification.
- Screen reader review.

### PW-044 — Performance and stability testing
Labels: type:chore, priority:high

Acceptance criteria:
- Large PDF test suite.
- Memory profiling.
- Startup measurement.
- Reader responsiveness.
- Synchronization load tests.

### PW-045 — Self-hosting deployment
Labels: type:feature, area:backend

Acceptance criteria:
- Docker-based deployment instructions.
- Database migrations.
- Storage setup.
- Environment variable documentation.
- Backup and restore guide.

### PW-046 — Publish developer documentation
Labels: type:documentation

Acceptance criteria:
- Setup instructions.
- Architecture overview.
- Contribution guide.
- Testing instructions.
- Release process.

### PW-047 — Publish public beta
Labels: type:chore, priority:critical

Acceptance criteria:
- Android beta build.
- macOS beta build.
- Public Web deployment.
- Release notes.
- Known issues documented.
- Feedback channel established.

---

# M7 — v1.0 public release

### PW-048 — Complete release security audit
Labels: type:security, priority:critical

### PW-049 — Complete cross-platform regression suite
Labels: type:chore, priority:critical

### PW-050 — Publish v1.0 release
Labels: type:chore, priority:critical

Acceptance criteria:
- Release artifacts published.
- Version tagged.
- Documentation finalized.
- Migration instructions available.
- Changelog published.
- Open-source license and notices verified.

---

## 3. Issue dependencies

Recommended execution order:


flowchart TD
    A["M0: Project foundation"] --> B["M1: Platform foundation"]
    B --> C["M2: Personal library"]
    C --> D["M3: Reading experience"]
    D --> E["M4: Knowledge workspace"]
    C --> F["M5: Backend and synchronization"]
    E --> F
    F --> G["M6: Public beta"]
    G --> H["M7: v1.0"]


Some backend and PDF-engine work can proceed in parallel once the repository and domain contracts are established.

## 4. Suggested first sprint

Do not start with fifty issues simultaneously.

First sprint:

1. PW-001 — Create repository.
2. PW-002 — Add documentation.
3. PW-003 — Add license.
4. PW-005 — Create ADRs.
5. PW-006 — Initialize KMP project.
6. PW-007 — Establish design system.
7. PW-010 — Set up CI.
8. PW-011 — Validate Wasm.

### Sprint completion criteria

- Project builds on all three targets.
- Shared UI launches.
- Browser feasibility has been tested.
- Architecture documentation is committed.
- CI reports build and test results.

## 5. GitHub project management

Recommended GitHub Projects fields:

| Field | Values |
|---|---|
| Status | Backlog, Ready, In Progress, Review, Done |
| Priority | Critical, High, Medium, Low |
| Milestone | M0–M7 |
| Platform | Android, Desktop, Web, Shared, Backend |
| Estimate | 1, 2, 3, 5, 8 |

Estimation guideline:
- 1: Very small.
- 2: Small.
- 3: Medium.
- 5: Large.
- 8: Needs decomposition.

### Pull request requirements

Every PR should:
- Reference an issue.
- Describe the problem and solution.
- Include testing evidence.
- Include screenshots for visual changes.
- Pass applicable CI checks.
- Update documentation when necessary.

## 6. Definition of done

An issue is done only when:
- Its acceptance criteria are met.
- Relevant tests pass.
- No known data-integrity regression exists.
- Platform-specific behavior is documented.
- Code is reviewed.
- Documentation is updated where needed.

## 7. Community contribution strategy

Early community issues should include:
- Documentation improvements.
- Design system components.
- Unit tests.
- Platform-specific PDF investigations.
- Accessibility improvements.
- Bug reports with reproduction steps.

Do not label large architecture changes as good first issues.

Roadmap principle: Every milestone should result in something usable, testable and demonstrable. The first public release should be small enough to maintain and reliable enough for people to trust with their reading library.
