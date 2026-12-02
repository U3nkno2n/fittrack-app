# FitTrack features

The detailed behaviour of FitTrack: what each feature does, when a day counts as completed,
how the streaks behave and how the history is kept.

- [Step tracking](#step-tracking)
- [The daily step goal](#the-daily-step-goal)
- [Calorie estimation](#calorie-estimation)
- [Day classification](#day-classification)
- [Completion rules](#completion-rules)
- [Streaks](#streaks)
- [Exercise completion](#exercise-completion)
- [Workout plans](#workout-plans)
- [Training activity](#training-activity)
- [History and navigation](#history-and-navigation)
- [Known limitations](#known-limitations)

Related documents: [Architecture](ARCHITECTURE.md) · [Workout plans](WORKOUT_PLANS.md) ·
[Privacy](PRIVACY.md) · [Building](BUILDING.md)

## Step tracking

- `StepTrackingService` is a foreground service with the `health` type. It starts when the app is
  opened with the activity permission and after a reboot through `BootReceiver`.
- `AndroidStepSensorSource` registers `TYPE_STEP_COUNTER`. The sensor reports the number of steps
  since the device booted, so the app stores a baseline and adds the difference between two
  readings.
- `StepEventProcessor` owns the baseline. The sensor callback only queues a reading and one
  consumer applies the readings in order, so two readings can never share a baseline and a delta
  can never be counted twice or lost.
- The baseline is fingerprinted with the device identity (`ANDROID_ID`). A baseline from another
  device, or from a previous boot of the same device, is discarded instead of being counted, so a
  restored backup can never fabricate steps.
- A counter that moves backwards is treated as a reset: the epoch is rebased and the affected day
  is marked as partially tracked.
- A heartbeat refreshes the last contact every minute. When the service comes back it compares the
  last contact with the current time and records the days that were not observed as tracking gaps
  instead of missed days.

The step counter is the source of truth for the steps. FitTrack never adds, estimates or repairs
steps by itself.

## The daily step goal

The goal is chosen during the setup and can be changed later in the settings. The offered values
are 4,000, 6,000, 8,000 and 10,000 steps.

The goal applies to **every** calendar day, including the rest days of a workout plan. A rest day
is therefore never free of the step goal.

## Calorie estimation

The burned calories are estimated from the steps of the day with a fixed factor of
`0.035 kcal` per step and rounded to whole kilocalories. The value is an estimate of the movement
that the steps describe, not a measurement of the metabolism.

## Day classification

Every date has exactly one status. The status is derived from the stored steps, the tracking
status, the date and the plan of that date — it is never stored as a separate decision.

| Status | Meaning |
| --- | --- |
| `COMPLETED` | The step goal is reached and, on an exercise day, every prescribed exercise is checked off. |
| `PENDING` | The day is not over yet, or the goal is not reached. The day is still open. |
| `MISSED` | The day is in the past, the goal was not reached and the day was fully tracked. |
| `TRACKING_GAP` | The day is in the past, the goal was not reached and the day was only partially tracked or not observed at all. |
| `FUTURE` | The date lies ahead. It is excluded from the streaks. |
| `OUTSIDE_HISTORY` | The date lies before the start of the history of the installation. |

`MISSED` and `TRACKING_GAP` break a streak, `PENDING` neither extends nor breaks it, and the day
after a break starts a new streak at one.

A tracking gap is not a missed day. It says that the app could not observe the day, so it cannot
claim that the goal was missed.

## Completion rules

A day is completed when both of these hold:

1. The steps of the day reach the daily step goal.
2. The workout of that day is complete.

The workout of a day is complete when:

| Day of the plan | What is required |
| --- | --- |
| Exercise day | Every exercise that the plan prescribes for that date is checked off. |
| Rest day | Nothing. The step goal is enough; a rest day is never completed before the goal is reached. |

The plan of a date is the only schedule of that date:

- A date that a stored plan version covers is decided by that version. The legacy weekly schedule
  and a stored day override can never change what an imported plan prescribes.
- A date before the first approval is decided by the legacy weekly schedule of the built-in
  programme, so the history of the v1 installation keeps working unchanged.
- The built-in programme is a plan like every other plan. Its Sunday full rest day is data of the
  programme and not a rule that lives outside of it.
- A version that was stored before the rule that every plan defines all seven weekdays keeps the
  rest day that it always had, and the app reports the missing weekday on the plan screen
  instead of hiding it.
- There is no manual schedule in the app. The setup asks for the step goal and the permission, and
  the Week screen shows the plan of every date as a read-only history.

### Days before the exercise tracking boundary

The Room migration to version 4 added the exercise completion table **without** backfilling
historical rows. The days that were recorded before that update have no exercise rows at all.

To keep the old history intact, FitTrack writes an *exercise tracking boundary* once, on the first
launch after the update:

- The boundary is written once and is never moved afterwards.
- A date before the boundary that holds no exercise row keeps the legacy rule: the step goal
  alone decides the day.
- Recording an exercise on such a date opts that date into the explicit workout rules from then
  on.
- A date on or after the boundary requires the step goal and every prescribed exercise of an
  exercise day. A rest day requires the step goal only.
- The longest streak is only recalculated once the boundary is initialised and resolved. An
  uninitialised boundary is never used as legacy classification data.

FitTrack never infers an exercise completion from the steps, and it never backfills a check-off
that the user did not make.

## Streaks

- The **current streak** counts the completed days backwards from today. If today is not completed
  yet, the streak starts at yesterday.
- The **longest streak** is the longest run of completed days in the stored history.
- The longest streak is a permanent **high-water mark**. It is only ever raised and never lowered,
  also after a goal change, a historical edit or a restored backup.
- The days before the start of the history are not part of any streak.

## Exercise completion

Exercise completion lives in its own table with the calendar date as part of the primary key, so
every date keeps its own state and the checks survive restarts and upgrades.

- Every exercise of a day is checked off per calendar date.
- A check-off on an earlier date only changes that date.
- A check-off can be undone.
- The state of an exercise that the plan of that date does not prescribe is ignored.

## Workout plans

A plan describes all seven weekdays with their own name, their type (exercise or rest) and their
exercises with sets, repetitions or a duration, a rest time and an optional progression between
the programme weeks.

### The built-in programme

The bodyweight programme that shipped with FitTrack is the plan of a new installation. It stays in
use until a plan of the user is approved, and it is the plan that decides the days before the
first approval.

| Weekday | Name | Type |
| --- | --- | --- |
| Monday | Push / Core | Exercise |
| Tuesday | Pull / Core | Exercise |
| Wednesday | Legs | Exercise |
| Thursday | Walking / Mobility | Exercise |
| Friday | Full Body | Exercise |
| Saturday | Skill / Core / Static Holds | Exercise |
| Sunday | Full Rest | Rest |

The programme is editable: it is the starting point of the plan editor when no stored plan exists,
so it can be adjusted without a file.

- A plan file is picked from the device with the system file picker, or shared into FitTrack from
  another app. The document is validated completely; every problem of the document is reported at
  once.
- An imported plan waits as a pending submission. The user reviews it, approves it with an
  effective start date or rejects it. A plan that is not approved never changes a single day.
- The active plan is exported as a JSON file into a location that the user chooses with the system
  file picker. An exported file is always a valid plan document, so it can be imported again.
- Every approval stores a new version with its own effective start and end date. A day always uses
  the plan that was effective on that day, so an approval never rewrites the past.
- The plan of a finished day is captured as a snapshot, so a later approval cannot change what
  that day prescribed.

The format of the document, the validation rules and the approval workflow are described in
[Workout plans](WORKOUT_PLANS.md).

## Training activity

The activity screen shows the last 26 weeks as a heatmap with the prescribed and the completed
exercises, the completion rate and the number of workouts. A day of the heatmap can be opened to
see the detail of that day.

## History and navigation

- The **Today** screen shows the steps of the day, the progress towards the goal, the estimated
  calories, the current and the longest streak and the workout of the day.
- The **Week** screen shows the current week as a read-only history. Every date opens its own
  dashboard inside the Week section, and Back returns to the week overview.
- The **Settings** screen holds the daily goal, the workout plan, the import and the export, and
  the state of the tracking.

## Known limitations

- The step counter only reports a reading when a step happens, so a day without steps has no
  event. The service heartbeat keeps the tracking state alive in that case.
- The step counter resets on reboot. The steps before the reboot cannot be recovered and the
  reboot day is recorded as partially tracked.
- A backup restores the step counter baseline of the old device. It is discarded on the new
  device, so the history of the restored days is kept but no steps are invented for them.
- The app shows the current week only. Earlier weeks are reached through the day overview of the
  current week.
- An imported plan is only used from its effective start date. The days before that date keep the
  built-in programme, and they are never filled in from the imported plan.
- A plan version that was stored before the rule that every plan defines all seven weekdays keeps
  its old rest days for the missing weekdays. The plan screen reports the missing weekday, and a
  new version of that plan defines every weekday.
