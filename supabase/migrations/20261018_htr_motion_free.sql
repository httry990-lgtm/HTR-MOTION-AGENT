-- HTR AI MOTION: fail-closed quotas, private upload bucket.
-- Deploy only to a Supabase FREE project and connect only a Gemini FREE-TIER project.
-- A global lifetime cap prevents continuing indefinitely without the owner's review.

create table if not exists public.htr_motion_usage (
  id bigint generated always as identity primary key,
  user_id uuid not null references auth.users(id) on delete cascade,
  created_at timestamptz not null default now()
);
create index if not exists htr_motion_usage_user_time
  on public.htr_motion_usage(user_id, created_at desc);
create index if not exists htr_motion_usage_time
  on public.htr_motion_usage(created_at);

alter table public.htr_motion_usage enable row level security;
revoke all on public.htr_motion_usage from anon, authenticated;

-- Serialize globally: no race can bypass the shared 100-request lifetime ceiling.
create or replace function public.htr_motion_take_free_slot(p_user_id uuid)
returns boolean
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_now timestamptz := clock_timestamp();
begin
  if p_user_id is null or not exists
      (select 1 from auth.users where id = p_user_id) then
    return false;
  end if;

  perform pg_advisory_xact_lock(284742910);

  if (select count(*) from public.htr_motion_usage) >= 100 then
    return false;
  end if;
  if (select count(*) from public.htr_motion_usage
      where user_id = p_user_id and created_at > v_now - interval '24 hours') >= 10 then
    return false;
  end if;
  if (select count(*) from public.htr_motion_usage
      where user_id = p_user_id and created_at > v_now - interval '1 minute') >= 2 then
    return false;
  end if;

  insert into public.htr_motion_usage(user_id) values (p_user_id);
  return true;
end;
$$;

revoke all on function public.htr_motion_take_free_slot(uuid) from public, anon, authenticated;
grant execute on function public.htr_motion_take_free_slot(uuid) to service_role;

-- The bucket is private. Standard small uploads are preferred for the MVP.
insert into storage.buckets(id, name, public, file_size_limit, allowed_mime_types)
values (
  'htr-references', 'htr-references', false, 6291456,
  array['image/png','image/jpeg','image/webp','video/mp4','audio/mpeg','audio/wav']
)
on conflict (id) do nothing;

-- Object paths must be <logged-in-uid>/<filename> and can only be read by that user.
create policy "HTR user uploads references"
on storage.objects for insert to authenticated
with check (
  bucket_id = 'htr-references' and
  (storage.foldername(name))[1] = (select auth.uid()::text)
);

create policy "HTR user reads references"
on storage.objects for select to authenticated
using (
  bucket_id = 'htr-references' and
  (storage.foldername(name))[1] = (select auth.uid()::text)
);

create policy "HTR user deletes references"
on storage.objects for delete to authenticated
using (
  bucket_id = 'htr-references' and
  (storage.foldername(name))[1] = (select auth.uid()::text)
);
