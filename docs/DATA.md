# Data and sync

All rows: `id` (client UUID), `owner_id`, `created_at`, `updated_at`.

| Table | Key fields |
|---|---|
| meter_readings (insert-only) | meter_serial, sequence_number, meter_time, time_offset_min, timezone, mg_dl, status (ok/hi/lo), sample_type, raw_bytes, synced_at |
| manual_readings | measured_at, mg_dl, voided_at |
| pens | name, kind (basal/bolus), step, active, archived_at |
| insulin_doses | pen_id, units, purpose, taken_at, reading_id?, voided_at |
| events | type (carbs/ketone/note/hba1c), value, tags, occurred_at, reading_id?, shared, voided_at |
| targets | time_from, time_to, low, high |
| shares | viewer_id, status, revoked_at |
| device_tokens | user_id, fcm_token |
| alert_settings | owner_id, very_high |
| alert_deliveries | owner_id, reading_id, reading_kind, level, sent_at |

- Unique: (owner_id, meter_serial, sequence_number, meter_time). Meter `meter_time` is stored as local wall time converted from the meter's UTC Date Time plus Time Offset.
- Edits of logs create an audit row. No hard delete of medical records from the app.
- Room is the source of truth on the Owner phone; an outbox + WorkManager pushes upserts with retry.
- Viewer caches read-only and shows "last synced".
- RLS on every table: owner full access to own rows (meter_readings: select/insert only); viewer select only while share is active. Write tests for owner, viewer, revoked viewer and stranger.
- Push: database event > Edge Function > FCM, once per reading for low, normal, and very high. FCM is data-only; the app builds notification text with source and measured value (or LO/HI) and uses public visibility for the lock screen. `alert_deliveries` has a unique `reading_id` to claim each reading once and its `level` allows low/normal/very_high; `alert_settings` stores the very high threshold (default 250).
- Owner meter background: a `connectedDevice` foreground service keeps one GATT connection open, records live measurements into Room, queues them in the outbox, and starts on boot, app start, and after pairing. Force-stop and OEM battery kills can still stop it.
- Only the publishable key ships in the app.
