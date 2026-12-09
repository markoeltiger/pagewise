-- Hardening from the release security audit (PW-048). Optional like 0004: the
-- app works without it, but applying it closes two gaps.

-- 1. A collection could reference a book the user does not own. The original
--    policy checked the collection's owner but not the book's, so a client could
--    insert a dangling reference to someone else's book id. Nothing was readable
--    across users (the books policy still applies), but the reference should not
--    be allowed at all.
drop policy if exists "collection_books via owner" on public.collection_books;
create policy "collection_books via owner" on public.collection_books
    using (
        exists (select 1 from public.collections c
                where c.id = collection_id and c.owner_id = auth.uid())
        and exists (select 1 from public.books b
                where b.id = book_id and b.owner_id = auth.uid())
    )
    with check (
        exists (select 1 from public.collections c
                where c.id = collection_id and c.owner_id = auth.uid())
        and exists (select 1 from public.books b
                where b.id = book_id and b.owner_id = auth.uid())
    );

-- 2. The bucket accepted any file type at any size, so a signed-in user could
--    use it as general-purpose storage. The client only ever stores PDFs; cap it.
update storage.buckets
set file_size_limit = 209715200, -- 200 MB
    allowed_mime_types = array['application/pdf']
where id = 'books';
