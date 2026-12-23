-- P4: one-time invite codes redeemed by the Viewer.

create table public.invite_codes (
  id uuid primary key,
  owner_id uuid not null references auth.users(id) on delete cascade,
  code text not null unique check (code = upper(code) and length(code) between 8 and 32),
  created_at bigint not null,
  used_at bigint,
  used_by uuid references auth.users(id) on delete set null,
  revoked_at bigint
);

create index invite_codes_owner_pending_idx on public.invite_codes (owner_id, created_at desc)
  where used_at is null and revoked_at is null;

alter table public.invite_codes enable row level security;

create policy invite_codes_owner_all on public.invite_codes
  for all to authenticated
  using (owner_id = (select auth.uid()))
  with check (owner_id = (select auth.uid()));

revoke all on table public.invite_codes from anon, authenticated;
grant select, insert, update on table public.invite_codes to authenticated;

-- Redeem is the only cross-user operation. It runs as definer so the Viewer
-- can claim a code without direct read access to invite_codes or shares.
create or replace function public.redeem_invite(p_code text)
returns uuid
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_user uuid := auth.uid();
  v_now bigint := (extract(epoch from clock_timestamp()) * 1000)::bigint;
  v_code public.invite_codes%rowtype;
begin
  if v_user is null then
    raise exception 'Sign in required';
  end if;
  select * into v_code
  from public.invite_codes
  where code = upper(trim(coalesce(p_code, '')))
    and used_at is null
    and revoked_at is null
  for update;
  if not found then
    raise exception 'Invalid or used invite code';
  end if;
  if v_code.owner_id = v_user then
    raise exception 'Cannot accept your own invite code';
  end if;
  if exists (
    select 1 from public.shares
    where viewer_id = v_user
      and status = 'active'
      and revoked_at is null
      and owner_id <> v_code.owner_id
  ) then
    raise exception 'This account is already a Viewer for another Owner';
  end if;
  if exists (
    select 1 from public.shares
    where owner_id = v_code.owner_id
      and status = 'active'
      and revoked_at is null
      and viewer_id <> v_user
  ) then
    raise exception 'This Owner already has a Viewer';
  end if;
  insert into public.shares (id, owner_id, viewer_id, status, revoked_at, created_at, updated_at)
  values (gen_random_uuid(), v_code.owner_id, v_user, 'active', null, v_now, v_now)
  on conflict (owner_id, viewer_id) do update
    set status = 'active', revoked_at = null, updated_at = excluded.updated_at;
  update public.invite_codes
  set used_at = v_now, used_by = v_user
  where id = v_code.id;
  return v_code.owner_id;
end;
$$;

revoke all on function public.redeem_invite(text) from public, anon;
grant execute on function public.redeem_invite(text) to authenticated;

create or replace function public.create_invite(p_id uuid, p_code text, p_created_at bigint)
returns text
language plpgsql
security invoker
set search_path = public, pg_temp
as $$
declare
  v_user uuid := auth.uid();
  v_code text := upper(trim(coalesce(p_code, '')));
begin
  if v_user is null then
    raise exception 'Sign in required';
  end if;
  if exists (
    select 1 from public.shares
    where viewer_id = v_user and status = 'active' and revoked_at is null
  ) then
    raise exception 'A Viewer cannot create invite codes';
  end if;
  if exists (
    select 1 from public.shares
    where owner_id = v_user and status = 'active' and revoked_at is null
  ) then
    raise exception 'Revoke the current Viewer before inviting another';
  end if;
  update public.invite_codes
  set revoked_at = p_created_at
  where owner_id = v_user
    and used_at is null
    and revoked_at is null;
  insert into public.invite_codes (id, owner_id, code, created_at)
  values (p_id, v_user, v_code, p_created_at);
  return v_code;
end;
$$;

revoke all on function public.create_invite(uuid, text, bigint) from public, anon;
grant execute on function public.create_invite(uuid, text, bigint) to authenticated;

create or replace function public.revoke_share(p_share_id uuid, p_now bigint)
returns void
language plpgsql
security invoker
set search_path = public, pg_temp
as $$
declare
  v_count integer;
begin
  if auth.uid() is null then
    raise exception 'Sign in required';
  end if;
  update public.shares
  set status = 'revoked', revoked_at = p_now, updated_at = p_now
  where id = p_share_id
    and owner_id = auth.uid()
    and status = 'active';
  get diagnostics v_count = row_count;
  if v_count = 0 then
    raise exception 'Share not found';
  end if;
  update public.invite_codes
  set revoked_at = p_now
  where owner_id = auth.uid()
    and used_at is null
    and revoked_at is null;
end;
$$;

revoke all on function public.revoke_share(uuid, bigint) from public, anon;
grant execute on function public.revoke_share(uuid, bigint) to authenticated;
