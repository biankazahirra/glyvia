-- Reading notifications: allow normal level in once-per-reading delivery claims.

alter table public.alert_deliveries
  drop constraint if exists alert_deliveries_level_check;

alter table public.alert_deliveries
  add constraint alert_deliveries_level_check
  check (level in ('low', 'normal', 'very_high'));

notify pgrst, 'reload schema';
