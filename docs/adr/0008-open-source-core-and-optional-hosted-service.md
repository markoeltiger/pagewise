# ADR-0008: open-source-core-and-optional-hosted-service

Status: Accepted (2026-12-06)

## Context
The project needs a sustainable path without betraying the open-source promise: the application must remain independently useful without a Pagewise Cloud subscription.

## Decision
The core application (library, reader, annotations, sync engine, self-hosting) is fully open source under AGPL-3.0. An optional hosted sync service may be offered later as a convenience, never as a gate on core functionality.

## Alternatives considered
Open core with proprietary features: rejected, it conflicts with PRD principle 6. Donation-only: unsustainable for a sync service with real storage costs.

## Consequences
Trust with users is preserved; self-hosting instructions (PW-045) are a first-class deliverable. Any hosted service must be architected so the open-source sync engine works against any Supabase-compatible backend.
