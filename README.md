# FitTrack

FitTrack is a standalone Android fitness tracker. It counts the steps of the day from the
phone's built-in step counter, estimates the burned calories from those steps, keeps the
approved weekly bodyweight workout, and records the completion of every exercise for each
calendar date. Everything is stored on the device: there is no account, no server, no
advertising and no telemetry.

## What it does

- **Daily steps and calories** — reads `TYPE_STEP_COUNTER` and estimates calories at
  `0.035 kcal` per step. The daily goal is chosen during setup (4,000 / 6,000 / 8,000 /
  10,000) and can be changed later in Settings.
- **Weekly schedule** — the approved bodyweight plan (Monday Push / Core, Tuesday Pull / Core,
  Wednesday Legs, Thursday Walking / Mobility, Friday Full Body, Saturday Skill / Core /
  Static Holds, Sunday Full Rest). The user may turn any workout day into a rest day;
  Sunday is always a full rest day.
- **Exercise completion** — every exercise is checked off per calendar date. A check-off on an
  earlier date only changes that date, survives restarts and can be undone.
- **Day classification** — `COMPLETED`, `PENDING`, `MISSED`, `TRACKING_GAP`, `FUTURE` and
  `OUTSIDE_HISTORY` are derived from the stored steps, the tracking status, the date and the
  schedule.
- **Streaks** — the current streak is derived from the days; the longest streak is a permanent
  high-water mark that never decreases, also after a goal change or a historical edit.
- **History** — the Week screen shows the current week. Every date opens its own dashboard
  inside the Week section, and Back returns to the week overview.

## Architecture

```
MainActivity (Compose)
  └── MainViewModel ──── FitTrackUiState ──── Today / Week / Settings screens
        │                 (derived day states, streaks, week plan)
        ├── StepRepository ── Room (AppDatabase)
        │      ├── daily_activity        steps, tracking status, day type override
        │      ├── exercise_completion   one row per date and exercise
        │      ├── sensor_state           step counter baseline of this device
        │      ├── weekly_schedule        exercise or rest per weekday
        │      └── tracking_session       was tracking expected to be running
        └── SettingsStore ── DataStore (goal, streaks, history start, boundaries)

StepTrackingService (foreground service, type health)
  ├── AndroidStepSensorSource ── TYPE_STEP_COUNTER
  ├── StepEventProcessor ── single consumer, FIFO, one read-decide-write cycle
  ├── StepAccumulator ── baseline, delta, counter reset decision
  └── BootReceiver ── restart tracking after a reboot or an app update
```

| Component | File | Responsibility |
| --- | --- | --- |
| `MainActivity` | `app/src/main/java/com/fittrack/app/MainActivity.kt` | Compose entry point, permissions, service start |
| `MainViewModel` | `app/src/main/java/com/fittrack/app/ui/MainViewModel.kt` | Combines storage into the UI state, owns the mutations |
| `FitTrackStateBuilder` | `app/src/main/java/com/fittrack/app/domain/FitTrackState.kt` | Builds the day state that every screen renders |
| `StepRepository` | `app/src/main/java/com/fittrack/app/data/StepRepository.kt` | All Room writes and reads |
| `SettingsStore` | `app/src/main/java/com/fittrack/app/data/SettingsStore.kt` | DataStore preferences, keeps the last known good values |
| `StepTrackingService` | `app/src/main/java/com/fittrack/app/tracking/StepTrackingService.kt` | Foreground service that owns the sensor listener |
| `StepEventProcessor` | `app/src/main/java/com/fittrack/app/tracking/StepEventProcessor.kt` | Serialises sensor events so no delta is counted twice |
| `StepAccumulator` | `app/src/main/java/com/fittrack/app/tracking/StepAccumulator.kt` | Turns two counter readings into a step delta |
| `StatusDerivation` | `app/src/main/java/com/fittrack/app/domain/StatusDerivation.kt` | Day classification |
| `StreakCalculator` | `app/src/main/java/com/fittrack/app/domain/StreakCalculator.kt` | Current and longest streak |
| `DayCompletionPolicy` | `app/src/main/java/com/fittrack/app/domain/ExerciseCompletion.kt` | Step goal plus exercise rules per day |
| `Attribution` | `app/src/main/java/com/fittrack/app/tracking/Attribution.kt` | Maps sensor timestamps to calendar dates |
| `TrackingAvailability` | `app/src/main/java/com/fittrack/app/tracking/TrackingAvailability.kt` | Classifies the days around a tracking outage |
| `FitTrackMigrations` | `app/src/main/java/com/fittrack/app/data/FitTrackMigrations.kt` | Room migrations 1 → 4 |

## How step tracking works

1. `StepTrackingService` is a foreground service with the `health` type. It starts when the
   app is opened with the activity permission and after a reboot through `BootReceiver`.
2. `AndroidStepSensorSource` registers `TYPE_STEP_COUNTER`. The sensor reports the number of
   steps since the device booted, so the app stores a baseline and adds the difference between
   two readings.
3. `StepEventProcessor` owns the baseline. The sensor callback only queues a reading and one
   consumer applies the readings in order, so two readings can never share a baseline and a
   delta can never be counted twice or lost.
4. The baseline is fingerprinted with the device identity (`ANDROID_ID`). A baseline from
   another device, or from a previous boot of the same device, is discarded instead of being
   counted, so a restored backup can never fabricate steps.
5. A counter that moves backwards is treated as a reset: the epoch is rebased and the affected
   day is marked as partially tracked.
6. A heartbeat refreshes the last contact every minute. When the service comes back it
   compares the last contact with the current time and records the days that were not
   observed as tracking gaps instead of missed days.

## How streaks and day classification work

A day is `COMPLETED` when the step goal is reached and, on an exercise day, every prescribed
exercise of that date is checked off. A rest day only needs the step goal and is never
completed automatically.

| Situation | Result |
| --- | --- |
| Steps at or above the goal | `COMPLETED` |
| Today below the goal | `PENDING` |
| Past below the goal, fully tracked | `MISSED` |
| Past below the goal, partially tracked or not observed | `TRACKING_GAP` |
| Future date | `FUTURE` (excluded from streaks) |
| Before the start of the history | `OUTSIDE_HISTORY` |

`MISSED` and `TRACKING_GAP` break a streak, `PENDING` neither extends nor breaks it, and the
day after a break starts a new streak at one. The longest streak is only ever raised.

## How exercise tracking works

Exercise completion lives in its own table with the calendar date as part of the primary key,
so every date keeps its own state and the checks survive restarts and upgrades. The Room v4
migration added the table without backfilling historical rows: days before the exercise
tracking boundary keep the step-only rule, and the first recorded check-off on such a day
opts it into the workout rules.

## Database and migrations

Room schema version 4 with the exported schemas in `app/schemas`. Every schema change ships a
migration and a migration test:

| Version | Change | Migration |
| --- | --- | --- |
| 1 → 2 | classification edits and the weekly schedule | `MIGRATION_1_2` |
| 2 → 3 | the tracking session | `MIGRATION_2_3` |
| 3 → 4 | the exercise completion table | `MIGRATION_3_4` |

`SettingsStore` keeps the last successfully read preferences and replays them when a read
fails, so a transient DataStore error can never reset the goal, the schedule or the setup
state.

## Permissions

| Permission | Why |
| --- | --- |
| `ACTIVITY_RECOGNITION` | Required for the step counter and for the `health` foreground service. Requested at setup, recoverable from Settings. |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_HEALTH` | The tracking service runs as a foreground service so it keeps counting in the background. |
| `RECEIVE_BOOT_COMPLETED` | Restarts tracking after a reboot. |
| `POST_NOTIFICATIONS` | Shows the ongoing tracking notification. Tracking keeps running when it is denied. |

The app declares no `INTERNET` permission and therefore has no network access at all.

## Build

```bash
./gradlew :app:assembleDebug      # debug APK
./gradlew :app:assembleRelease    # signed release APK
```

The release build is signed with the key described in `keystore.properties`, which is never
committed. `keystore.properties` needs `storeFile`, `storePassword`, `keyAlias` and
`keyPassword`; `./gradlew :app:validateReleaseSigning` fails with a readable message when the
configuration is incomplete.

The release APK is written to `app/build/outputs/apk/release/app-release.apk`.

## Test

```bash
./gradlew :app:testDebugUnitTest          # JVM unit tests
./gradlew :app:lintDebug                  # Android lint, warnings are errors
./gradlew :app:validateDebugScreenshotTest# screenshot reference validation
./gradlew :app:assembleDebug :app:assembleRelease
```

The instrumentation tests live in `app/src/androidTest` and need a connected device or an
emulator:

```bash
./gradlew :app:connectedDebugAndroidTest
```

## Install an update without losing data

```bash
adb install -r app/build/outputs/apk/release/app-release.apk
```

`install -r` keeps the application data, so the Room database and the DataStore survive the
update. The release key must stay the same for an update to be accepted; a different key
forces an uninstall and the loss of the history.

## Known limitations

- The step counter only reports a reading when a step happens, so a day without steps has no
  event. The service heartbeat keeps the tracking state alive in that case.
- The step counter resets on reboot. The steps before the reboot cannot be recovered and the
  reboot day is recorded as partially tracked.
- A backup restores the step counter baseline of the old device. It is discarded on the new
  device, so the history of the restored days is kept but no steps are invented for them.
- The release build is not minified (R8 stays off) so that the exact build can be verified on
  the device.
- The app shows the current week only. Earlier weeks are reached through the day overview of
  the current week.

## Release procedure

See `docs/RELEASE_CHECKLIST.md` for the checklist and `docs/V1_RELEASE_HANDOVER.md` for the
state of the v1 release.
