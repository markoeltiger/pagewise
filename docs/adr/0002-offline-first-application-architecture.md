# ADR-0002: offline-first-application-architecture

Status: Accepted (2026-12-06)

## Context
The PRD states offline functionality is fundamental and synchronization must never silently destroy user work. Readers annotate on planes, in libraries and on flaky connections.

## Decision
All reads and writes go to the local database first. Remote synchronization is an asynchronous, resumable process over a local outbox of operations with idempotency keys, tombstones for deletions and a server cursor for downloads.

## Alternatives considered
Online-first with local cache: simpler, but violates the offline principle and risks data loss. CRDTs everywhere: powerful but heavy for v1; chosen conflict policies are explicit and per-entity instead.

## Consequences
UI is always immediate. Sync complexity (outbox, retry, conflict policies) is isolated in the sync module. Every user write must record an outbox operation, which is a discipline cost on all features.
