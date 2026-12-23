# Features (v1)

## F1 Meter
Pair Accu-Chek Instant, import history, fetch new records, reconnect, clear errors. While paired, the Owner app keeps the meter connection active in a foreground service so new readings can arrive with the app closed. Manual glucose entry as fallback, visibly marked "manual".

## F2 Insulin
Editable pen presets. Seed: Levemir (basal; discontinued end of 2026, archivable), Sansulin Log-G (basal, inactive), Sansulin Rapid (bolus). Fields: units (step 1 or 0.5 per pen), purpose (meal, correction, both), time (default now), optional linked reading.
- One active basal. Switching records the date and marks charts.
- Confirm on possible duplicate (basal already logged today; bolus within 15 min).
- Edit/void keeps history. Priming units are not logged.
- Home shows last basal and last bolus separately.

## F3 Carbs and context
Carb grams, tags: before meal, after meal, bedtime, exercise, sick, symptoms. Ketone entry (value, blood or urine). Free note.

## F4 Low glucose flow
Reading < 70 mg/dL: show "take 15 g fast carbs", start 15 min timer with notification, ask for a recheck, repeat while still low. Text: if the person cannot swallow or is unconscious, give nothing by mouth; use glucagon and call emergency services. Button to contact Viewer.

## F5 Reminders
Glucose checks and basal dose; basal reminder clears once logged.

## F6 Sharing
Owner invites Viewer by one-time code; can revoke. Viewer sees readings, insulin, carbs, data age and an emergency card. Notes are shared only if marked shared.

## F7 Reading notifications
Notify both Owner and Viewer for every new fresh reading (manual or meter): low (<70 or meter LO), normal, and very high (>250 configurable or meter HI). Low and very high use the urgent channel; normal uses the readings channel. Notification text shows source and measured value (or LO/HI), including on the lock screen when system settings allow. Records older than 30 min at sync time are listed, not notified. Owner is told when sync fails.

## F8 History and reports
Day/week/month chart, average, check count, low count, time-of-day view. Lab HbA1c entry. PDF and CSV export.

Targets are editable per time of day. Initial defaults 80-130 before meals, <180 after: confirm with a clinician.

## Out of scope
Bolus calculator, estimated HbA1c, time in range, meal photos, gamification, AI prediction, iOS.

## Known limit (show in onboarding and Viewer)
Fingerstick data cannot detect lows between checks or during sleep.

## Proposed extras (NOT approved; do not build)
- "I treated it" button that updates the Viewer.
- Test strip and insulin stock reminders.
- mySugr CSV import.
- Encrypted full backup and restore.
- Home screen widget.
- Sick-day checklist written by the clinician.
- CGM support.
