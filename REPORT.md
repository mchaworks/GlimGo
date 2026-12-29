# GlimGo Phase 1.19: final report

**Status: not compiled, not tested.** No Android SDK, Gradle or Kotlin compiler was available. Treat every item below as unverified.

## 1. Architecture
- Activity type (`Trip.type`, values unchanged) is separate from vehicle type (`Vehicle.car`). Trips carry `vehicleId`.

## 2. Home
- All-activity weekly chart, three category tiles, recent activity, per-vehicle fuel estimates, "Mulai aktivitas".

## 3. Sports
- Sports/Touring picker, elevation gain while recording, no fuel controls, statistics for running, cycling, walking and hiking.

## 4. Motorcycle and car touring
- Vehicle chosen per recording; car routes use car routing; motorcycle and car statistics are separate.

## 5. Vehicle management
- Add, edit, default, soft delete, per-vehicle history and fuel estimates.

## 6. Data migration
- The old motorcycle profile becomes vehicle `legacy`.
- Old recorded (not imported) touring trips are linked to it once; `trips.pre-vehicle.bak` keeps the earlier file.
- New JSON field `vi`; existing fields are unchanged. Backup/restore includes vehicles.

## 7. Files
- New: `Vehicle.kt`, `ActivityTest.kt`, `FixTest.kt`, `MigrationTest.kt`, `REPORT.md`.
- Changed: `Gps.kt`, `GasScreen.kt`, `Picker.kt`, `Hero.kt`, `Screens.kt`, `MainActivity.kt`, `Stats.kt`, `Dashboard.kt`, `Import.kt`, `Tools.kt`, and the file holding `ShapeIcon`.

## 8. Tests
- Executed: **none**. Unit tests, compilation, debug and release builds are all pending.
- Run: `gradle testDebugUnitTest assembleDebug assembleRelease` (the project has no `gradlew`; Android Studio also works).
- Release is signed with the debug key, so it is not suitable for store publishing.

Manual checks on a device:
- Record a run, a motorcycle tour and a car tour.
- Pause, resume, then force-stop and reopen mid-recording.
- Add two vehicles, delete one, open its old trip.
- Install over the old version and confirm history, routes and profile.
- Sync Health Connect twice and confirm no duplicates.
- Back up, reinstall, restore.
- Check Home on a small screen with large font.

## 9. Remaining limitations
- Map lifecycle and navigation route progress were not audited.
- Setup, intro and sharing screens were not reviewed for motorcycle-first wording.
- Fuel cost uses the current price for old trips.
- Vehicle history rows cannot be tapped.
- Remaining range depends on tapping "Tangki baru diisi penuh".
- `Climb.reset()` keeps total gain, so the reported resume bug was not reproduced by code reading.
