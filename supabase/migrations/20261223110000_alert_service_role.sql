-- P5: allow the notify-alert Edge Function (service_role) to read alert inputs and claim deliveries.

grant select on table public.alert_settings to service_role;
grant select on table public.shares to service_role;
grant select, delete on table public.device_tokens to service_role;
grant insert on table public.alert_deliveries to service_role;

notify pgrst, 'reload schema';
