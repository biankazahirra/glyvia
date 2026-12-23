# Progress
Current phase: P6 reading notifications and background meter foreground service implemented; live gate pending Owner setup/testing
Done: P5 alerts; P6 Owner local notifications for every fresh manual/meter reading with source and value (LO/HI as text) on a public-visibility channel; Viewer FCM now sends all fresh readings (low/normal/very_high); MeterBackgroundService (connectedDevice foreground service, persistent low-importance notification, live GATT + RACP catch-up sync, backoff reconnect, boot/app/pair/CDM triggers); manual sync reuses live connection; docs updated.
Verified: Edge decision tests 10/10 via node; Android unit tests and debug APK build pass (see last command output). Migration/RLS SQL not run locally (no local Postgres/Supabase CLI).
Unverified: foreground service BLE behavior on real meter/phone after swipe-away and reboot; whether Accu-Chek Instant emits measurement notifications on a held GATT connection; P6 live gate on two phones; force-stop/OEM limits remain.
Next: Owner applies migration 20261223120000_reading_notifications.sql, redeploys notify-alert, then runs P6 two-phone gate.
Decisions: fresh means <=30 min at save/decide; low (<70 or LO) and very_high (> threshold or HI) use high channel; normal uses default readings channel; FCM remains data-only; persistent service notification has no glucose value.
