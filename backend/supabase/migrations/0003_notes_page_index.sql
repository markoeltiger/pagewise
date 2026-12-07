-- Notes can be pinned to a page (local schema has page_index; server lacked it).
alter table public.notes add column if not exists page_index integer;
