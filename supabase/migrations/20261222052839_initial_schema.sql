-- Glyvia cloud schema. Timestamps are epoch milliseconds to match Room rows.

create table public.meter_readings (
  id uuid primary key,
  owner_id uuid not null references auth.users(id) on delete cascade,
  created_at bigint not null,
  updated_at bigint not null,
  meter_serial text not null,
  sequence_number integer not null check (sequence_number >= 0),
  meter_time bigint not null,
  time_offset_min integer,
  timezone text not null,
  mg_dl integer check (mg_dl is null or mg_dl > 0),
  status text not null check (status in ('ok', 'hi', 'lo')),
  sample_type integer not null check (sample_type >= 0),
  raw_bytes text not null,
  synced_at bigint,
  unique (owner_id, meter_serial, sequence_number, meter_time)
);

create table public.manual_readings (
  id uuid primary key,
  owner_id uuid not null references auth.users(id) on delete cascade,
  created_at bigint not null,
  updated_at bigint not null,
  measured_at bigint not null,
  mg_dl integer not null check (mg_dl > 0),
  voided_at bigint
);

create table public.pens (
  id uuid primary key,
  owner_id uuid not null references auth.users(id) on delete cascade,
  created_at bigint not null,
  updated_at bigint not null,
  name text not null,
  kind text not null check (kind in ('basal', 'bolus')),
  step double precision not null check (step in (0.5, 1)),
  active boolean not null default false,
  activated_at bigint,
  archived_at bigint,
  discontinued_at bigint
);

create table public.insulin_doses (
  id uuid primary key,
  owner_id uuid not null references auth.users(id) on delete cascade,
  created_at bigint not null,
  updated_at bigint not null,
  pen_id uuid not null references public.pens(id) on delete restrict,
  units double precision not null check (units > 0),
  purpose text not null check (purpose in ('meal', 'correction', 'both', 'basal')),
  taken_at bigint not null,
  reading_id uuid,
  voided_at bigint
);

create table public.events (
  id uuid primary key,
  owner_id uuid not null references auth.users(id) on delete cascade,
  created_at bigint not null,
  updated_at bigint not null,
  type text not null check (type in ('carbs', 'ketone', 'note', 'hba1c')),
  value double precision,
  unit text,
  tags text not null default '',
  text text,
  occurred_at bigint not null,
  reading_id uuid,
  shared boolean not null default false,
  voided_at bigint
);

create table public.targets (
  id uuid primary key,
  owner_id uuid not null references auth.users(id) on delete cascade,
  created_at bigint not null,
  updated_at bigint not null,
  time_from integer not null check (time_from between 0 and 1439),
  time_to integer not null check (time_to between 1 and 1440),
  low integer not null check (low between 20 and 400),
  high integer not null check (high between 20 and 400),
  check (time_from < time_to),
  check (low < high)
);

create table public.shares (
  id uuid primary key,
  owner_id uuid not null references auth.users(id) on delete cascade,
  viewer_id uuid not null references auth.users(id) on delete cascade,
  status text not null default 'invited' check (status in ('invited', 'active', 'revoked')),
  revoked_at bigint,
  created_at bigint not null,
  updated_at bigint not null,
  unique (owner_id, viewer_id)
);

create table public.device_tokens (
  id uuid primary key,
  user_id uuid not null references auth.users(id) on delete cascade,
  fcm_token text not null,
  created_at bigint not null,
  updated_at bigint not null,
  unique (user_id, fcm_token)
);

create index meter_readings_owner_time_idx on public.meter_readings (owner_id, meter_time desc);
create index manual_readings_owner_time_idx on public.manual_readings (owner_id, measured_at desc);
create index insulin_doses_owner_time_idx on public.insulin_doses (owner_id, taken_at desc);
create index events_owner_time_idx on public.events (owner_id, occurred_at desc);
create index shares_viewer_active_idx on public.shares (viewer_id, owner_id)
  where status = 'active' and revoked_at is null;

alter table public.meter_readings enable row level security;
alter table public.manual_readings enable row level security;
alter table public.pens enable row level security;
alter table public.insulin_doses enable row level security;
alter table public.events enable row level security;
alter table public.targets enable row level security;
alter table public.shares enable row level security;
alter table public.device_tokens enable row level security;

-- meter_readings are insert-only: no update or delete policies or grants.
create policy meter_readings_owner_select on public.meter_readings
  for select to authenticated
  using (owner_id = (select auth.uid()));

create policy meter_readings_owner_insert on public.meter_readings
  for insert to authenticated
  with check (owner_id = (select auth.uid()));

create policy meter_readings_viewer_select on public.meter_readings
  for select to authenticated
  using (
    exists (
      select 1 from public.shares s
      where s.owner_id = meter_readings.owner_id
        and s.viewer_id = (select auth.uid())
        and s.status = 'active'
        and s.revoked_at is null
    )
  );

create policy manual_readings_owner_all on public.manual_readings
  for all to authenticated
  using (owner_id = (select auth.uid()))
  with check (owner_id = (select auth.uid()));

create policy manual_readings_viewer_select on public.manual_readings
  for select to authenticated
  using (
    exists (
      select 1 from public.shares s
      where s.owner_id = manual_readings.owner_id
        and s.viewer_id = (select auth.uid())
        and s.status = 'active'
        and s.revoked_at is null
    )
  );

create policy pens_owner_all on public.pens
  for all to authenticated
  using (owner_id = (select auth.uid()))
  with check (owner_id = (select auth.uid()));

create policy pens_viewer_select on public.pens
  for select to authenticated
  using (
    exists (
      select 1 from public.shares s
      where s.owner_id = pens.owner_id
        and s.viewer_id = (select auth.uid())
        and s.status = 'active'
        and s.revoked_at is null
    )
  );

create policy insulin_doses_owner_all on public.insulin_doses
  for all to authenticated
  using (owner_id = (select auth.uid()))
  with check (
    owner_id = (select auth.uid())
    and exists (
      select 1 from public.pens p
      where p.id = insulin_doses.pen_id
        and p.owner_id = (select auth.uid())
    )
  );

create policy insulin_doses_viewer_select on public.insulin_doses
  for select to authenticated
  using (
    exists (
      select 1 from public.shares s
      where s.owner_id = insulin_doses.owner_id
        and s.viewer_id = (select auth.uid())
        and s.status = 'active'
        and s.revoked_at is null
    )
  );

create policy events_owner_all on public.events
  for all to authenticated
  using (owner_id = (select auth.uid()))
  with check (owner_id = (select auth.uid()));

create policy events_viewer_select on public.events
  for select to authenticated
  using (
    exists (
      select 1 from public.shares s
      where s.owner_id = events.owner_id
        and s.viewer_id = (select auth.uid())
        and s.status = 'active'
        and s.revoked_at is null
    )
    and (events.type <> 'note' or events.shared)
  );

create policy targets_owner_all on public.targets
  for all to authenticated
  using (owner_id = (select auth.uid()))
  with check (owner_id = (select auth.uid()));

create policy targets_viewer_select on public.targets
  for select to authenticated
  using (
    exists (
      select 1 from public.shares s
      where s.owner_id = targets.owner_id
        and s.viewer_id = (select auth.uid())
        and s.status = 'active'
        and s.revoked_at is null
    )
  );

create policy shares_owner_all on public.shares
  for all to authenticated
  using (owner_id = (select auth.uid()))
  with check (owner_id = (select auth.uid()));

create policy shares_viewer_select on public.shares
  for select to authenticated
  using (
    viewer_id = (select auth.uid())
    and status = 'active'
    and revoked_at is null
  );

create policy device_tokens_owner_all on public.device_tokens
  for all to authenticated
  using (user_id = (select auth.uid()))
  with check (user_id = (select auth.uid()));

revoke all on table
  public.meter_readings,
  public.manual_readings,
  public.pens,
  public.insulin_doses,
  public.events,
  public.targets,
  public.shares,
  public.device_tokens
from anon, authenticated;

grant select, insert on table public.meter_readings to authenticated;
grant select, insert, update, delete on table
  public.manual_readings,
  public.pens,
  public.insulin_doses,
  public.events,
  public.targets,
  public.shares,
  public.device_tokens
to authenticated;
