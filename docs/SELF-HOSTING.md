# Self-hosting Pagewise

Pagewise is a client app plus a small Supabase backend: tables with row-level
security for the synced library, and a private storage bucket for the PDFs.
There is no application server to run.

What you need:

1. A Supabase project (hosted, or self-hosted Supabase).
2. A static host for the web build, if you want the browser client.
3. Your own builds of the Android app and the desktop app.

## 1. Create the project

Create the project and note two values from its API settings:

- the project URL, e.g. `https://<ref>.supabase.co`
- the **publishable** (anon) key

The service role key is for administration only. It must never be put in a
client, a repository or a build.

## 2. Apply the migrations

Run the files in `backend/supabase/migrations` in filename order, either in the
SQL editor or with the Supabase CLI:

```
supabase link --project-ref <ref>
supabase db push
```

`0001` creates the tables and the row-level security policies: every row is
scoped to `owner_id = auth.uid()`, so a client can only ever read and write its
own data. `0003` and `0004` are small follow-ups (an index, and a trigger that
keeps `updated_at` monotonic). Skipping `0004` is safe; clients also send
`updated_at` on every write.

## 3. Storage

`0002_storage.sql` creates a private bucket named `books` and policies that let
each user touch only objects under their own prefix. Files are stored as
`books/<owner_id>/<book_id>.pdf`.

Check in the dashboard that the bucket exists and is **not** public. If you
created the bucket by hand, re-run `0002` or copy its policies; without them the
bucket is unusable from the client, or worse, readable by anyone.

## 4. Point the clients at your project

- Desktop: set `PAGEWISE_SUPABASE_URL` and `PAGEWISE_SUPABASE_PUBLISHABLE_KEY`
  in the environment before launching the app.
- Android and web: the URL and key are compiled in. Change
  `SupabaseConfig.DEFAULT_URL` and `DEFAULT_PUBLISHABLE_KEY` in
  `sync/src/commonMain/kotlin/com/pagewise/sync/auth/SupabaseConfig.kt` and
  rebuild. Keep your fork's values out of pull requests to upstream.

## 5. Serve the web build

```
./gradlew :composeApp:wasmJsBrowserDistribution
```

The output is in `composeApp/build/dist/wasmJs/productionExecutable/`: static
files, no server-side rendering. Serve them with any static host.

`deploy/docker-compose.yml` and `deploy/nginx.conf` do that with nginx, mounting
the built directory read-only and setting the `application/wasm` MIME type (some
nginx versions still ship without it, and the browser refuses to start the app
without it):

```
./gradlew :composeApp:wasmJsBrowserDistribution
docker compose -f deploy/docker-compose.yml up
# http://localhost:8080
```

These two files have not been run end to end in CI; treat them as a starting
point and check the browser console on first load.

The web client needs a WasmGC browser: Chrome/Edge 119+, Firefox 120+, Safari
18.2+.

## 6. Backup and restore

Two things hold your data:

- **Postgres**: `pg_dump` from the database settings, or
  `supabase db dump -f backup.sql`. Schedule it; a daily dump covers the
  library, annotations, notes and the sync outbox state.
- **Storage objects**: the PDFs under the `books` bucket. Copy them with the
  storage API or from the S3-compatible endpoint if your project exposes one.
  A database dump alone does not restore the files.

Restore order: database first, then the storage objects, then let clients sign
in. A restored row whose file is missing shows the book but cannot open it;
deleting that book in the app cleans up the row and the (absent) file.

## 7. Deletion and retention

- Deleting a book removes it locally, propagates the delete through the sync
  outbox, and removes the cloud file (PW-042).
- Settings > Data > "Delete my cloud data" removes the signed-in user's rows and
  storage files. See [DATA-DELETION.md](DATA-DELETION.md).
- Deleting the auth account itself is not automated yet; use the Supabase
  dashboard, which is the safe place for it.

## 8. Hardening

- Keep row-level security on. Every table and the bucket depend on it.
- Never ship the service role key.
- If the instance is only for you, disable public sign-ups in the auth settings.
- Put the web build behind HTTPS; the browser needs a secure context for the
  storage APIs it uses.

## If you host the web client on your own Supabase domain

The packaged `index.html` carries a Content-Security-Policy that lets the page talk
only to its own origin and to `*.supabase.co`. A self-hosted Supabase on a custom
domain needs that domain added to `connect-src` and `img-src` in
`composeApp/src/wasmJsMain/resources/index.html`, or sign-in and cover images will
be blocked. `scripts/check-web-build.py` only enforces that the policy exists and
that no inline script came back; it does not know your domain.
