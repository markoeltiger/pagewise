# Pagewise

An open-source, cross-platform reading and knowledge workspace built with Kotlin Multiplatform.
Read, annotate, organize and synchronize your books across devices.

**Product promise:** never lose your place, your highlights or your thoughts again.

Status: early development (M0/M1). Not usable yet.

## Platforms

- Android (primary mobile app)
- macOS via Compose Desktop (JVM)
- Web via Compose Multiplatform (Wasm)
- Windows and Linux planned later

## Documentation

- [Product Requirements Document](docs/PRD.md)
- [Technical Design Document](docs/TDD.md)
- [Roadmap and issue backlog](docs/ROADMAP.md)
- [Development: build, test, release](docs/DEVELOPMENT.md)
- [Self-hosting](docs/SELF-HOSTING.md)
- [Annotation geometry](docs/ANNOTATION-GEOMETRY.md)
- [Accessibility](docs/ACCESSIBILITY.md)
- [Performance and stability](docs/PERFORMANCE.md)
- [Release security audit](docs/SECURITY-AUDIT.md)
- [Cross-platform regression suite](docs/REGRESSION.md)
- [Library export format](docs/EXPORT.md)
- [Data deletion and retention](docs/DATA-DELETION.md)
- [Web client notes](docs/WEB.md)
- [Architecture Decision Records](docs/adr/)

## Project structure

| Module | Purpose |
|---|---|
| `composeApp` | Shared Compose UI and platform entry points (Android, desktop, Wasm web) |
| `core` | Domain models, repository contracts, use cases. No platform or framework dependencies |
| `data` | Repository implementations, remote data sources, DTO mapping |
| `database` | Local persistence: Room (Android/desktop), IndexedDB adapter (web) |
| `sync` | Offline-first synchronization: outbox, upload/download, conflict handling |
| `pdf` | PdfEngine abstraction and platform adapters (PdfRenderer, PDFBox/PDFKit, PDF.js) |
| `backend/supabase` | Database migrations and Row Level Security policies |

## Building

Requires JDK 17+ and the Android SDK.

```
./gradlew build                          # all targets and common tests
./gradlew :composeApp:assembleDebug      # Android
./gradlew :composeApp:run                # Desktop
./gradlew :composeApp:wasmJsBrowserDevelopmentRun   # Web (Wasm)
```

Dependency versions are centralized in `gradle/libs.versions.toml`. Versions were pinned
from public release pages on 2026-12-06; PW-006 includes verifying the full set on the
first real build, and PW-011 is the Compose Wasm browser validation gate.

## License

[AGPL-3.0](LICENSE). The core application will always remain open source and
independently useful without a hosted subscription.


## Opening the Mac build (unsigned)

The nightly DMG is ad-hoc signed, not notarized (no paid Apple developer account), so macOS Gatekeeper warns that it cannot verify the app. To open it:

1. Drag Pagewise into Applications.
2. Try to open it once, then go to System Settings > Privacy & Security and click **Open Anyway**.
3. Or run `xattr -cr /Applications/Pagewise.app` in Terminal and open it again.
