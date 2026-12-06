-- Pagewise initial schema (TDD section 9).
-- Ownership is always validated through auth.uid(); client-supplied owner IDs are
-- never trusted (ADR-0003). All user tables have RLS enabled below.

create table public.profiles (
    id uuid primary key references auth.users (id) on delete cascade,
    display_name text,
    created_at timestamptz not null default now()
);

create table public.books (
    id uuid primary key default gen_random_uuid(),
    owner_id uuid not null references auth.users (id) on delete cascade,
    title text not null,
    author text,
    description text,
    file_path text not null,
    file_hash text,
    total_pages integer,
    reading_status text not null default 'UNREAD'
        check (reading_status in ('UNREAD', 'READING', 'FINISHED', 'ARCHIVED')),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    deleted_at timestamptz -- tombstone for sync
);
create index books_owner_idx on public.books (owner_id) where deleted_at is null;

create table public.collections (
    id uuid primary key default gen_random_uuid(),
    owner_id uuid not null references auth.users (id) on delete cascade,
    name text not null,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);
create index collections_owner_idx on public.collections (owner_id);

create table public.collection_books (
    collection_id uuid not null references public.collections (id) on delete cascade,
    book_id uuid not null references public.books (id) on delete cascade,
    created_at timestamptz not null default now(),
    primary key (collection_id, book_id)
);

-- Per-device progress records; the "latest position" is computed across devices,
-- never blindly overwritten by a stale session (ADR-0006).
create table public.reading_progress (
    id uuid primary key default gen_random_uuid(),
    owner_id uuid not null references auth.users (id) on delete cascade,
    book_id uuid not null references public.books (id) on delete cascade,
    device_id uuid not null,
    page_index integer not null,
    scroll_offset real not null default 0,
    zoom_scale real not null default 1,
    updated_at timestamptz not null default now(),
    unique (book_id, device_id)
);
create index reading_progress_owner_idx on public.reading_progress (owner_id);

create table public.annotations (
    id uuid primary key default gen_random_uuid(),
    owner_id uuid not null references auth.users (id) on delete cascade,
    book_id uuid not null references public.books (id) on delete cascade,
    page_index integer not null,
    type text not null check (type in ('HIGHLIGHT', 'UNDERLINE', 'BOOKMARK')),
    selected_text text,
    color text not null,
    note text,
    bounds jsonb not null default '[]', -- normalized page-space PageRect list
    revision bigint not null default 1,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    deleted_at timestamptz
);
create index annotations_book_idx on public.annotations (book_id) where deleted_at is null;
create index annotations_owner_idx on public.annotations (owner_id);

create table public.notes (
    id uuid primary key default gen_random_uuid(),
    owner_id uuid not null references auth.users (id) on delete cascade,
    book_id uuid not null references public.books (id) on delete cascade,
    content text not null,
    revision bigint not null default 1, -- optimistic concurrency; never silently discard
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    deleted_at timestamptz
);
create index notes_book_idx on public.notes (book_id) where deleted_at is null;

create table public.bookmarks (
    id uuid primary key default gen_random_uuid(),
    owner_id uuid not null references auth.users (id) on delete cascade,
    book_id uuid not null references public.books (id) on delete cascade,
    page_index integer not null,
    label text,
    created_at timestamptz not null default now()
);

create table public.sync_devices (
    id uuid primary key default gen_random_uuid(),
    owner_id uuid not null references auth.users (id) on delete cascade,
    last_seen_at timestamptz not null default now(),
    client_platform text not null
);

-- Row Level Security: every user-owned row is visible and writable only by its owner.
alter table public.profiles enable row level security;
alter table public.books enable row level security;
alter table public.collections enable row level security;
alter table public.collection_books enable row level security;
alter table public.reading_progress enable row level security;
alter table public.annotations enable row level security;
alter table public.notes enable row level security;
alter table public.bookmarks enable row level security;
alter table public.sync_devices enable row level security;

create policy "profiles own row" on public.profiles
    using (auth.uid() = id) with check (auth.uid() = id);
create policy "books own rows" on public.books
    using (auth.uid() = owner_id) with check (auth.uid() = owner_id);
create policy "collections own rows" on public.collections
    using (auth.uid() = owner_id) with check (auth.uid() = owner_id);
create policy "collection_books via owner" on public.collection_books
    using (exists (select 1 from public.collections c
                   where c.id = collection_id and c.owner_id = auth.uid()));
create policy "reading_progress own rows" on public.reading_progress
    using (auth.uid() = owner_id) with check (auth.uid() = owner_id);
create policy "annotations own rows" on public.annotations
    using (auth.uid() = owner_id) with check (auth.uid() = owner_id);
create policy "notes own rows" on public.notes
    using (auth.uid() = owner_id) with check (auth.uid() = owner_id);
    create policy "bookmarks own rows" on public.bookmarks
    using (auth.uid() = owner_id) with check (auth.uid() = owner_id);
create policy "sync_devices own rows" on public.sync_devices
    using (auth.uid() = owner_id) with check (auth.uid() = owner_id);
