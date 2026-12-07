-- Keep updated_at authoritative on the server so every edit moves the sync cursor (#52).
create or replace function public.touch_updated_at() returns trigger
language plpgsql as $$
begin
    new.updated_at := now();
    return new;
end;
$$;

do $$
declare t text;
begin
    foreach t in array array['books','collections','reading_progress','annotations','notes'] loop
        execute format('drop trigger if exists touch_updated_at on public.%I', t);
        execute format(
            'create trigger touch_updated_at before update on public.%I
             for each row execute function public.touch_updated_at()', t);
    end loop;
end $$;
