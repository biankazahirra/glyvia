# Progress
Current phase: P1 (awaiting real-meter verification)
Done: Android project + CI; permissions; CDM pairing + bond; parser + tests; RACP all/incremental; GATT sync client with timeouts + 133 retry; plain debug list; CDM presence + WorkManager sync.
Verified: unit tests (18) and debug build pass.
Unverified: real meter services/pairing, 20-record values/times, bond across reboot, no duplicates across 3 syncs on hardware, background sync without opening app.
Open issues: P0/P1 gate needs Owner with phone + meter; debug screen now has throwaway GATT service list, gate still pending nRF Connect + phone Android versions; CDM filter matches all BLE devices; Location Services must be on for CDM.
Decisions: plain SharedPreferences store for P1 only; Room schema in P2. RACP incremental follows BLE.md 5-byte form.
