# ADR-0006: synchronization-and-conflict-resolution

Status: Accepted (2026-12-06)

## Context
The PRD requires that offline changes are preserved, duplicates never create duplicate records, deletions propagate and conflicts never silently destroy user-authored notes.

## Decision
Offline-first sync with a local outbox (unique operation IDs), resumable upload/download, a stored server cursor, tombstones, exponential backoff with bounded retries and a visible sync status. Conflict policies are per entity: reading progress keeps per-device positions with a separately computed latest position; highlights and collection membership merge; notes use revision-based optimistic concurrency with explicit resolution; metadata uses version checks.

## Alternatives considered
Last-write-wins: simple, but can silently destroy notes, which the PRD forbids. Full CRDTs: deferred until real conflict data justifies them.

## Consequences
Sync failures are visible and recoverable by design. Per-device progress records mean more storage and a merge step for 'continue reading'. The protocol is validated by the integration tests in TDD section 14.
