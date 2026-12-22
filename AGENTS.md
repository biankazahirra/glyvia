# Glyvia: agent rules

Android app for one person with type 1 diabetes (Owner: Bian) that reads an Accu-Chek Instant over BLE, logs insulin and carbs, and shares data with one read-only Viewer (Fer). Same app, two roles.

## Stack
Kotlin, Jetpack Compose (Material 3), Room, WorkManager, Android BLE API, Supabase (Postgres, Auth, Edge Functions), FCM, Vico. Package `app.glyvia`, minSdk 31. Single `:app` module, packages `ble`, `data`, `sync`, `domain`, `ui`. MVVM, manual DI.

## Hard rules
1. Meter readings are immutable. Notes and links live in separate tables.
2. No duplicate readings. Sync must be idempotent.
3. No bolus calculator, dose suggestion, diagnosis or predicted values.
4. Viewer is read-only, enforced by RLS, not just hidden buttons.
5. No health data, PIN, tokens or keys in logs or Git. Test data is synthetic.
6. UI and code are in English. Glucose unit is mg/dL.
7. A missing record never means "not taken" or "safe". Say "not logged" and show data age.
8. No scope change, new dependency or later-phase work without the Owner's approval.
9. Never claim a BLE behavior works until verified on the real meter. Mark it UNVERIFIED.

## Token discipline
- Read only this file, PROGRESS.md, the current phase file and the doc sections it names.
- Search before opening files; read only the needed ranges.
- Plan in 10 lines or fewer. Small diffs; never rewrite a file to change a few lines.
- Run the narrowest test first, with quiet Gradle output (`-q`).
- No speculative abstractions, boilerplate comments or extra docs.
- Use subagents only for isolated research; ask for a short result.
- After 3 failed attempts at one problem, stop and report.

## Skills (load only when relevant)
- `impeccable`: every UI task. Build, then `/impeccable audit`, `critique`, `harden`, `polish` on changed screens only.
- `supabase` and `supabase-postgres-best-practices`: before any schema, RLS, auth or function work.
- Android skills: testing, navigation, edge-to-edge as needed.

## Definition of done
Build passes, tests for new logic pass, phase acceptance criteria met, PROGRESS.md updated (10 lines or fewer), one commit per task. Then stop and wait.
