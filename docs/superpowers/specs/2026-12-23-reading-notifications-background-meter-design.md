# Reading notifications and background meter sync

## Intent
Owner wants a notification for every new glucose reading (manual or meter), on both Owner and Viewer phones, including normal readings. Notifications must show the glucose value on the lock screen. Owner also wants meter readings to reach the app while the app is closed.

## Goals
- Owner gets a local notification for every new fresh manual or meter reading.
- Viewer gets one FCM notification for every new fresh reading, not only low/very high.
- Notification text shows source and glucose value (or LO/HI), including on the lock screen.
- Paired meter syncs while Glyvia is closed or swiped away, uploads through the existing outbox, and continues after reboot as far as Android allows.

## Non-goals
- No notification on edit or void.
- No bolus calculator, dose suggestion, diagnosis or predicted value.
- No Viewer write access.
- No guarantee after force-stop or when an OEM battery saver kills background work.

## Decisions
- Owner notifications are local, posted when the reading is saved, so they do not depend on webhook latency.
- Viewer notifications use the existing `meter_readings` / `manual_readings` webhooks and `notify-alert` Edge Function, extended to classify every reading as `low`, `normal`, or `very_high`.
- `alert_deliveries.level` allows `normal`; unique `reading_id` still guarantees one claim per reading.
- Readings older than 30 minutes at sync time stay listed and are not notified, to avoid a burst after backfill or Fetch all records.
- Low (<70 or status lo) and very high (> configured threshold or status hi) use the high-importance alert channel; normal readings use a separate default-importance readings channel.
- Notification visibility is public and includes the measured value, per Owner choice. Android lock-screen settings may still hide it.
- FCM stays data-only; the app builds notification text from the payload.
- Meter background sync uses a foreground service with type `connectedDevice`, a persistent low-importance notification, and the existing GATT parser, `MeterGattGate`, Room, and outbox. It runs only on the Owner when a meter is paired and starts on boot, app start, and after pairing.
- The service keeps one GATT connection open, subscribes to measurement notifications and RACP, does a catch-up `reportFrom` sync on connect, and reconnects with backoff. Manual sync and the CDM worker reuse the live connection through `MeterGattGate` instead of opening a second GATT session.
- The existing `CompanionDeviceService` trigger remains for faster wake-up; foreground service is the fallback.
- Persistent service notification has no glucose value.

## Constraints and risks
- Background BLE behavior is UNVERIFIED until Owner tests on the real meter and phone after reboot and with the app swiped away. In particular, whether the Accu-Chek Instant sends a new measurement notification while a GATT connection stays open is unproven; if it only answers RACP, a fallback check may be needed.
- Battery impact and OEM background restrictions must be checked on the Owner phone.
- Opening the lockscreen value setting changes the previous generic-text default; update DATA and SPEC docs with approval.

## Acceptance
- Manual normal/low/high reading: Owner and Viewer each get one notification with value/source; lock screen shows value when allowed by system settings.
- Meter reading synced in background: same notifications appear without tapping Sync meter or Sync now.
- Backfill older than 30 minutes: no notification, reading still appears after refresh.
- Duplicate webhook delivery: no second notification.
- Reboot and app-swipe scenarios pass on the Owner phone; force-stop limitation recorded.
