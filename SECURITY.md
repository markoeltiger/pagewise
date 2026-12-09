# Security policy

Pagewise handles personal documents and notes. We take their privacy seriously.

## Reporting a vulnerability

Do not open a public issue for security problems. Use GitHub's private vulnerability
reporting ("Report a vulnerability" on the Security tab) or contact the maintainer
directly. We aim to acknowledge reports within 7 days.

## Scope notes

- All user-owned records are protected by Postgres Row Level Security; ownership is
  validated through the authenticated user ID, never client-supplied IDs.
- No service-role keys ever ship in client applications.
- Document storage buckets are private; access is authenticated.
- Self-hosting documentation covers secret management, backups and migrations
  (see backend/supabase/README.md).

See [docs/SECURITY-AUDIT.md](docs/SECURITY-AUDIT.md) for the release security audit, its findings and the residual risks.
