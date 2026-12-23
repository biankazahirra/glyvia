# Accu-Chek Instant over BLE

Status: community reports say it uses the standard Glucose Service. Verify everything on the real meter.

| Item | UUID |
|---|---|
| Glucose Service | 0x1808 |
| Measurement (notify) | 0x2A18 |
| Context (notify) | 0x2A34 |
| Record Access Control Point (write, indicate) | 0x2A52 |
| Serial number (Device Information 0x180A) | 0x2A25 |

- Pairing: bonded, 6-digit PIN on the back of the meter, entered in the system dialog. Do not store it. The meter pairs with one device; unpair mySugr first.
- Order: connect > discover > bond > enable notifications/indication > write RACP.
- All records: `01 01`. From sequence N: `01 03 01 <N lo> <N hi>`. Success: `06 00 01 01`. Handle "no records found".
- 0x2A18 flags: bit0 time offset, bit1 concentration + type/location, bit2 unit (0 kg/L, 1 mol/L), bit3 status, bit4 context follows.
- Real Accu-Chek Instant packets send Date Time in UTC plus a positive Time Offset (observed 423 minutes in Asia/Jakarta). Parser adds Time Offset to Date Time to get local wall time; without this, readings sort 7 hours early and fresh-reading checks fail.
- Values are IEEE-11073 SFLOAT; handle NaN/NRes/infinity. kg/L x 100000 = mg/dL.
- Exclude control solution (sample type 10) from statistics and alerts.
- Out-of-range HI/LO encoding and clock/memory reset behavior: find out and document.
- Parser is pure Kotlin with unit tests from captured, anonymized packets.
- Serialize GATT operations; timeouts; retry status 133 with backoff; meter must be awake.

## Phase 1 implementation findings (UNVERIFIED on real meter)

- Parser: `GlucoseMeasurementParser` handles flags bits 0-4, IEEE-11073 SFLOAT, kg/L and mol/L conversion, sample type 10 as control solution. `+INF` maps to HIGH, `-INF` to LOW, NaN/NRes packets are dropped. Synthetic unit tests cover these cases.
- RACP: all `01 01`, incremental `01 03 01 <N lo> <N hi>` per BLE.md; response parser accepts documented `06 00 <request> <response>` and standard `06 <request> <response>`; response `0x04` and count 0 mean no records.
- GATT: reads serial `0x2A25` (falls back to device address), enables `0x2A18` and optional `0x2A34` notifications plus `0x2A52` indication, serializes operations, uses timeouts, retries status 133 with backoff.
- Pairing: Companion Device Manager selection then `createBond()` and wait for bonded state. CDM chooser shows all nearby BLE devices (no name/service filter) and needs Location Services enabled.
- Verified on real meter (Owner): 20-record values and times match; no duplicates after 3 syncs; bond survives reboot and sync works after reboot. P1 BLE gate passed.
- Background (P1 finding): `CompanionDeviceService` + WorkManager presence sync did not run without opening the app on the Owner phone (Owner verified).
- Background hybrid (Owner verified on real meter/phone): a foreground service with type `connectedDevice` and a persistent low-importance notification keeps one GATT connection open after `prepare()` (measurement/context notifications plus RACP indication). On connect it runs a catch-up RACP sync, records live measurement notifications into Room, re-runs the catch-up RACP sync every 30s on the live link as a fallback, and reconnects with 15-60s backoff when the link drops or the catch-up fails. It starts on boot, app start, after pairing, and from the existing CDM trigger; manual sync and CDM worker reuse the live session through `MeterGattGate`. Owner verified swipe-away, reboot, in-app time, Owner notification, and Viewer push. The 30s catch-up fallback is UNVERIFIED on the real meter. Force-stop and OEM battery killers can still stop it.

## Phase 0 throwaway scanner

- Debug screen button "List GATT services" connects to the paired meter, discovers GATT, and displays service/characteristic UUIDs in short form (`0x1808`) or full form for custom UUIDs.
- Expected: `Service 0x1808` is present. Gate still needs Owner nRF Connect check, bonding result, and both phones' Android versions.
