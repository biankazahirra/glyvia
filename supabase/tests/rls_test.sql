-- RLS tests for owner, active viewer, revoked viewer and stranger.
-- Requires Postgres with the Supabase auth schema and roles (local Supabase or test bootstrap).

begin;

create temp sequence tap_num;

create function pg_temp.ok(cond boolean, descr text) returns text
language plpgsql security definer as $$
begin
  if cond is distinct from true then
    raise exception 'not ok - %', descr;
  end if;
  return 'ok ' || nextval('pg_temp.tap_num') || ' - ' || descr;
end $$;

create function pg_temp.affected(stmt text) returns integer
language plpgsql as $$
declare
  n integer;
begin
  execute stmt;
  get diagnostics n = row_count;
  return n;
end $$;

create function pg_temp.expect_error(stmt text, descr text) returns text
language plpgsql as $$
begin
  begin
    execute stmt;
  exception when others then
    return pg_temp.ok(true, descr);
  end;
  raise exception 'not ok - expected error: %', descr;
end $$;

select '1..98';

insert into auth.users (id, email) values
  ('00000000-0000-0000-0000-000000000001', 'owner@test.local'),
  ('00000000-0000-0000-0000-000000000002', 'viewer@test.local'),
  ('00000000-0000-0000-0000-000000000003', 'revoked@test.local'),
  ('00000000-0000-0000-0000-000000000004', 'stranger@test.local'),
  ('00000000-0000-0000-0000-000000000005', 'other@test.local'),
  ('00000000-0000-0000-0000-000000000006', 'owner6@test.local');

insert into public.pens (id, owner_id, created_at, updated_at, name, kind, step, active)
values
  (
    '30000000-0000-0000-0000-000000000001',
    '00000000-0000-0000-0000-000000000001',
    1, 1, 'Levemir', 'basal', 1, true
  ),
  (
    '30000000-0000-0000-0000-000000000002',
    '00000000-0000-0000-0000-000000000005',
    1, 1, 'Other', 'basal', 1, true
  );

insert into public.meter_readings (
  id, owner_id, created_at, updated_at, meter_serial, sequence_number, meter_time,
  timezone, mg_dl, status, sample_type, raw_bytes
) values (
  '10000000-0000-0000-0000-000000000001',
  '00000000-0000-0000-0000-000000000001',
  1, 1, 'SN1', 1, 1000, 'UTC', 120, 'ok', 0, 'AB'
);

insert into public.manual_readings (
  id, owner_id, created_at, updated_at, measured_at, mg_dl
) values (
  '20000000-0000-0000-0000-000000000001',
  '00000000-0000-0000-0000-000000000001',
  1, 1, 1100, 115
);

insert into public.insulin_doses (
  id, owner_id, created_at, updated_at, pen_id, units, purpose, taken_at
) values (
  '40000000-0000-0000-0000-000000000001',
  '00000000-0000-0000-0000-000000000001',
  1, 1, '30000000-0000-0000-0000-000000000001', 4, 'basal', 1200
);

insert into public.events (id, owner_id, created_at, updated_at, type, value, unit, occurred_at, shared)
values
  ('50000000-0000-0000-0000-000000000001', '00000000-0000-0000-0000-000000000001', 1, 1, 'carbs', 15, 'g', 1300, false),
  ('50000000-0000-0000-0000-000000000002', '00000000-0000-0000-0000-000000000001', 1, 1, 'note', null, null, 1400, false),
  ('50000000-0000-0000-0000-000000000003', '00000000-0000-0000-0000-000000000001', 1, 1, 'note', null, null, 1500, true);

insert into public.targets (id, owner_id, created_at, updated_at, time_from, time_to, low, high)
values (
  '60000000-0000-0000-0000-000000000001',
  '00000000-0000-0000-0000-000000000001',
  1, 1, 0, 1440, 80, 180
);

insert into public.shares (id, owner_id, viewer_id, status, revoked_at, created_at, updated_at)
values
  ('70000000-0000-0000-0000-000000000001', '00000000-0000-0000-0000-000000000001',
   '00000000-0000-0000-0000-000000000002', 'active', null, 1, 1),
  ('70000000-0000-0000-0000-000000000002', '00000000-0000-0000-0000-000000000001',
   '00000000-0000-0000-0000-000000000003', 'revoked', 2000, 1, 1);

insert into public.device_tokens (id, user_id, fcm_token, created_at, updated_at)
values (
  '80000000-0000-0000-0000-000000000001',
  '00000000-0000-0000-0000-000000000001',
  'device-token-1', 1, 1
);

insert into public.alert_settings (owner_id, created_at, updated_at, very_high)
values ('00000000-0000-0000-0000-000000000001', 1, 1, 250);

insert into public.invite_codes (id, owner_id, code, created_at)
values
  ('90000000-0000-0000-0000-000000000001', '00000000-0000-0000-0000-000000000005', 'OWNER5CODE', 1),
  ('90000000-0000-0000-0000-000000000002', '00000000-0000-0000-0000-000000000004', 'SELFCODE4', 1),
  ('90000000-0000-0000-0000-00000000000c', '00000000-0000-0000-0000-000000000006', 'OWNER6OLD', 1);

select pg_temp.ok(
  (select count(*) from pg_class c
   join pg_namespace n on n.oid = c.relnamespace
   where n.nspname = 'public'
     and c.relname in (
       'meter_readings', 'manual_readings', 'pens', 'insulin_doses',
       'events', 'targets', 'shares', 'device_tokens', 'invite_codes',
       'alert_settings', 'alert_deliveries'
     )
     and c.relrowsecurity) = 11,
  'RLS enabled on all 11 tables'
);

select pg_temp.ok(
  not exists (
    select 1 from unnest(array[
      'meter_readings', 'manual_readings', 'pens', 'insulin_doses',
      'events', 'targets', 'shares', 'device_tokens', 'invite_codes',
      'alert_settings', 'alert_deliveries'
    ]) t(name)
    where has_table_privilege('anon', 'public.' || t.name, 'SELECT')
       or has_table_privilege('anon', 'public.' || t.name, 'INSERT')
       or has_table_privilege('anon', 'public.' || t.name, 'UPDATE')
       or has_table_privilege('anon', 'public.' || t.name, 'DELETE')
  ),
  'anon has no table privileges'
);

select pg_temp.ok(
  has_table_privilege('authenticated', 'public.manual_readings', 'SELECT')
  and has_table_privilege('authenticated', 'public.meter_readings', 'INSERT')
  and not has_table_privilege('authenticated', 'public.meter_readings', 'UPDATE')
  and not has_table_privilege('authenticated', 'public.meter_readings', 'DELETE'),
  'authenticated grants: data select and meter insert-only'
);

select pg_temp.ok(
  has_table_privilege('authenticated', 'public.alert_settings', 'SELECT')
  and has_table_privilege('authenticated', 'public.alert_settings', 'UPDATE')
  and not has_table_privilege('authenticated', 'public.alert_deliveries', 'SELECT')
  and not has_table_privilege('authenticated', 'public.alert_deliveries', 'INSERT'),
  'authenticated can edit settings but cannot touch alert deliveries'
);

select pg_temp.ok(
  has_table_privilege('service_role', 'public.alert_settings', 'SELECT')
  and has_table_privilege('service_role', 'public.shares', 'SELECT')
  and has_table_privilege('service_role', 'public.device_tokens', 'SELECT')
  and has_table_privilege('service_role', 'public.device_tokens', 'DELETE')
  and has_table_privilege('service_role', 'public.alert_deliveries', 'INSERT'),
  'service_role can serve alert deliveries'
);

select pg_temp.ok(
  has_function_privilege('authenticated', 'public.redeem_invite(text)', 'EXECUTE')
  and not has_function_privilege('anon', 'public.redeem_invite(text)', 'EXECUTE')
  and has_function_privilege('authenticated', 'public.create_invite(uuid, text, bigint)', 'EXECUTE')
  and not has_function_privilege('anon', 'public.create_invite(uuid, text, bigint)', 'EXECUTE')
  and has_function_privilege('authenticated', 'public.revoke_share(uuid, bigint)', 'EXECUTE')
  and not has_function_privilege('anon', 'public.revoke_share(uuid, bigint)', 'EXECUTE'),
  'only authenticated can call sharing RPCs'
);

-- Owner
set local role authenticated;
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000001","role":"authenticated"}';

select pg_temp.ok((select count(*) from public.meter_readings) = 1, 'owner sees own meter readings');
select pg_temp.ok((select count(*) from public.manual_readings) = 1, 'owner sees own manual readings');
select pg_temp.ok((select count(*) from public.pens) = 1, 'owner sees own pens');
select pg_temp.ok((select count(*) from public.insulin_doses) = 1, 'owner sees own insulin doses');
select pg_temp.ok((select count(*) from public.events) = 3, 'owner sees own events');
select pg_temp.ok((select count(*) from public.targets) = 1, 'owner sees own targets');
select pg_temp.ok((select count(*) from public.shares) = 2, 'owner sees own shares');
select pg_temp.ok((select count(*) from public.device_tokens) = 1, 'owner sees own device tokens');
select pg_temp.ok((select count(*) from public.alert_settings) = 1, 'owner sees own alert settings');
select pg_temp.ok(
  pg_temp.affected($$
    insert into public.alert_settings (owner_id, created_at, updated_at, very_high)
    values ('00000000-0000-0000-0000-000000000001', 2, 2, 270)
    on conflict (owner_id) do update
      set very_high = excluded.very_high, updated_at = excluded.updated_at
  $$) = 1,
  'owner updates own alert settings'
);
select pg_temp.expect_error($$
  insert into public.alert_settings (owner_id, created_at, updated_at, very_high)
  values ('00000000-0000-0000-0000-000000000005', 2, 2, 270)
$$, 'owner cannot create alert settings for another owner');

select pg_temp.ok(
  pg_temp.affected($$
    insert into public.invite_codes (id, owner_id, code, created_at)
    values ('90000000-0000-0000-0000-000000000003', '00000000-0000-0000-0000-000000000001', 'OWNER1CODE', 2)
  $$) = 1,
  'owner creates own invite code'
);
select pg_temp.ok((select count(*) from public.invite_codes) = 1, 'owner sees only own invite codes');
select pg_temp.expect_error($$
  insert into public.invite_codes (id, owner_id, code, created_at)
  values ('90000000-0000-0000-0000-000000000004', '00000000-0000-0000-0000-000000000005', 'OTHERCODE', 2)
$$, 'owner cannot create invite code for another owner');
select pg_temp.expect_error($$
  select public.create_invite('90000000-0000-0000-0000-000000000008'::uuid, 'OWNER1NEW', 4)
$$, 'owner with active viewer cannot create invite through RPC');

select pg_temp.ok(
  pg_temp.affected($$
    insert into public.manual_readings (id, owner_id, created_at, updated_at, measured_at, mg_dl)
    values ('20000000-0000-0000-0000-000000000002', '00000000-0000-0000-0000-000000000001', 2, 2, 1600, 118)
  $$) = 1,
  'owner inserts own manual reading'
);

select pg_temp.expect_error($$
  insert into public.manual_readings (id, owner_id, created_at, updated_at, measured_at, mg_dl)
  values ('20000000-0000-0000-0000-000000000003', '00000000-0000-0000-0000-000000000002', 2, 2, 1600, 118)
$$, 'owner cannot insert row for another user');

select pg_temp.ok(
  pg_temp.affected($$
    update public.manual_readings set mg_dl = 119
    where id = '20000000-0000-0000-0000-000000000002'
  $$) = 1,
  'owner updates own manual reading'
);

select pg_temp.ok(
  pg_temp.affected($$
    delete from public.manual_readings
    where id = '20000000-0000-0000-0000-000000000002'
  $$) = 1,
  'owner deletes own manual reading'
);

select pg_temp.ok(
  pg_temp.affected($$
    insert into public.insulin_doses (id, owner_id, created_at, updated_at, pen_id, units, purpose, taken_at)
    values ('40000000-0000-0000-0000-000000000002', '00000000-0000-0000-0000-000000000001', 2, 2,
            '30000000-0000-0000-0000-000000000001', 2, 'meal', 2200)
  $$) = 1,
  'owner inserts own insulin dose'
);

select pg_temp.ok(
  pg_temp.affected($$
    delete from public.insulin_doses
    where id = '40000000-0000-0000-0000-000000000002'
  $$) = 1,
  'owner deletes own insulin dose'
);

select pg_temp.expect_error($$
  insert into public.insulin_doses (id, owner_id, created_at, updated_at, pen_id, units, purpose, taken_at)
  values ('40000000-0000-0000-0000-000000000003', '00000000-0000-0000-0000-000000000001', 2, 2,
          '30000000-0000-0000-0000-000000000002', 2, 'meal', 2300)
$$, 'owner cannot insert dose with another user''s pen');

select pg_temp.expect_error($$
  update public.meter_readings set mg_dl = 999
  where id = '10000000-0000-0000-0000-000000000001'
$$, 'owner cannot update meter reading');

select pg_temp.expect_error($$
  delete from public.meter_readings
  where id = '10000000-0000-0000-0000-000000000001'
$$, 'owner cannot delete meter reading');

select pg_temp.expect_error($$
  insert into public.meter_readings (
    id, owner_id, created_at, updated_at, meter_serial, sequence_number, meter_time,
    timezone, mg_dl, status, sample_type, raw_bytes
  ) values (
    '10000000-0000-0000-0000-000000000002', '00000000-0000-0000-0000-000000000001',
    1, 1, 'SN1', 1, 1000, 'UTC', 120, 'ok', 0, 'AB'
  )
$$, 'duplicate meter reading rejected by unique constraint');

-- Owner without an active Viewer.
reset role;
set local role authenticated;
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000006","role":"authenticated"}';

select pg_temp.ok(
  public.create_invite('90000000-0000-0000-0000-00000000000d'::uuid, ' owner6new ', 4) = 'OWNER6NEW',
  'owner creates invite through RPC'
);
select pg_temp.ok(
  (select revoked_at from public.invite_codes where id = '90000000-0000-0000-0000-00000000000c') = 4,
  'new invite revokes previous pending code'
);

-- Active viewer
reset role;
set local role authenticated;
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000002","role":"authenticated"}';

select pg_temp.ok((select count(*) from public.meter_readings) = 1, 'viewer sees shared meter readings');
select pg_temp.ok((select count(*) from public.manual_readings) = 1, 'viewer sees shared manual readings');
select pg_temp.ok((select count(*) from public.pens) = 1, 'viewer sees shared pens');
select pg_temp.ok((select count(*) from public.insulin_doses) = 1, 'viewer sees shared insulin doses');
select pg_temp.ok((select count(*) from public.events) = 2, 'viewer sees carbs and shared notes only');
select pg_temp.ok(
  (select count(*) from public.events where id = '50000000-0000-0000-0000-000000000002') = 0,
  'viewer cannot see unshared note'
);
select pg_temp.ok((select count(*) from public.targets) = 1, 'viewer sees shared targets');
select pg_temp.ok((select count(*) from public.shares) = 1, 'viewer sees own active share');
select pg_temp.ok((select count(*) from public.device_tokens) = 0, 'viewer does not see device tokens');
select pg_temp.ok((select count(*) from public.invite_codes) = 0, 'viewer cannot read invite codes');
select pg_temp.ok((select count(*) from public.alert_settings) = 0, 'viewer cannot read alert settings');
select pg_temp.ok(
  pg_temp.affected($$
    update public.alert_settings set very_high = 300
    where owner_id = '00000000-0000-0000-0000-000000000001'
  $$) = 0,
  'viewer cannot update owner alert settings'
);
select pg_temp.expect_error($$
  insert into public.alert_settings (owner_id, created_at, updated_at, very_high)
  values ('00000000-0000-0000-0000-000000000002', 2, 2, 300)
$$, 'viewer cannot create alert settings');
select pg_temp.expect_error($$
  insert into public.invite_codes (id, owner_id, code, created_at)
  values ('90000000-0000-0000-0000-000000000005', '00000000-0000-0000-0000-000000000001', 'VIEWERCODE', 2)
$$, 'viewer cannot create invite code');
select pg_temp.expect_error($$
  select public.create_invite('90000000-0000-0000-0000-000000000009'::uuid, 'VIEWERCODE2', 2)
$$, 'viewer cannot create invite through RPC');
select pg_temp.ok(
  pg_temp.affected($$
    update public.shares set status = 'revoked', revoked_at = 2, updated_at = 2
    where id = '70000000-0000-0000-0000-000000000001'
  $$) = 0,
  'viewer cannot update owner share'
);
select pg_temp.ok(
  pg_temp.affected($$
    delete from public.shares where id = '70000000-0000-0000-0000-000000000001'
  $$) = 0,
  'viewer cannot delete owner share'
);
select pg_temp.expect_error($$
  insert into public.shares (id, owner_id, viewer_id, status, created_at, updated_at)
  values ('70000000-0000-0000-0000-000000000003',
          '00000000-0000-0000-0000-000000000005',
          '00000000-0000-0000-0000-000000000002', 'active', 2, 2)
$$, 'viewer cannot insert share');
select pg_temp.expect_error($$
  select public.redeem_invite('OWNER5CODE')
$$, 'viewer with active share cannot accept another owner invite');

select pg_temp.expect_error($$
  insert into public.manual_readings (id, owner_id, created_at, updated_at, measured_at, mg_dl)
  values ('20000000-0000-0000-0000-000000000004', '00000000-0000-0000-0000-000000000001', 2, 2, 1700, 120)
$$, 'viewer cannot insert into owner data');

select pg_temp.ok(
  pg_temp.affected($$
    update public.manual_readings set mg_dl = 999
    where id = '20000000-0000-0000-0000-000000000001'
  $$) = 0,
  'viewer cannot update owner data'
);

select pg_temp.ok(
  pg_temp.affected($$
    delete from public.manual_readings
    where id = '20000000-0000-0000-0000-000000000001'
  $$) = 0,
  'viewer cannot delete owner data'
);

select pg_temp.expect_error($$
  insert into public.meter_readings (
    id, owner_id, created_at, updated_at, meter_serial, sequence_number, meter_time,
    timezone, mg_dl, status, sample_type, raw_bytes
  ) values (
    '10000000-0000-0000-0000-000000000003', '00000000-0000-0000-0000-000000000001',
    1, 1, 'SN2', 1, 1000, 'UTC', 120, 'ok', 0, 'AB'
  )
$$, 'viewer cannot insert meter reading for owner');

-- Revoked viewer
reset role;
set local role authenticated;
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000003","role":"authenticated"}';

select pg_temp.ok((select count(*) from public.meter_readings) = 0, 'revoked viewer sees no meter readings');
select pg_temp.ok((select count(*) from public.manual_readings) = 0, 'revoked viewer sees no manual readings');
select pg_temp.ok((select count(*) from public.pens) = 0, 'revoked viewer sees no pens');
select pg_temp.ok((select count(*) from public.insulin_doses) = 0, 'revoked viewer sees no insulin doses');
select pg_temp.ok((select count(*) from public.events) = 0, 'revoked viewer sees no events');
select pg_temp.ok((select count(*) from public.targets) = 0, 'revoked viewer sees no targets');
select pg_temp.ok((select count(*) from public.shares) = 0, 'revoked viewer sees no shares');
select pg_temp.ok((select count(*) from public.device_tokens) = 0, 'revoked viewer sees no device tokens');
select pg_temp.ok((select count(*) from public.alert_settings) = 0, 'revoked viewer sees no alert settings');

select pg_temp.ok(
  pg_temp.affected($$
    update public.manual_readings set mg_dl = 999
    where id = '20000000-0000-0000-0000-000000000001'
  $$) = 0,
  'revoked viewer cannot update owner data'
);

select pg_temp.expect_error($$
  insert into public.manual_readings (id, owner_id, created_at, updated_at, measured_at, mg_dl)
  values ('20000000-0000-0000-0000-000000000005', '00000000-0000-0000-0000-000000000001', 2, 2, 1700, 120)
$$, 'revoked viewer cannot insert into owner data');

-- Stranger
reset role;
set local role authenticated;
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000004","role":"authenticated"}';

select pg_temp.ok((select count(*) from public.meter_readings) = 0, 'stranger sees no meter readings');
select pg_temp.ok((select count(*) from public.manual_readings) = 0, 'stranger sees no manual readings');
select pg_temp.ok((select count(*) from public.pens) = 0, 'stranger sees no pens');
select pg_temp.ok((select count(*) from public.insulin_doses) = 0, 'stranger sees no insulin doses');
select pg_temp.ok((select count(*) from public.events) = 0, 'stranger sees no events');
select pg_temp.ok((select count(*) from public.targets) = 0, 'stranger sees no targets');
select pg_temp.ok((select count(*) from public.shares) = 0, 'stranger sees no shares');
select pg_temp.ok((select count(*) from public.device_tokens) = 0, 'stranger sees no device tokens');
select pg_temp.ok((select count(*) from public.alert_settings) = 0, 'stranger sees no alert settings');
select pg_temp.ok(
  (select count(*) from public.invite_codes where owner_id = '00000000-0000-0000-0000-000000000005') = 0,
  'stranger cannot read another owner invite codes'
);
select pg_temp.expect_error($$
  select public.redeem_invite('SELFCODE4')
$$, 'owner cannot accept own invite code');
select pg_temp.expect_error($$
  select public.revoke_share('70000000-0000-0000-0000-000000000001'::uuid, 3000)
$$, 'stranger cannot revoke another owner share');
select pg_temp.expect_error($$
  insert into public.shares (id, owner_id, viewer_id, status, created_at, updated_at)
  values ('70000000-0000-0000-0000-000000000004',
          '00000000-0000-0000-0000-000000000005',
          '00000000-0000-0000-0000-000000000004', 'active', 2, 2)
$$, 'stranger cannot insert share directly');

select pg_temp.expect_error($$
  insert into public.manual_readings (id, owner_id, created_at, updated_at, measured_at, mg_dl)
  values ('20000000-0000-0000-0000-000000000006', '00000000-0000-0000-0000-000000000001', 2, 2, 1700, 120)
$$, 'stranger cannot insert into owner data');

select pg_temp.ok(
  pg_temp.affected($$
    update public.manual_readings set mg_dl = 999
    where id = '20000000-0000-0000-0000-000000000001'
  $$) = 0,
  'stranger cannot update owner data'
);

select pg_temp.ok(
  pg_temp.affected($$
    delete from public.manual_readings
    where id = '20000000-0000-0000-0000-000000000001'
  $$) = 0,
  'stranger cannot delete owner data'
);

select pg_temp.ok(
  public.redeem_invite('  owner5code ') = '00000000-0000-0000-0000-000000000005'::uuid,
  'stranger redeems invite code and becomes viewer'
);
select pg_temp.ok(
  (select count(*) from public.pens where owner_id = '00000000-0000-0000-0000-000000000005') = 1,
  'new viewer sees owner data after redeem'
);

-- Used code cannot be reused; an Owner with an active Viewer rejects another invite.
reset role;
set local role authenticated;
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000003","role":"authenticated"}';

select pg_temp.expect_error($$
  select public.redeem_invite('OWNER5CODE')
$$, 'used invite code cannot be redeemed again');

reset role;
set local role authenticated;
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000005","role":"authenticated"}';

select pg_temp.expect_error($$
  select public.create_invite('90000000-0000-0000-0000-00000000000a'::uuid, 'OWNER5DCODE', 3)
$$, 'owner with active viewer cannot create invite through RPC');

select pg_temp.ok(
  pg_temp.affected($$
    insert into public.invite_codes (id, owner_id, code, created_at)
    values ('90000000-0000-0000-0000-000000000006', '00000000-0000-0000-0000-000000000005', 'OWNER5BCODE', 3)
  $$) = 1,
  'owner creates second invite code'
);

reset role;
set local role authenticated;
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000003","role":"authenticated"}';

select pg_temp.expect_error($$
  select public.redeem_invite('OWNER5BCODE')
$$, 'owner with active viewer rejects another viewer');

-- Owner revokes the Viewer.
reset role;
set local role authenticated;
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000005","role":"authenticated"}';

select pg_temp.ok(
  (select count(*) from public.shares where viewer_id = '00000000-0000-0000-0000-000000000004') = 1,
  'owner sees share to revoke'
);
select pg_temp.ok(
  pg_temp.affected($$
    select public.revoke_share(
      (select id from public.shares
       where owner_id = '00000000-0000-0000-0000-000000000005'
         and viewer_id = '00000000-0000-0000-0000-000000000004'),
      3000
    )
  $$) = 1,
  'owner revokes viewer share through RPC'
);

reset role;
set local role authenticated;
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000004","role":"authenticated"}';

select pg_temp.ok(
  (select count(*) from public.pens where owner_id = '00000000-0000-0000-0000-000000000005') = 0,
  'revoked viewer loses access to owner data'
);
select pg_temp.ok((select count(*) from public.shares) = 0, 'revoked viewer no longer sees share');

reset role;
set local role authenticated;
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000003","role":"authenticated"}';

select pg_temp.expect_error($$
  select public.redeem_invite('OWNER5BCODE')
$$, 'invite code pending at revoke cannot be redeemed');

-- Re-invite reactivates the same share row.
reset role;
set local role authenticated;
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000005","role":"authenticated"}';

select pg_temp.ok(
  pg_temp.affected($$
    insert into public.invite_codes (id, owner_id, code, created_at)
    values ('90000000-0000-0000-0000-000000000007', '00000000-0000-0000-0000-000000000005', 'OWNER5CCODE', 4)
  $$) = 1,
  'owner creates new invite after revoke'
);

reset role;
set local role authenticated;
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000004","role":"authenticated"}';

select pg_temp.ok(
  public.redeem_invite('OWNER5CCODE') = '00000000-0000-0000-0000-000000000005'::uuid,
  'revoked viewer can redeem new invite'
);
select pg_temp.ok(
  (select count(*) from public.pens where owner_id = '00000000-0000-0000-0000-000000000005') = 1,
  're-invited viewer sees owner data again'
);

reset role;
set local role authenticated;
set local request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000005","role":"authenticated"}';

select pg_temp.ok(
  (select count(*) from public.shares where viewer_id = '00000000-0000-0000-0000-000000000004') = 1,
  're-invite reuses the existing share row'
);

reset role;

rollback;
