# Pagewise backend (Supabase)

Supabase provides Auth, PostgreSQL, Object Storage and Row Level Security (ADR-0003).

## Layout

- `migrations/` — SQL migrations, applied in filename order. `0001_initial_schema.sql`
  creates all user tables with indexes, foreign keys, tombstones and RLS policies.

## Documents storage

Private bucket `documents`, one object per imported PDF:

```
documents/{user_id}/{book_id}/original.pdf
```

Requirements (TDD section 11): authenticated uploads, signed downloads, file size
limits, MIME validation, hash verification and resumable transfers for large files.
Content hashes detect duplicates within a user's library.

## Local development

1. Install the Supabase CLI.
2. `supabase init` in this directory, then `supabase start`.
3. Apply migrations with `supabase db push` (or `supabase migration up`).

## Secrets, backups, migrations

- Never put service-role keys in client applications; they belong in server-side
  environment variables only.
- Back up the Postgres database (Supabase scheduled backups or `pg_dump`) and the
  storage bucket contents.
- Migrations are the only way the schema changes; every change is a new numbered file.
