# Web (Compose Wasm) notes

Validated in headless Chrome (CI-built `pagewise-web` artifact, served statically).

- **Launch + navigation:** Compose Multiplatform wasmJs renders the full app shell (rail, library, reader). Needs a WasmGC browser (Chrome/Edge 119+, Firefox 120+, Safari 18.2+).
- **Persistence (PW-013):** entities are JSON strings in IndexedDB object stores (`books`, `progress`, `annotations`, `notes`, `bookmarks`, `collections`, `links`, `files`) through `pagewise-idb.js`. Verified: import, reload, library still lists the book.
- **Import (PW-014):** browser file picker, SHA-256 hash, PDF bytes in the `files` store keyed by hash, duplicate hash reuses the existing book.
- **PDF.js (PW-021):** PDF.js 3.11.174, vendored into `composeApp/src/wasmJsMain/resources` (`pdf.min.js` + `pdf.worker.min.js`) and bridged by `pagewise-pdf.js`. Nothing is fetched from a CDN at runtime (PW-048); see THIRD-PARTY-NOTICES.md for its license. Pages render to a canvas, go out as PNG, and decode with Skia. Text layer lines and outline come from PDF.js. Documents are destroyed on reader close. Verified: cover thumbnail and reader page render.
- **Interop:** Kotlin 2.5 has no `@JsFun`; use plain `external fun` over `window.*` globals. JS strings come back as `JsString`, so `as? String` always fails; cast to `JsString` then `toString()`.
- **Limits:** IndexedDB flows are single-tab; browser back is not hooked; no Content-Security-Policy header yet (GitHub Pages cannot set headers, so it would need a meta tag).
