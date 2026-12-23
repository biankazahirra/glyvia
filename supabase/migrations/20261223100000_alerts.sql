-- P5: alert threshold settings and once-per-reading delivery claims.

create table public.alert_settings (
  owner_id uuid primary key references auth.users(id) on delete cascade,
  created_at bigint not null,
  updated_at bigint not null,
  very_high integer not null default 250 check (very_high between 100 and 600)
);

create table public.alert_deliveries (
  id uuid primary key,
  owner_id uuid not null references auth.users(id) on delete cascade,
  reading_id uuid not null unique,
  reading_kind text not null check (reading_kind in ('meter', 'manual')),
  level text not null check (level in ('low', 'very_high')),
  sent_at bigint not null
);

create index alert_deliveries_owner_sent_idx on public.alert_deliveries (owner_id, sent_at desc);

alter table public.alert_settings enable row level security;
alter table public.alert_deliveries enable row level security;

create policy alert_settings_owner_all on public.alert_settings
  for all to authenticated
  using (owner_id = (select auth.uid()))
  with check (owner_id = (select auth.uid()));

revoke all on table public.alert_settings, public.alert_deliveries from anon, authenticated;
grant select, insert, update on table public.alert_settings to authenticated;
