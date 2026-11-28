# FitTrack v1 release handover

Status: **READY WITH DOCUMENTED LIMITATIONS** — the automated verification and the signed
release build are complete, the physical device verification on the Nothing A015 is still
open. See *Physical device testing* below.

Release identity:

| | |
| --- | --- |
| Application ID | `com.fittrack.app` |
| Application name | FitTrack |
| Version name | `1.0.0` |
| Version code | `1` |
| Min SDK | 29 (Android 10) |
| Target SDK | 36 (Android 16) |
| Release APK | `app/build/outputs/apk/release/app-release.apk` |
| Release APK size | 25,868,941 bytes |
| Release APK SHA-256 | `478a02ca7618b221238904c61ec9c2c95ed215e4001abdfc8136e244f56a0ec3` |
| Signing certificate (SHA-256) | `979fe9795e0a0674df63837c18b98b5537482c597f017d708819a65e3d61a9d3` |

## 1. Verified functionality

Everything in this section is covered by a passing automated check in this repository.

| Area | What is verified | Evidence |
| --- | --- | --- |
| Step accounting | Sensor readings are applied in order, deltas are never counted twice or lost, and the store is never written concurrently | `StepEventProcessorTest`, `StepAccumulatorTest` |
| Counter resets | A counter that moves backwards rebases the epoch and marks the affected day as partially tracked | `StepAccumulatorTest`, `StepEventProcessorTest` |
| Device specific baselines | A baseline of another device or of a previous boot is discarded, so a restored backup cannot fabricate steps | `SensorBaselineTest` |
| Tracking gaps | The days after the last service contact are recorded as unobserved instead of missed days, and recorded steps are never overwritten | `TrackingAvailabilityTest`, `RoomPersistenceTest` (instrumentation) |
| Day classification | Completed, pending, missed, tracking gap, future and outside history follow the product rules | `StatusDerivationTest`, `DayCompletionPolicyTest` |
| Streaks | The current streak is derived, pending days neither extend nor break it, and the longest streak never decreases | `StreakCalculatorTest`, `SettingsStorePersistenceTest` (instrumentation) |
| Exercise completion | Every exercise is stored per calendar date, can be undone and survives a database reopen | `ExerciseCompletionTest`, `RoomPersistenceTest` (instrumentation) |
| Weekly schedule | The approved bodyweight plan is complete and the schedule stays editable; Sunday is always a full rest day | `BodyweightWorkoutScheduleTest`, `WeeklyScheduleTest`, `ScheduleSelectionTest` |
| Historical navigation | Selecting a date opens its own dashboard inside the Week section, keeps the Today snapshot independent and leaves the stored streak untouched | `HistoricalNavigationTest` (instrumentation) |
| Room migrations | The migrations from version 1, 2 and 3 preserve the existing data without fabricating exercise completion | `MigrationTest` (instrumentation) |
| DataStore recovery | A failed read keeps the last known settings, and the setup state, goal, history start and boundaries are written only once | `SettingsStoreFallbackTest`, `SettingsStorePersistenceTest` (instrumentation) |
| Service startup | The foreground promotion is guarded, the service stops before the platform deadline and does not ask for a restart when it cannot track | `ForegroundPromotionTest`, `TrackingShutdownTest` |
| Accessibility | Every text colour reaches the WCAG AA contrast ratio, interactive targets are at least 48 dp and the opening animation honours the reduced motion setting | `TrailColorsContrastTest`, `MotionPreferenceTest` |
| Release build | The release APK builds, is signed with the existing certificate, is zip aligned and contains no test or debug only dependency | `apksigner verify`, `aapt2 dump`, dex inspection |

## 2. Automated-test-only functionality

These parts are implemented and covered by automated tests, but they have not been exercised on
the physical phone yet:

- The Room migrations from version 1, 2 and 3 on a real device.
- The exercise completion persistence over a database reopen on a real device.
- The Compose UI test `TrailUiTest` and the navigation behaviour it drives.
- The tracking restart behaviour after an unclean service end on a real device.

## 3. Physical-device-tested functionality

**Pending.** The target phone (Nothing A015, Android 16, SDK 36) was not connected while this
release was prepared, so no device claim is made here. The plan is in
`docs/RELEASE_CHECKLIST.md`; every step needs the explicit approval of the user before the
APK is installed or the device is changed.

## 4. Unverified functionality

- The behaviour on the Nothing A015 itself: sensor accuracy of the device, the battery impact
  of the foreground service and the exact notification appearance.
- The behaviour after a real reboot of the phone.
- The behaviour of the service after the process is killed by the system.
- A restored backup on a second device.

## 5. Known limitations

- **Step readings only arrive with a step.** A day without steps produces no sensor event.
  The service heartbeat keeps the tracking state alive so that such a day is not mistaken for
  an outage.
- **The step counter resets on reboot.** The steps before the reboot cannot be recovered and
  the reboot day is recorded as partially tracked.
- **A restored backup keeps the history but not the baseline.** The baseline of the old device
  is discarded on the new device, so no steps are invented for the restored days.
- **The release build is not minified.** R8 stays off so the exact build that is verified on
  the device is the build that is shipped. The APK is therefore larger than necessary.
- **Only the current week is listed.** Earlier weeks are not browsable; the history is
  reached through the day overview of the current week.
- **A broken DataStore leaves the app without a usable state.** The settings store falls back
  to the last known good values, but if the very first read and the first write both fail the
  app cannot show a usable screen.
- **The bottom navigation bar uses a fixed content offset.** At very large system font sizes
  the last line of a scrollable screen can sit close to the navigation bar.

## 6. Future optional improvements

None of these are needed for normal operation and none were started:

- Week navigation for earlier and later weeks.
- A dedicated export of the history.
- Minified release builds with a verified device pass.
- Per-exercise notes or a training log.

## 7. Installation

```bash
adb install -r app/build/outputs/apk/release/app-release.apk
```

`install -r` keeps the application data, so the Room database and the DataStore survive the
update. The release key must stay the same for an update to be accepted; a different key
forces an uninstall and the loss of the history.

The checksum of the release artifact is recorded in `docs/AUTONOMOUS_COMPLETION_PROGRESS.md`.
