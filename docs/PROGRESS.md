# Progress
Current phase: P4 live gate passed on 1 phone + emulator; two-real-phone gate pending
Done: P2 offline app; P3 Supabase/RLS/auth/outbox/restore; P4 sharing RPCs, viewer sync cache, role-based navigation, Viewer/Emergency screens, owner sharing UI.
Verified: unit tests (92), debug APK build, RLS SQL 88/88 local; P4 live on phone + emulator: invite/accept/revoke, Viewer API write rejected, revoke stops access; remote migration applied.
Unverified: P4 two-real-phone gate (hardware rule in AGENTS.md). Lint still reports pre-existing BLE MissingPermission errors outside P4 files.
Open issues: none for P4 beyond two-real-phone gate.
Decisions: one active Viewer per Owner and one Owner per Viewer; active Viewer cannot create invites; invite codes are 10-char uppercase one-time; revoke invalidates pending codes; Viewer cache uses Room tables and clears on revoke/sign out.
