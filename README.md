# FitTrack

FitTrack is a standalone Android fitness tracker. It counts the steps of the day from the
phone's built-in step counter, estimates the burned calories from those steps, keeps the
approved weekly bodyweight workout, and records the completion of every exercise for each
calendar date. Since version 1.1 it also imports own workout plans as JSON, approves them
before they start, keeps every plan version with its effective date and shows the training
activity of the last 26 weeks. Everything is stored on the device: there is no account, no
server, no advertising and no telemetry.

## What it does

- **Daily steps and calories** — reads `TYPE_STEP_COUNTER` and estimates calories at
  `0.035 kcal` per step. The daily goal is chosen during setup (4,000 / 6,000 / 8,000 /
  10,000) and can be changed later in Settings.
- **Weekly schedule** — the approved workout plan is the only schedule of the app. The built-in
  bodyweight programme (Monday Push / Core, Tuesday Pull / Core, Wednesday Legs, Thursday Walking /
  Mobility, Friday Full Body, Saturday Skill / Core / Static Holds, Sunday Full Rest) is the plan
  of a new installation and stays in use until a plan of the user is approved. There is no second,
  manual schedule that could contradict the plan.
- **Own workout plans** — a plan describes all seven weekdays with their own name, type
  (exercise or rest) and exercises with sets, repetitions or a duration, a rest time and an
  optional progression between the programme weeks. A weekday that a plan does not define is an
  error and not a rest day, so an incomplete plan can never hide a training day. The built-in plan
  stays available until a plan is approved.
- **Plan import** — a plan file is picked from the device with the system file picker, or
  shared into FitTrack from another app. The document is validated completely; every problem
  of the document is reported at once.
- **Plan export** — the active plan is written as a JSON file into a location that the user
  chooses with the system file picker. An exported file is always a valid plan document, so it
  can be imported again.
- **Approval before use** — an imported plan waits as a pending submission. The user reviews
  it, approves it with an effective start date or rejects it. A plan that is not approved
  never changes a single day. A document that could not be read can be removed.
- **Effective dates and versions** — every approval stores a new version with its own
  effective start and end date. A day always uses the plan that was effective on that day, so
  an approval never rewrites the past.
- **Training activity** — the activity screen shows the last 26 weeks as a heatmap with the
  prescribed and the completed exercises, the completion rate and the number of workouts.
- **Exercise completion** — every exercise is checked off per calendar date. A check-off on an
  earlier date only changes that date, survives restarts and can be undone.
- **Day classification** — `COMPLETED`, `PENDING`, `MISSED`, `TRACKING_GAP`, `FUTURE` and
  `OUTSIDE_HISTORY` are derived from the stored steps, the tracking status, the date and the
  plan of that date.
- **Streaks** — the current streak is derived from the days; the longest streak is a permanent
  high-water mark that never decreases, also after a goal change or a historical edit.
- **History** — the Week screen shows the current week as a read-only history. Every date opens
  its own dashboard inside the Week section, and Back returns to the week overview.

## Architecture

```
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

## How workout plans work

A plan file is a JSON document with a fixed format. It is rejected as a whole when the format
identifier or the schema version does not match, when a required member is missing, when a
value has the wrong type or when the programme is inconsistent. A document that does not define
all seven weekdays is rejected as well. Unknown members are rejected instead of being dropped,
so an import can never lose data silently.

```json
{
  "format": "fittrack-workout",
  "version": 1,
  "plan": {
    "name": "Push / Pull",
    "description": "Four days a week",
    "durationWeeks": 8,
    "days": [
      {
        "day": "MONDAY",
        "name": "Push",
        "type": "EXERCISE",
        "exercises": [
          {
            "id": "push-ups",
            "name": "Push-ups",
            "sets": 3,
            "reps": 12,
            "restSeconds": 60,
            "order": 1,
            "progression": [{ "fromWeek": 1, "toWeek": 8, "reps": 16 }]
          }
        ]
      },
      { "day": "TUESDAY", "name": "Pull", "type": "EXERCISE",
        "exercises": [
          { "id": "pull-ups", "name": "Pull-ups", "sets": 3, "reps": 8, "order": 1 }
        ] },
      { "day": "WEDNESDAY", "name": "Legs", "type": "EXERCISE",
        "exercises": [
          { "id": "squats", "name": "Bodyweight squats", "sets": 3, "reps": 15, "order": 1 }
        ] },
      { "day": "THURSDAY", "name": "Mobility", "type": "REST", "exercises": [] },
      { "day": "FRIDAY", "name": "Full Body", "type": "EXERCISE",
        "exercises": [
          { "id": "burpees", "name": "Burpees", "sets": 3, "reps": 10, "order": 1 }
        ] },
      { "day": "SATURDAY", "name": "Skill", "type": "EXERCISE",
        "exercises": [
          { "id": "handstands", "name": "Handstand holds", "sets": 3, "durationSeconds": 30, "order": 1 }
        ] },
      { "day": "SUNDAY", "name": "Full Rest", "type": "REST", "exercises": [] }
    ]
  }
}
```

The weekday of a day is the member `day`, the target of an exercise is `reps` or
`durationSeconds`, and a plan that does not describe all seven weekdays is rejected. The
`order` of an exercise is one based in the document. A plan is imported through the system
file picker or through the share sheet of another app; both routes end in the same submission
pipeline. The active plan is exported through the same system file picker, and the written file
is a document of the same format.

| Step | What happens |
| --- | --- |
| Import | The document is validated. A valid plan becomes a pending submission, an invalid one is reported with every problem of the document. |
| Review | The pending submission shows the plan, its days and its exercises. It can be rejected, or approved with an effective start date. A document that could not be read can be removed. |
| Approval | A new plan version is stored with its effective start and end date. The previous version keeps the days before that date. |
| Use | A date resolves to the version that was effective on that date. A date before the first approval keeps the built-in programme. |
| History | The plan of a finished day is captured as a snapshot, so a later approval cannot change what that day prescribed. |

The daily step goal applies to every calendar day, including the rest days of a plan. On an
exercise day of a plan the step goal and every prescribed exercise of that date have to be
reached; on a rest day the step goal is enough. The resolver never forces a weekday to a rest
day: only the built-in programme keeps its Sunday full rest day, a custom plan may prescribe
Sunday exercises and may prescribe a Sunday rest day.

### One plan, one schedule

The plan of a date is the only schedule of that date:

- A date that a stored plan version covers is decided by that version. The legacy weekly
  schedule and a stored day override can never change what an imported plan prescribes.
- A date before the first approval is decided by the legacy weekly schedule of the built-in
  programme, so the history of the v1 installation keeps working unchanged.
- The built-in programme is a plan like every other plan. Its Sunday full rest day is data of
  the programme and not a rule that lives outside of it.
- A version that was stored before the rule that every plan defines all seven weekdays keeps the
  rest day that it always had, and the app reports the missing weekday on the plan screen
  instead of hiding it.
- There is no manual schedule in the app. The setup asks for the step goal and the permission,
  and the Week screen shows the plan of every date as a read-only history.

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

`SettingsStore` keeps the last successfully read preferences and replays them when a read
fails, so a transient DataStore error can never reset the goal or the setup state.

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

The JVM suite covers the domain rules, the Room migrations, the repositories and the Compose
screens. The screens run with Robolectric, so they need no device. The migration chain is
verified statically as well:

```bash
python3 scripts/verify-room-migration.py
```

The script rebuilds every old schema from the exported schemas, applies the migration
statements that the Kotlin source really runs and compares the result with the exported schema
of the new version. It also checks that the existing rows survive, that no foreign key is
broken, that no unique index holds a duplicate and that the duplicate cleanup of a migration
really removes the older rows. It exits with a non-zero status when a check fails, so it runs
in the continuous integration as well.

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
- An imported plan is only used from its effective start date. The days before that date keep
  the built-in programme, and they are never filled in from the imported plan.
- A plan version that was stored before the rule that every plan defines all seven weekdays
  keeps its old rest days for the missing weekdays. The plan screen reports the missing weekday,
  and a new version of that plan defines every weekday.

## Release procedure

See `docs/RELEASE_CHECKLIST.md` for the checklist, `docs/V1_RELEASE_HANDOVER.md` for the
state of the v1 release and `docs/V1_1_RELEASE_HANDOVER.md` for the state of the v1.1
release.
