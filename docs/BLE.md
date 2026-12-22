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
- Values are IEEE-11073 SFLOAT; handle NaN/NRes/infinity. kg/L x 100000 = mg/dL.
- Exclude control solution (sample type 10) from statistics and alerts.
- Out-of-range HI/LO encoding and clock/memory reset behavior: find out and document.
- Parser is pure Kotlin with unit tests from captured, anonymized packets.
- Serialize GATT operations; timeouts; retry status 133 with backoff; meter must be awake.
