# Progress
Current phase: P3 (cloud schema, RLS tests, email auth, outbox upload, restore implemented; P4 not started)
Done: P2 offline app; P3 Supabase migration for 8 tables with explicit grants + RLS tests for owner/viewer/revoked/stranger and pen ownership (55/55 local Postgres 17.6); email auth with Android Keystore session and single-flight refresh; Room v2 outbox + WorkManager upload with retry; restore on reinstall with seed de-duplication; Cloud screen.
Verified: unit tests (77) and debug APK build pass; RLS SQL tests 55/55 pass on local Postgres 17.6. Lint still reports pre-existing BLE MissingPermission errors outside P3 files.
Unverified: live Supabase auth/upload/restore not run (no project URL/publishable key in local.properties); no phone or emulator attached, so P3 Cloud UI and offline-reconnect upload are unverified.
Open issues: apply migration to Supabase and add SUPABASE_URL + SUPABASE_PUBLISHABLE_KEY to local.properties to run P3 cloud gate; P1/P2 gates still pending.
Decisions: test-only org.json dependency; publishable keys from env/local.properties only; tokens encrypted with Android Keystore; meter readings sync insert-only with ignore-duplicates; fresh-install restore replaces local seeds with cloud data.
