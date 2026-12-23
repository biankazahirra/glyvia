# Progress
Current phase: P6 complete; live gate passed on Owner and Viewer phones
Done: P5 alerts; P6 reading notifications, background meter foreground service, Owner local notifications for fresh manual/meter readings, Viewer FCM for low/normal/very_high, meter time offset fix and Room migration 2->3. UI P0: Glyvia launcher/notification mark, light/dark splash, status-consistent header color, Viewer emergency card neutral unless low, rememberSaveable main forms. Copy pass: warmer, plainer English across screens, notifications and errors.
Verified: Edge decision tests 10/10; parser tests including real packet UTC+423 offset; debug APK build; Owner-verified two-phone gate: in-app time, Owner notification, Viewer push with value/source, lock screen, swipe-away, reboot. Migration/RLS SQL not run locally.
Unverified: none for P6 gate; force-stop/OEM battery killer limits remain platform behavior. UI P0 not yet checked on device (launcher/splash render, rotation restore).
Next: stop and wait for next Owner instruction.
Decisions: parser adds meter Time Offset to UTC Date Time; fresh means <=30 min; FCM data-only; persistent service notification has no glucose value.
