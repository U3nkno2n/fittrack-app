# FitTrack architecture

How FitTrack is built: the layers, the components and the pipeline that turns a sensor reading
into a completed day.

- [Layers](#layers)
- [The tracking pipeline](#the-tracking-pipeline)
- [The day pipeline](#the-day-pipeline)
- [Components](#components)
- [Storage](#storage)
- [Database and migrations](#database-and-migrations)

Related documents: [Features](FEATURES.md) · [Workout plans](WORKOUT_PLANS.md) ·
[Privacy](PRIVACY.md) · [Building](BUILDING.md)

## Layers

FitTrack is a single-module Kotlin application with Jetpack Compose. There is no network layer and
no dependency injection framework: the wiring is explicit and lives in `MainActivity` and
`MainViewModel`.

```text
MainActivity (Compose)
  └── MainViewModel ──── FitTrackUiState ──── Today / Week / Settings screens
        │                 (derived day states, streaks, week plan)
        ├── StepRepository ── Room (AppDatabase)
        │      ├── daily_activity        steps, tracking status, day type override
        │      ├── exercise_completion   one row per date and exercise
        │      ├── sensor_state           step counter baseline of this device
        │      ├── weekly_schedule        the legacy fallback of the built-in programme
        │      └── tracking_session       was tracking expected to be running
        ├── WorkoutPlanRepository ── Room (AppDatabase)
        │      ├── workout_plan / workout_plan_version   the plan and its versions
        │      ├── workout_plan_day / workout_plan_exercise
        │      ├── workout_plan_progression              week to week changes
        │      ├── pending_workout_submission            the plans waiting for approval
        │      └── workout_snapshot(_exercise)           the plan of a finished day
        └── SettingsStore ── DataStore (goal, streaks, history start, boundaries)

StepTrackingService (foreground service, type health)
  ├── AndroidStepSensorSource ── TYPE_STEP_COUNTER
  ├── StepEventProcessor ── single consumer, FIFO, one read-decide-write cycle
  ├── StepAccumulator ── baseline, delta, counter reset decision
  └── BootReceiver ── restart tracking after a reboot or an app update
```

## The tracking pipeline

```mermaid
flowchart TD
    counter["Hardware step counter (TYPE_STEP_COUNTER)"] --> callback["Sensor callback: queue the reading"]
    callback --> processor["StepEventProcessor: one consumer, FIFO order"]
    processor --> accumulator["StepAccumulator: baseline, delta, reset decision"]
    accumulator --> activity[("Room: daily_activity")]
    accumulator --> sensorState[("Room: sensor_state and device fingerprint")]
    service["StepTrackingService (foreground service, health)"] --> callback
    service --> heartbeat["Heartbeat: refresh the last contact every minute"]
    reboot["BootReceiver"] --> service
    heartbeat --> availability["TrackingAvailability: gaps for the days that were not observed"]
    availability --> activity
```

The sensor callback never writes. It only queues a reading, and a single consumer applies the
readings in order. That is what keeps two readings from sharing a baseline and a delta from being
counted twice or lost.

The baseline is fingerprinted with the device identity (`ANDROID_ID`). A baseline of another
device, or of a previous boot of the same device, is discarded instead of being counted.

## The day pipeline

```mermaid
flowchart TD
    records["Day records, exercise rows and the plan catalogue"] --> resolver["WorkoutPlanResolver: the plan of a date"]
    settings["SettingsStore: goal, history start, exercise tracking boundary"] --> policy["DayCompletionPolicy"]
    resolver --> policy
    records --> policy
    policy --> status["StatusDerivation: COMPLETED, PENDING, MISSED, TRACKING_GAP, FUTURE, OUTSIDE_HISTORY"]
    status --> streaks["StreakCalculator: current streak and longest streak"]
    streaks --> composer["FitTrackStateComposer: the state of the screens"]
    resolver --> composer
    status --> composer
    composer --> ui["FitTrackUiState: Today, Week, Settings"]
```

- `WorkoutPlanResolver` decides which workout a date prescribes. A stored snapshot of a finished
  day always wins for that day, a stored plan version wins for every date it covers, and the
  legacy programme of the v1 installation decides the dates that no version covers.
- `DayCompletionPolicy` combines the step goal with the workout of the date.
- `StatusDerivation` derives the status of a day, and `StreakCalculator` derives the current and
  the longest streak from the same records.
- `FitTrackStateComposer` is a pure function that turns the stored data into the state of the
  screens, so the rules can be tested without a device.

## Components

| Component | File | Responsibility |
| --- | --- | --- |
| `MainActivity` | `app/src/main/java/com/fittrack/app/MainActivity.kt` | Compose entry point, permissions, service start, plan import |
| `MainViewModel` | `app/src/main/java/com/fittrack/app/ui/MainViewModel.kt` | Combines storage into the UI state, owns the mutations |
| `FitTrackStateBuilder` | `app/src/main/java/com/fittrack/app/domain/FitTrackState.kt` | Builds the day state that every screen renders |
| `FitTrackStateComposer` | `app/src/main/java/com/fittrack/app/ui/FitTrackStateComposer.kt` | Pure function that turns the stored data into the UI state |
| `StepRepository` | `app/src/main/java/com/fittrack/app/data/StepRepository.kt` | All Room writes and reads |
| `WorkoutPlanRepository` | `app/src/main/java/com/fittrack/app/data/WorkoutPlanRepository.kt` | Imports, approves, versions and resolves the workout plans |
| `WorkoutPlanJson` | `app/src/main/java/com/fittrack/app/domain/WorkoutPlanJson.kt` | The plan document format: validation and canonical output |
| `WorkoutPlanEditor` | `app/src/main/java/com/fittrack/app/domain/WorkoutPlanEditor.kt` | The pure edits of the plan editor |
| `WorkoutPlanTimeline` | `app/src/main/java/com/fittrack/app/domain/WorkoutPlanTimeline.kt` | The effective dates of the plan versions |
| `WorkoutPlanResolver` | `app/src/main/java/com/fittrack/app/domain/WorkoutPlanResolution.kt` | Resolves the plan of a date and the active version |
| `WorkoutPlanApproval` | `app/src/main/java/com/fittrack/app/domain/WorkoutPlanApproval.kt` | The decision that approves or rejects a submission |
| `ExerciseActivityCalculator` | `app/src/main/java/com/fittrack/app/domain/ExerciseActivity.kt` | The training activity of the last weeks |
| `SharedDocumentStore` | `app/src/main/java/com/fittrack/app/SharedDocumentStore.kt` | The plan files that another app shares with FitTrack |
| `SettingsStore` | `app/src/main/java/com/fittrack/app/data/SettingsStore.kt` | DataStore preferences, keeps the last known good values |
| `StepTrackingService` | `app/src/main/java/com/fittrack/app/tracking/StepTrackingService.kt` | Foreground service that owns the sensor listener |
| `StepEventProcessor` | `app/src/main/java/com/fittrack/app/tracking/StepEventProcessor.kt` | Serialises sensor events so no delta is counted twice |
| `StepAccumulator` | `app/src/main/java/com/fittrack/app/tracking/StepAccumulator.kt` | Turns two counter readings into a step delta |
| `StatusDerivation` | `app/src/main/java/com/fittrack/app/domain/StatusDerivation.kt` | Day classification |
| `StreakCalculator` | `app/src/main/java/com/fittrack/app/domain/StreakCalculator.kt` | Current and longest streak |
| `DayCompletionPolicy` | `app/src/main/java/com/fittrack/app/domain/ExerciseCompletion.kt` | Step goal plus exercise rules per day |
| `Attribution` | `app/src/main/java/com/fittrack/app/tracking/Attribution.kt` | Maps sensor timestamps to calendar dates |
| `TrackingAvailability` | `app/src/main/java/com/fittrack/app/tracking/TrackingAvailability.kt` | Classifies the days around a tracking outage |
| `FitTrackMigrations` | `app/src/main/java/com/fittrack/app/data/FitTrackMigrations.kt` | Room migrations 1 → 6 |

## Storage

FitTrack keeps two stores, both on the device:

- **Room** (`fittrack.db`) holds the daily activity, the exercise check-offs, the step counter
  baseline, the tracking session, the workout plans with their versions and the snapshots of the
  finished days.
- **DataStore** (`fittrack_settings.preferences_pb`) holds the preferences: the daily goal, the
  current and the longest streak, the start of the history, the exercise tracking boundary and the
  device identity of the step counter baseline.

`SettingsStore` keeps the last successfully read preferences and replays them when a read fails,
so a transient DataStore error can never reset the goal or the setup state.

The backup rules list exactly what is backed up: the Room database and the settings store. See
[Privacy](PRIVACY.md).

## Database and migrations

Room schema version 6 with the exported schemas in `app/schemas`. Every schema change ships a
migration and a migration test:

| Version | Change | Migration |
| --- | --- | --- |
| 1 → 2 | classification edits and the weekly schedule | `MIGRATION_1_2` |
| 2 → 3 | the tracking session | `MIGRATION_2_3` |
| 3 → 4 | the exercise completion table | `MIGRATION_3_4` |
| 4 → 5 | the workout plan tables, the pending submissions and the day snapshots | `MIGRATION_4_5` |
| 5 → 6 | the content hash of a waiting submission with a unique index | `MIGRATION_5_6` |

The migration adds the new tables and keeps every existing row. It never backfills a plan for
a historical day, so the days before the first approval keep the built-in programme. The
migration to version 6 removes older duplicates of a waiting submission before the unique
index is created, so the same document can never wait twice.

The chain of the migrations is verified against the exported schemas with
`python3 scripts/verify-room-migration.py`. See [Building](BUILDING.md).
