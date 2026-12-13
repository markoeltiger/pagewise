# Cross-platform regression suite (PW-049)

What is covered by an automated check, what needs hands, and where the holes
are. "Automated" means a test or a CI job fails when the behaviour breaks; it
does not mean the UI was exercised unless the row says so.

## What runs on every push

| Suite | Runtime | Covers |
| --- | --- | --- |
| `core` tests | JVM and Node | domain models, page geometry (8 cases), library export, notes export |
| `sync` common tests | JVM and Node | outbox retry/park/dedupe, change download cursors, PostgREST mapping, storage upload/hash, auth errors, sync state machine |
| `sync` JVM test | JVM | cross-device flows against a fake server: create propagates, incremental second sync, tombstone delete, conflict preserved, per-device progress |
| `database` JVM test | JVM | Room round-trips for books, progress, annotations, notes, bookmarks, collections |
| `pdf` JVM test | JVM | open/render/extract, normalized spans, `/Rotate 90` page, 300-page stress with timings |
| `composeApp` desktop test | JVM | Koin graph resolves with a test double, platform bindings present |
| `screenshot` job | Xvfb + desktop app | the packaged app launches, seeds a PDF, renders the reader page and the library |
| `package-web`, `pages` | Wasm build | the web distribution builds and deploys |

## Flow matrix

Legend: **auto** = a failing test or job would catch it; **manual** = needs a
device, a browser or a person; **none** = nothing checks it.

| Flow | Android | macOS | Web |
| --- | --- | --- | --- |
| Import a PDF (file picker) | manual | manual (CI seeds the import path directly, not the picker) | manual |
| Open a document and page through it | manual | auto (screenshot job renders page 2) | manual |
| Zoom in and out | manual | manual | manual |
| Highlight a line by tapping | manual | manual | manual |
| Highlight by dragging across lines | manual | manual | manual |
| Comment, change colour, remove a highlight | manual | manual | manual |
| Highlight survives zoom and reopen | auto (geometry + Room round-trip) | auto | manual |
| Highlights on a rotated page land correctly | manual | auto | manual |
| Create, edit, delete a note; pin it to a page | manual | manual | manual |
| Export notes and highlights as markdown | auto (NotesExportTest) | auto | auto |
| Export the library as JSON | auto (LibraryExportTest) | auto | auto |
| Library search and collections | manual (collection rows round-trip in Room) | manual | manual |
| Sign in, sign out, session survives restart | manual | manual (session file permissions fixed in PW-048, untested) | manual |
| Sync up: local edit reaches the server | auto (transport + outbox) | auto | manual |
| Sync down: remote change reaches the device | auto (ChangeDownloader, CrossDeviceSyncTest) | auto | manual |
| A book whose file is still arriving opens by itself (says downloading, not missing) | auto (BookFileFetcherTest) | auto (same code) | manual |
| A failed book-file download offers Try again instead of a stuck spinner | auto (BookFileFetcherTest) | auto (same code) | manual |
| Hide the sidebar, reload, it stays hidden, and the edge handle brings it back | manual | manual | manual |
| Full-screen reading: toolbar hides with the sidebar, a page tap brings it back | n/a | manual | manual |
| Conflict: two edits at the same revision | auto | auto | manual |
| Delete a book propagates as a tombstone | auto (unit) | auto (unit) | manual |
| Delete a book also removes the cloud file | auto (BookFileCleanupTest + CloudDataServiceTest) | auto | auto (same shared code) |
| Offline queue drains after the network returns | auto (outbox tests) | auto | manual (verified once by the QA pass) |
| Delete all cloud data from Settings | none (UI) | none (UI) | none (UI) |
| Web reload keeps the library | n/a | n/a | manual (verified once) |
| macOS Gatekeeper open on an unsigned DMG | n/a | manual (README steps) | n/a |
| Large PDF stays responsive | manual | auto (300-page stress) | manual |

## Holes worth naming

1. **No UI-level automation on any platform.** There is no Compose UI test
   harness, so every gesture and every screen is verified by a person or a
   screenshot. The screenshot job proves the app launches and renders, nothing
   more.
2. **Storage cleanup is tested at the request level, not against a real bucket.**
   `CloudDataServiceTest` and `BookFileCleanupTest` pin the requests (six table
   deletes in order with the owner filter, one list call, one delete per file, a
   failed table stops before files, an unlistable folder fails instead of
   reporting success, and only a book tombstone deletes a file). Whether the real
   bucket accepts those deletes has only been exercised by hand.
3. **The web client has no automated browser test.** It builds and deploys; the
   only browser checks so far were manual QA passes.
4. **Sign-in against the real project** is manual. The auth tests use a fake
   server, and the CI test account exists but no job signs in with it.
5. **No soak or long-session test**: nothing runs the sync loop for hours.

## Manual pass checklist

For a release candidate, on each platform:

1. Import a real book (a PDF with text, and one with a rotated page).
2. Page forward and back, zoom to 300% and back to 100%.
3. Tap a line to highlight; long-press and drag across three lines.
4. Change the colour, add a comment, remove one highlight.
5. Create a note, pin it to a page, edit it, export the notebook.
6. Search the library, add a book to a collection, remove it.
7. Sign in on two devices; edit on one, wait for the sync loop, check the other.
8. Turn the network off, edit, turn it back on, confirm the edit lands.
9. Delete a book, then confirm the file is gone from storage.
10. Settings > Data > Delete my cloud data, then confirm the account is empty.
