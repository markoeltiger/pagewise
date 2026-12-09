# Development

How to build, test and release Pagewise. Product and design docs live next to
this one: [PRD](PRD.md), [TDD](TDD.md), [roadmap](ROADMAP.md), [ADRs](adr/).

## Requirements

- JDK 17 (CI uses Temurin 17). Newer JDKs work for the JVM targets but the
  Android build targets Java 11 bytecode, so keep the toolchain at 17.
- Android SDK with the `compileSdk` from `gradle/libs.versions.toml`.
- No Node install: the `wasmJs` targets download their own Node for tests.

## Layout

| Module | Holds |
| --- | --- |
| `core` | Domain models, repository contracts, use cases, geometry, export. No Android, Compose, Supabase or renderer dependencies |
| `data` | Repository implementations over Room, mapping, outbox recording, storage reconciliation |
| `database` | Room entities, DAOs, database builder (Android and desktop) |
| `sync` | Auth, PostgREST transport, outbox upload, change download, conflict rules |
| `pdf` | `PdfEngine` contract plus the platform adapters (PDFBox on desktop, PdfRenderer + PDFBox text on Android, PDF.js on web) |
| `composeApp` | Compose UI, navigation, Koin wiring (`app/di`), platform entry points |

Wiring lives in `composeApp/src/commonMain/kotlin/com/pagewise/app/di/AppModule.kt`
plus one `actual platformModule` per target. `AppModuleTest` shows how to swap a
binding for a test double.

## Build and run

```
./gradlew :composeApp:assembleDebug                  # Android APK
./gradlew :composeApp:run                            # Desktop
./gradlew :composeApp:wasmJsBrowserDevelopmentRun    # Web (Wasm), dev server
./gradlew :composeApp:packageDistributionForCurrentOS # Desktop installer (DMG on macOS)
```

## Tests

```
./gradlew :core:allTests :sync:allTests :database:jvmTest :pdf:jvmTest :composeApp:desktopTest
```

- `core` and `sync` run on the JVM and on Node (wasmJs), so shared logic is
  checked on two runtimes.
- `database`, `pdf` and `composeApp` tests run on the JVM only: they touch Room,
  PDFBox or the Koin graph.
- PDF rendering itself is not asserted pixel by pixel. `PdfBoxEngineTest` checks
  that pages open, render to PNG and produce text spans inside the page, on a
  plain page and on a `/Rotate 90` page.
- Device behaviour (Android reader, macOS app, browser) is verified manually or
  by the QA pass recorded in the issues.

## Configuration

`SupabaseConfig.default()` in `sync/.../auth/SupabaseConfig.kt` holds the
compiled-in URL and publishable key. Only the publishable key belongs in a
client; the service key must never be committed or shipped.

- Desktop: set `PAGEWISE_SUPABASE_URL` and `PAGEWISE_SUPABASE_PUBLISHABLE_KEY`
  in the environment of the launched app.
- Android and web: the defaults are compiled in. A fork changes
  `SupabaseConfig.DEFAULT_*` and rebuilds. See [SELF-HOSTING.md](SELF-HOSTING.md).

## Database migrations

Migrations live in `backend/supabase/migrations` and apply in filename order:

| File | Contents |
| --- | --- |
| `0001_initial_schema.sql` | Tables and row-level security for every synced entity |
| `0002_storage.sql` | Private `books` bucket and owner-only storage policies |
| `0003_notes_page_index.sql` | Page index on notes |
| `0004_touch_updated_at.sql` | Trigger that keeps `updated_at` monotonic (optional; clients also send it) |

Add a migration as a new numbered file, make it idempotent (`if not exists`),
and describe it in the pull request. Never edit an applied migration.

## CI

`.github/workflows/build.yml` runs on every push to `main` and on pull requests:

| Job | What it proves |
| --- | --- |
| `build` | Tests, desktop compile, Android APK, web compile |
| `package-web` | Production Wasm distribution builds |
| `package-mac` | DMG packages, plus a non-blocking ad-hoc sign |
| `screenshot` | The web build boots headless and renders the shell |
| `pages` | The web build deploys to GitHub Pages |
| `nightly` | Rebuilds the `nightly` release (DMG, APK, web zip) from the same commit |

Do not rerun a job to get a fresh artifact: push an empty commit instead, so the
run keeps a single set of artifacts. The macOS runner can queue for 10-20
minutes; the Linux jobs finish in a few minutes.

## Release process

1. Green `main` is the release candidate. The `nightly` tag is rebuilt from it.
2. Version numbers: `versionName` in `composeApp/build.gradle.kts` (Android),
   `nativeDistributions.packageVersion` for the desktop installer (numeric only,
   jpackage rejects a leading zero on macOS), and the string in Settings > About.
3. Build the artifacts from that commit, write the release notes and the known
   issues list, and tag the release.
4. Signing: the macOS DMG is ad-hoc signed, not notarized (no paid Apple
   account), so Gatekeeper needs the right-click open described in the README.
   The Android APK is debug-signed; a store build needs a real keystore that is
   not in this repository.

v1.0 release steps are tracked in PW-050.
