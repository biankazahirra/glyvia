# Progress
Current phase: P2 (offline build done; awaiting Owner UI approval on phone)
Done: Room v1 schema + exported schema + seeds; Plus Jakarta Sans + dark theme; Connect meter/GATT debug; Home; Log insulin with presets, duplicate confirm, edit/void audit; carbs/ketone/note/HbA1c; low glucose 15g flow + 15 min notification timer; glucose/basal reminders; History chart/stats/time-of-day, editable targets, CSV/PDF export.
Verified: unit tests (37) and debug APK build pass. No phone or emulator attached, so no screenshots or on-device UI check.
Unverified: UI on phone at 100%/200% font and dark theme, low flow timer notification on hardware, reminders on hardware, Owner UI approval; all P1 real-meter checks remain UNVERIFIED.
Open issues: P1 gate still pending; Contact Viewer uses SMS chooser placeholder until sharing phase; notice P0/P1 metering checks need Owner with phone + meter.
Decisions: Room 2.8.5 + KSP 2.3.16; Vico 3.0.3; ReminderScheduler uses AlarmManager + SharedPreferences; manual readings/doses/events support edit + audit and void only, meter readings remain immutable.
