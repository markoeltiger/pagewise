# Pagewise data export

Settings > Data > "Export library (JSON)" saves one file, `pagewise-library.json`.

## Format (version 1)

```
{
  "format": "pagewise-library-export",
  "version": 1,
  "exportedAt": "<ISO-8601 UTC>",
  "books":        [ { id, title, author, description, fileId, coverId, totalPages, readingStatus, createdAt, updatedAt } ],
  "collections":  [ { "collection": { id, name, createdAt, updatedAt }, "bookIds": [ ... ] } ],
  "notes":        [ { id, bookId, pageIndex, content, revision, createdAt, updatedAt } ],
  "annotations":  [ { id, bookId, pageIndex, type, selectedText, color, note, bounds, createdAt, updatedAt } ],
  "bookmarks":    [ { id, bookId, pageIndex, label, createdAt } ]
}
```

- `bounds` are page-normalized rectangles (0..1 of page width/height).
- `fileId` points at the original PDF: the SHA-256 of its bytes on web and synced
  devices, a local path on desktop/Android.

## Original documents

Pagewise never modifies, re-encodes or embeds your PDFs. The export holds only
metadata and your own content; the PDFs stay where you imported them (on web they
remain in the browser's storage and on the sync server, keyed by the hash above).
Per-book notes and highlights are also available as Markdown from the Notebook tab.
