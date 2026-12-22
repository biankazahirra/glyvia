# Progress
Current phase: P3 complete (P4 not started)
Done: P2 offline app; P3 Supabase migration for 8 tables with explicit grants + RLS tests for owner/viewer/revoked/stranger and pen ownership (55/55 local Postgres 17.6); email auth with Android Keystore session and single-flight refresh; Room v2 outbox + WorkManager upload with retry; restore on reinstall with seed de-duplication; Cloud screen.
Verified: unit tests (77) and debug APK build pass; RLS SQL tests 55/55 pass on local Postgres 17.6; Owner verified P1 real-meter BLE gate on device: 20-record values and times match, no duplicates after 3 syncs, bond survives reboot and sync works after reboot; one-tap sync is the supported path, background sync deferred. Owner verified P3 live gate on device: auth, local upload, offline upload once after reconnect, restore after reinstall. Lint still reports pre-existing BLE MissingPermission errors outside P3 files.
Verified (continued): Owner approved P2 phone UI gate.
Unverified: none.
Open issues: decide whether to merge branch phase-3 into main.
Decisions: test-only org.json dependency; publishable keys from env/local.properties only; tokens encrypted with Android Keystore; meter readings sync insert-only with ignore-duplicates; fresh-install restore replaces local seeds with cloud data.
