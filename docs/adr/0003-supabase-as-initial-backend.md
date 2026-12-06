# ADR-0003: supabase-as-initial-backend

Status: Accepted (2026-12-06)

## Context
Pagewise needs auth, PostgreSQL, object storage for PDFs and row-level security, and the project is open source with self-hosting as a stated commitment.

## Decision
Use Supabase (PostgreSQL, Auth, Storage, RLS) as the initial backend. All user-owned records are protected by RLS and ownership is validated through the authenticated user ID, never client-supplied owner IDs. The client talks to Supabase behind repository interfaces so a different backend remains possible.

## Alternatives considered
Firebase: less portable, weaker self-hosting story. Custom server: full control but high build and maintenance cost for a solo-maintained open-source project. PocketBase: simple, but a smaller ecosystem.

## Consequences
Fast path to auth, storage and RLS. Supabase is Postgres, so self-hosting documentation (migrations, backups, secrets) is part of the deliverable (PW-045). No service-role keys in client applications.
