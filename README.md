<table>
<tr>
<td align="center" valign="middle">
<img src="docs/assets/fittrack-icon.png" width="96" alt="The FitTrack application icon" />
<h1 align="center">FitTrack</h1>
<p align="center"><strong>Your steps. Your plan. Your data.</strong></p>
<p align="center">An offline Android fitness tracker for<br>daily steps and bodyweight workouts.</p>
<p align="center"><code>FULLY OFFLINE</code> &nbsp;·&nbsp; <code>NO ACCOUNT</code> &nbsp;·&nbsp; <code>NO ADS</code> &nbsp;·&nbsp; <code>NO SUBSCRIPTION</code></p>
<p align="center"><a href="https://github.com/U3nkno2n/fittrack-app/releases/tag/v1.2.0"><strong>Download v1.2.0</strong></a> &nbsp;·&nbsp; <a href="#installation">Installation</a> &nbsp;·&nbsp; <a href="#features">Features</a> &nbsp;·&nbsp; <a href="#documentation">Documentation</a></p>
<p align="center"><sub>Android 10 and newer &nbsp;·&nbsp; <code>com.fittrack.app</code> &nbsp;·&nbsp; v1.2.0, version code 3</sub></p>
</td>
</tr>
</table>

FitTrack reads the step counter of the phone, estimates the burned calories from those steps and
keeps the bodyweight workout plan of the week, including the completion of every exercise for each
calendar date. Every value stays on the device: there is no account, no server, no advertising and
no telemetry.

---

## Screenshots

<table>
<tr>
<td align="center"><img src="docs/review-screenshots/today/today.png" width="240" alt="The Today screen with the steps of the day, the goal progress and the workout of the day" /><br /><sub><strong>Today</strong> · the steps of the day, the estimated calories, the streaks and the workout of the day</sub></td>
</tr>
<tr>
<td align="center"><img src="docs/review-screenshots/week/week-overview.png" width="240" alt="The week overview with the status of every day of the week" /><br /><sub><strong>Week</strong> · the history of the current week, one screen per date</sub></td>
</tr>
<tr>
<td align="center"><img src="docs/review-screenshots/workout-plan/active-plan.png" width="240" alt="The workout plan screen with the active plan version and its programme" /><br /><sub><strong>Workout plan</strong> · the active version, its effective date and the programme of the week</sub></td>
</tr>
<tr>
<td align="center"><img src="docs/review-screenshots/settings/settings.png" width="240" alt="The settings screen with the daily goal, the workout plan and the tracking state" /><br /><sub><strong>Settings</strong> · the daily goal, the plan, the import and the state of the tracking</sub></td>
</tr>
</table>

---

## Features

### Tracking

- **Step tracking** — reads the hardware step counter (`TYPE_STEP_COUNTER`) in a foreground service
  and turns the difference between two readings into the steps of the day. The baseline is
  fingerprinted with the device, so a restored backup can never invent steps.
- **Daily goals and calories** — a goal of 4,000, 6,000, 8,000 or 10,000 steps, chosen at the
  setup and changeable in the settings. The burned calories are a fixed estimate of `0.035 kcal`
  per step. The goal applies to every calendar day, the rest days of a plan included.
- **Tracking gaps** — a day that the service could not observe is reported as a tracking gap and
  not as a missed day. A day without steps is not a day without tracking.

### Workouts

- **One plan decides the week** — the approved plan is the only schedule of the app. It defines all
  seven weekdays, each with its own name, its type (exercise or rest) and its exercises.
- **Exercise completion** — every prescribed exercise is checked off per calendar date. A check-off
  changes only that date, survives restarts and can be undone.
- **JSON import and export** — a plan is a JSON document. It is imported with the system file
  picker or shared in from another app, validated as a whole, and the active plan is exported to a
  file that the app can import again.
- **Approval before use** — an imported plan waits as a pending submission. It changes nothing
  until it is reviewed and approved with an effective start date.
- **Effective-dated versions** — every approval stores a version with its own start and end date,
  so a new plan applies from its effective date and the days that already happened keep the plan
  that was effective on them.
- **Historical activity** — the week screen shows every date as a read-only history, and the plan
  of a finished day is kept as a snapshot. The training activity shows the last 26 weeks as a
  heatmap with the prescribed and the completed exercises.

### Completion and storage

- **Completion and streaks** — a day counts when the step goal is reached and, on an exercise day,
  every prescribed exercise is checked off. A missed day and a tracking gap break the streak, a day
  that is still open neither extends nor breaks it, and the longest streak is a high-water mark
  that is never lowered.
- **Local-first storage** — Room keeps the activity, the plans and the snapshots, DataStore keeps
  the goal and the streaks. The app works without an account and without a network.

The behaviour of every feature, including the rules around the days before the exercise tracking
boundary, is described in [Features](docs/FEATURES.md).

---

## How a day is counted

Every date has exactly one status, derived from the stored steps, the tracking status, the date
and the plan of that date.

| Status | Meaning |
| --- | --- |
| `COMPLETED` | The step goal is reached and, on an exercise day, every prescribed exercise is checked off. |
| `PENDING` | The day is not over yet, or the goal is not reached. The day is still open. |
| `MISSED` | The day is in the past, the goal was not reached and the day was fully tracked. |
| `TRACKING_GAP` | The day is in the past, the goal was not reached and the day was only partially tracked or not observed. |
| `FUTURE` | The date lies ahead. It is excluded from the streaks. |
| `OUTSIDE_HISTORY` | The date lies before the start of the history of the installation. |

A rest day of the plan needs the step goal and nothing else; an exercise day needs the step goal
and every exercise of that date. `MISSED` and `TRACKING_GAP` break a streak, `PENDING` neither
extends nor breaks it, and the day after a break starts a new streak at one. The longest streak is
only ever raised.

The days that were recorded before the exercise tracking existed keep their step-only rule, and
recording an exercise on such a day opts it into the workout rules. The details are in
[Features](docs/FEATURES.md).

---

## How it works

```mermaid
flowchart TD
    counter["Hardware step counter"] --> service["StepTrackingService · foreground service"]
    service --> processor["StepEventProcessor · one consumer, FIFO order"]
    processor --> accumulator["StepAccumulator · baseline, delta, reset decision"]
    accumulator --> room[("Room · daily_activity")]
    room --> policy["DayCompletionPolicy · the goal and the workout of the date"]
    policy --> status["StatusDerivation · the status of the day"]
    status --> streaks["StreakCalculator · current and longest streak"]
    streaks --> screens["Today · Week · Settings"]
```

The sensor callback never writes. It queues a reading, and a single consumer applies the readings
in order, so a delta can never be counted twice or lost. A counter that moves backwards is treated
as a reset, and a baseline of another device or of a previous boot is discarded instead of being
counted.

The layers, the components and the storage are described in [Architecture](docs/ARCHITECTURE.md).

---

## Workout plans

A plan is a JSON document that describes all seven weekdays with their name, their type and their
exercises. The format, the validation rules and the approval workflow are described in
[Workout plans](docs/WORKOUT_PLANS.md).

<details>
<summary><strong>Show a complete plan file</strong></summary>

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

This file is parsed by the automated test `ReadmePlanExampleTest` with the same parser that an
import uses, so it cannot drift away from the format.

</details>

---

## Installation

The current release is **v1.2.0** (version code 3). The APK is published on GitHub only; FitTrack
is not on Google Play.

1. Download `FitTrack-1.2.0.apk` from the [assets of the v1.2.0 release](https://github.com/U3nkno2n/fittrack-app/releases/tag/v1.2.0).
2. Check the file:

   ```bash
   sha256sum FitTrack-1.2.0.apk
   ```

   The checksum has to be:

   ```
   c73254adcbd61845874ec5978df857ffa1e63f3051d372e60b3ffd4b468ecc75
   ```

3. Install it over the existing installation, or install it on a new phone:

   ```bash
   adb install -r FitTrack-1.2.0.apk
   ```

FitTrack needs Android 10 (API 29) or newer. A device with a step counter sensor is needed for the
step tracking; the app can be installed on a device without one.

### Updating an existing installation

`adb install -r` updates FitTrack in place. Do not uninstall the app and do not clear its data: the
steps, the history, the streaks and the stored workout plans are kept, and the update does not
change them. The same holds when the APK is opened on the phone and installed from there.

The APK is signed with the release key of FitTrack, so an update has to use a build with the same
signing identity. A different key forces an uninstall and the loss of the history.

To build from the source, see [Building](docs/BUILDING.md).

---

## Documentation

| Document | What it covers |
| --- | --- |
| [Features](docs/FEATURES.md) | The behaviour of every feature, the day classification, the completion rules and the streaks. |
| [Architecture](docs/ARCHITECTURE.md) | The layers, the components, the tracking pipeline and the database migrations. |
| [Workout plans](docs/WORKOUT_PLANS.md) | The JSON format, the validation, the examples and the approval workflow. |
| [Building](docs/BUILDING.md) | Prerequisites, the build, the tests, the signing and the update installation. |
| [Privacy](docs/PRIVACY.md) | The permissions, the local storage, the backup and the network behaviour. |
| [Release checklist](docs/RELEASE_CHECKLIST.md) | The verification commands and the device smoke test of a release. |
| [v1.1 handover](docs/V1_1_RELEASE_HANDOVER.md) · [v1 handover](docs/V1_RELEASE_HANDOVER.md) | The verified and the unverified functionality of the earlier releases. |
| [Completion progress](docs/AUTONOMOUS_COMPLETION_PROGRESS.md) | The log of the phases: the findings, the fixes and their verification. |

---

## Privacy

FitTrack has no network access at all: the manifest declares no `INTERNET` permission and the
project has no HTTP client, no analytics, no crash reporting and no advertising library among its
dependencies. The steps, the check-offs, the plans and the streaks stay in the private storage of
the app. The permissions, the stored data and the backup behaviour are described in
[Privacy](docs/PRIVACY.md).

---

## Build from source

```bash
./gradlew :app:assembleDebug      # debug APK
./gradlew :app:testDebugUnitTest  # JVM unit tests
./gradlew :app:lintDebug          # Android lint, warnings are errors
```

The project needs JDK 17 and an Android SDK with the platform of API 36. The prerequisites, the
signing configuration and the verification of the Room migrations are described in
[Building](docs/BUILDING.md).

---

## Verification status

The v1.2.0 release passes the complete unit test suite, the Android lint report, the verification
of the Room migrations and the validation of the screenshot references. The release APK was
installed over the existing installation on a physical phone (Android 16) without uninstalling it,
and the plan import, the approval of a plan, the refusal of an incomplete plan, the effective date
of a plan change, the export and the import of an exported plan were exercised on that device.

Three behaviours are covered by the automated tests only and were not shown on the device. These
are testing gaps, not confirmed defects:

1. `MainViewModelMutationTest`, the instrumentation suite of the mutations of the view model, runs
   unexecuted on the build machine: it has no KVM and no system image, and the debug
   instrumentation would remove the installed application.
2. The completion of a rest day after the daily step goal was reached could not be shown, because
   the step count of that day cannot be raised to the goal on the device. The rule is covered by
   `JsonPlanAuthorityTest`.
3. The "Incomplete plan" warning of a legacy plan version that misses a weekday was not shown,
   because the installation holds no such version. The rule is covered by `WorkoutPlanSundayTest`
   and by `JsonPlanAuthorityTest`.

The known limitations of the app are listed in [Features](docs/FEATURES.md).

---

## Acknowledgements

FitTrack is maintained by the human repository owner. AI tools assisted parts of the development
and of the review: **OpenCode** for the implementation work and **ChatGPT (GPT)** for the
architecture and the review. They are tools, not independent contributors of the project.
