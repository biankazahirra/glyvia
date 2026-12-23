# Progress
Current phase: P4 implementation done; live two-phone gate pending
Done: P2 offline app; P3 Supabase/RLS/auth/outbox/restore; P4 invite/accept/revoke RPCs, viewer sync cache, role-based navigation, Viewer/Emergency screens, owner sharing UI.
Verified: unit tests (92) and debug APK build pass; RLS SQL tests 88/88 pass on local Postgres 17.6. Earlier: P1 real-meter gate, P2 phone UI gate, P3 live auth/offline-upload/reinstall gate passed.
Unverified: P4 live gate on two phones: invite/accept/revoke, Viewer cannot write against API, revoke stops access; P4 UI on device. Lint still reports pre-existing BLE MissingPermission errors outside P4 files.
Open issues: P4 migration 20261222100000_sharing.sql not applied to remote Supabase.
Decisions: one active Viewer per Owner and one Owner per Viewer; active Viewer cannot create invites; invite codes are 10-char uppercase one-time; revoke invalidates pending codes; Viewer cache uses Room tables and clears on revoke/sign out.
