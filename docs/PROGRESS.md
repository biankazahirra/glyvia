# Progress
Current phase: P5 implemented; live gate pending Firebase/Supabase setup from Owner
Done: P2 offline app; P3 Supabase/RLS/auth/outbox/restore; P4 sharing/viewer screens/gate; P5 alert schema, notify-alert Edge Function, FCM Viewer token/notifications, configurable very-high UI, sync failure notice, boot reschedule.
Verified: unit tests (98), debug APK build, edge decision tests 9/9 via node. Migration/RLS SQL updated but not run locally (no local Postgres/Supabase CLI).
Unverified: P5 live gate on two phones (FCM setup, webhook, low once, backfill no push, closed app/reboot); background BLE sync remains UNVERIFIED per P1.
Next: Owner applies migration, Firebase config, deploys function/secrets, sets webhooks, then runs P5 gate.
Decisions: low <70 fixed; very high 100-600 default 250 in alert_settings; webhook uses x-webhook-secret; unique alert_deliveries.reading_id gives once-per-reading; alert text generic with no value.
