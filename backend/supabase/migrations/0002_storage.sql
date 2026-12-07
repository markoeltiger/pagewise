-- Private storage for book files (PW-035). One bucket; every object lives
-- under books/<owner_id>/<book_id>.pdf and storage RLS restricts each
-- object to its owner, mirroring the table policies in 0001.

insert into storage.buckets (id, name, public)
values ('books', 'books', false)
on conflict (id) do nothing;

create policy "books storage read own" on storage.objects
    for select using (
        bucket_id = 'books' and auth.uid()::text = (storage.foldername(name))[1]
    );
create policy "books storage write own" on storage.objects
    for insert with check (
        bucket_id = 'books' and auth.uid()::text = (storage.foldername(name))[1]
    );
create policy "books storage update own" on storage.objects
    for update using (
        bucket_id = 'books' and auth.uid()::text = (storage.foldername(name))[1]
    );
create policy "books storage delete own" on storage.objects
    for delete using (
        bucket_id = 'books' and auth.uid()::text = (storage.foldername(name))[1]
    );
