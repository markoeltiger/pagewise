# ADR-0005: repository-abstraction-for-platform-storage

Status: Accepted (2026-12-06)

## Context
Android and desktop persist with Room (KMP), while the browser needs IndexedDB; the PRD also requires account-level export and deletion, which demands a single data access point.

## Decision
The domain layer (core) defines repository interfaces; the data module implements them over Room on Android/JVM and an IndexedDB adapter on web. Implementations are injected with Koin and can be replaced in tests.

## Alternatives considered
Direct database access from presentation: faster to write, untestable and unportable. SQLDelight for web via sql.js: viable alternative if the IndexedDB adapter proves fragile; revisit during PW-013.

## Consequences
Domain code has zero platform imports. Web persistence is the highest-risk adapter and gets its own tests (TDD section 14).
