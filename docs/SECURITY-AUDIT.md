# Release security audit (PW-048)

Scope: the code in this repository as of `fe58d09` and the schema in
`backend/supabase/migrations`. What the deployed Supabase project's own settings
look like is not covered here; that needs dashboard access.

## Method

- Read every migration: table definitions, `enable row level security`, each
  policy, the storage bucket and its four policies, and the trigger function.
- Searched the working tree and the full git history for key material:
  `sb_secret`, `service_role`, `SUPABASE_SERVICE`, and JWT prefixes.
- Read the session storage on all three platforms and every place a token can
  reach (transport headers, error strings, logs).
- Checked for plaintext endpoints (`http://`) in client and backend code.
- Read the sync transport for anything that could echo an `Authorization`
  header into an error message or a stored row.

## Findings

| # | Finding | Severity | Status |
| --- | --- | --- | --- |
| 1 | Desktop session file (`~/.pagewise/session.json`) was written with default permissions, so another local user could read the refresh token | Medium | Fixed in `fe58d09`: directory `rwx------`, file created `rw-------` before any token is written |
| 2 | `collection_books` policy checked the collection's owner but not the book's, so a client could reference another user's book id | Low | Migration `0005_audit_hardening.sql` requires ownership of both sides. Needs applying |
| 3 | The `books` bucket accepted any MIME type at any size, so a signed-in user could use it as general storage | Low | Migration `0005_audit_hardening.sql` caps it at 200 MB and `application/pdf`. Needs applying |
| 4 | The web client loaded PDF.js from a public CDN, and its session lives in `localStorage` | Medium | Fixed: PDF.js 3.11.174 is vendored into the web resources and the worker is served from the same origin, so no third-party script runs |
| 5 | Web session in `localStorage` is readable by any script on the origin | Medium | Accepted for beta; inherent to a browser client without a backend-for-frontend. Depends on 4 being fixed |

## What is in good shape

- Row-level security is enabled on all nine tables, and every policy scopes rows
  to `auth.uid()` through `owner_id` (or `id` for profiles) with a matching
  `with check`. PostgREST connects as `authenticated`/`anon`, not as the table
  owner, so the policies actually apply.
- The storage bucket is private, and all four policies scope objects to
  `books/<auth.uid()>/...` through `storage.foldername`.
- No secret is in the repository or its history. The only key in the client is
  the publishable key, which is safe to ship because RLS is enforced. The
  service role key appears nowhere.
- No plaintext endpoint: every Supabase URL is HTTPS.
- Nothing logs a token. The sync layer has no logging at all, and error strings
  carry an HTTP status and a truncated response body, never the request headers.
- Android keeps the session in the app's private `filesDir`, which is
  sandboxed by the OS.
- The account-deletion path deletes rows and storage objects under the user's
  own identity, so it cannot touch another user's data.

## Residual risks

1. **Content-Security-Policy is a meta tag, not a header.** GitHub Pages cannot
   set response headers, so `index.html` carries the policy in a meta tag: no
   third-party script, no inline script, `'wasm-unsafe-eval'` for the Kotlin/Wasm
   app, `'unsafe-inline'` for styles only (Compose writes inline style
   attributes), and network access limited to the app's own origin, the user's
   Supabase project (`*.supabase.co`) and `fonts.gstatic.com`, where Skia fetches
   a Noto fallback font for glyphs the bundled fonts miss. That last one is the
   web client's only third-party request: it sends Google the set of missing
   code points, never document content. Vendoring that font locally would remove
   it. `scripts/check-web-build.py` fails the web job if the
   packaged page loses the policy or gains an inline script. A meta-tag policy
   cannot cover `frame-ancestors`, and a self-hosted build on a custom Supabase
   domain has to extend `connect-src`/`img-src` (see `docs/SELF-HOSTING.md`).
2. **`localStorage` session** (finding 5). XSS on the origin means token theft.
   The CSP narrows that surface but does not remove it.
3. **JWT lifetime and revocation**: the client refreshes tokens and keeps the
   session until sign-out. Signing out deletes the local session; it does not
   revoke the refresh token server-side, because that needs an admin call.
4. **Dependency vulnerabilities**: `.github/dependabot.yml` now asks GitHub for
   weekly Gradle and Actions updates plus its security alerts, but nothing fails
   a build on a known-vulnerable version. Versions stay pinned in
   `gradle/libs.versions.toml`; an OSV scan in CI is the next step.
5. **No certificate pinning** on mobile, and the desktop app does not verify
   binary integrity beyond Gatekeeper's ad-hoc signature.
6. **Project settings** are outside this repository: leaked-password protection,
   sign-up rate limits, JWT expiry, and whether public sign-ups are enabled at
   all.

## Needs a person

- Apply `0005_audit_hardening.sql` to the live project.
- Turn on HSTS/security headers at the host if the beta moves off GitHub Pages
  (a static host with headers beats a meta tag).
- Turn on leaked-password protection and a sign-up limit in Supabase, and decide
  whether the beta is invitation-only.
- Triage the first Dependabot pull requests and decide whether an OSV scan
  should fail the build.
