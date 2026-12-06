# Contributing to Pagewise

Thanks for your interest. Pagewise is early-stage; the roadmap and issue backlog live in
[docs/ROADMAP.md](docs/ROADMAP.md) and in GitHub issues (look for `good first issue`).

## Ground rules

- One independently testable change per pull request.
- The domain layer (`core`) must not depend on Android, Compose, Supabase or PDF renderer
  implementations.
- Every user write goes through the sync outbox. Never bypass it.
- Annotations use normalized page-space coordinates, never screen coordinates.
- Add or update tests with your change; see TDD section 14 for the testing strategy.
- Significant decisions are recorded as ADRs in `docs/adr/`.

## Development setup

1. Install JDK 17+ and the Android SDK.
2. `./gradlew build` to compile all targets and run common tests.
3. Run targets: `:composeApp:assembleDebug` (Android), `:composeApp:run` (desktop),
   `:composeApp:wasmJsBrowserDevelopmentRun` (web).

By contributing you agree your contributions are licensed under AGPL-3.0.
