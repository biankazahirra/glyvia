# Progress
Current phase: P6 meter time fix implemented; live gate pending reinstall and retest
Done: P5 alerts; P6 reading notifications, background meter foreground service, Owner local notifications for fresh manual/meter readings, Viewer FCM for low/normal/very_high.
Verified: Edge decision tests 10/10; parser unit tests including real packet UTC+423 offset; Room migration 2->3 converts existing meter_time rows; debug APK build pass. Migration/RLS SQL not run locally.
Unverified: live two-phone P6 gate; foreground BLE behavior on real meter/phone after swipe-away/reboot; force-stop/OEM limits remain.
Next: Owner installs rebuilt APK; existing local meter rows corrected by migration 2->3; test new meter reading for in-app time, Owner notification, Viewer push.
Decisions: parser adds meter Time Offset to UTC Date Time; fresh means <=30 min; FCM data-only; persistent service notification has no glucose value.
