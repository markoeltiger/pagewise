# ADR-0001: kotlin-multiplatform-and-compose-multiplatform

Status: Accepted (2026-12-06)

## Context
Pagewise targets Android, macOS and Web with one coherent reading experience, and the PRD requires platform-independent domain logic and shared UI where appropriate.

## Decision
Use Kotlin Multiplatform for shared domain, data, sync and presentation logic, and Compose Multiplatform for shared UI across Android, desktop (JVM, macOS first) and web (Wasm).

## Alternatives considered
Separate native apps (SwiftUI + Android Compose + web app): maximum platform fidelity, but triples the domain and sync code. Flutter: mature cross-platform UI, but weaker PDF/web-Wasm story and a new language for the team. React Native: poor fit for a document-centric, offline-first workspace.

## Consequences
One Kotlin domain model and synchronization protocol serves all clients (the TDD definition of technical success). Platform-specific work remains for PDF rendering, storage and pickers. Compose Wasm is the least mature target, so PW-011 is a mandatory validation gate before public commitments.
