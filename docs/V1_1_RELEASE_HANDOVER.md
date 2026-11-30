# FitTrack v1.1 release handover

Status: **READY FOR THE DEVICE** — the automated verification of this repository is complete.
The plan import, the plan export, the approval workflow and the training activity have not been
exercised on the physical phone yet, because this machine has no emulator and no attached
device. See *Physical-device-tested functionality* below for the exact split.

> **Change after the v1.1 release.** The imported plan is now the only schedule of the app.
> The manual weekly schedule was removed from the setup, from the settings and from the week
> screen, a plan document has to define all seven weekdays, and the legacy schedule and a
> stored day override can no longer change what an approved plan prescribes. See
> `docs/AUTONOMOUS_COMPLETION_PROGRESS.md`, phase L, and the section "One plan, one schedule"
> of the `README.md`. The rest of this document describes the state of the v1.1 release.

Release identity:

| | |
| --- | --- |
| Application ID | `com.fittrack.app` |
| Application name | FitTrack |
| Version name | `1.1.0` |
| Version code | `2` |
| Min SDK | 29 (Android 10) |
| Target SDK | 36 (Android 16) |

## 1. What v1.1 adds

| Area | What it does | Where |
| --- | --- | --- |
| Workout plans | A plan of up to seven days with its own name, type, exercises, targets, rest times and week-to-week progression | `WorkoutPlanDefinition`, `WorkoutPlanEditor` |
| Plan import | A plan document is picked with the system file picker or shared into FitTrack by another app | `MainActivity`, `SharedDocumentStore` |
| Plan export | The active plan is written as a JSON file into a location that the user chooses with the system file picker | `MainViewModel.exportDocument`, `MainActivity` |
| Document validation | The format identifier, the schema version, every required member, every value and the consistency of the programme are checked; every problem is reported at once | `WorkoutPlanJson`, `JsonParser` |
| Approval workflow | An imported plan waits as a pending submission and is only used after the user approves it with an effective start date | `WorkoutPlanRepository`, `WorkoutPlanApproval` |
| Plan versions | Every approval stores a version with its own effective start and end date; the previous version keeps the earlier days | `WorkoutPlanTimeline`, `WorkoutPlanResolver` |
| Day snapshots | The plan of a finished day is captured, so a later approval cannot change what that day prescribed | `WorkoutPlanRepository.captureSnapshot` |
| Plan editor | The plan is edited in the app: days, exercises, targets, rest times, duration and progression | `WorkoutPlanEditorScreen` |
| Review screens | The pending submissions and the review of a single submission, including the rejection of an invalid document and the removal of a document that could not be read | `WorkoutPlanScreens` |
| Duplicate protection | The content of a waiting submission is stored with a unique hash, so the same document can never wait twice | `PendingWorkoutSubmissionEntity`, `MIGRATION_5_6` |
| Training activity | The last 26 weeks as a heatmap with the prescribed and the completed exercises, the completion rate and the number of workouts | `ExerciseActivityCalculator`, `ExerciseActivityScreen` |
| Settings integration | The workout plan section of the settings screen shows the active plan, the scheduled change, the pending submissions, the import and the export | `SettingsScreen` |

The v1.0 behaviour is unchanged: the daily goal applies to every calendar day including the
rest days, a day below the goal breaks the streak, the current day stays pending, the longest
streak is a permanent high-water mark and the calorie estimate stays at `0.035 kcal` per
step.

The Sunday rule is unchanged for the built-in programme and is now explicit for a custom plan:
the built-in programme keeps its Sunday full rest day, while a custom workout plan decides on
its own which of its days carry exercises. A custom plan may therefore prescribe Sunday
exercises and may prescribe a Sunday rest day. The daily step goal and the streak rules apply
on every Sunday either way.

## 2. Verified functionality

Everything in this section is covered by a passing automated check in this repository.

| Area | What is verified | Evidence |
| --- | --- | --- |
| Plan document | A valid document is read, an invalid one is rejected with every problem, and unknown members are refused | `WorkoutPlanJsonTest` |
| Plan document round trip | A plan that was built in the app is written and read again without a change | `WorkoutPlanJsonTest` |
| Editor and parser | A plan that the editor accepts is a document that the parser accepts, and a plan that the parser refuses is refused by the editor | `WorkoutPlanEditorAgreementTest` |
| Plan editor | Every edit of the editor keeps the plan consistent | `WorkoutPlanEditorTest` |
| Approval | A submission is approved or rejected by a pure decision, and the rejection reasons are reported | `WorkoutPlanApprovalTest` |
| Effective dates | The version of a date is the one that was effective on that date, and the previous version ends where the new one starts | `WorkoutPlanTimelineTest`, `WorkoutPlanResolutionTest` |
| Repository | A submission waits, an approval stores a version, a rejection removes the submission, and a snapshot of a finished day is never rewritten | `WorkoutPlanRepositoryTest` |
| Duplicate protection | The same document waits only once, also when two imports arrive at the same time | `WorkoutPlanRepositoryTest` |
| Submission states | An invalid document can never be approved and can be removed, a valid document can never be removed, an approved submission can never be rejected | `WorkoutPlanRepositoryTest` |
| Renamed exercises | An exercise that only changed its identifier keeps its check-offs | `WorkoutPlanRepositoryTest` |
| Day snapshots | A day before the first approval keeps the built-in programme, a day inside a plan keeps the plan of that day | `WorkoutPlanRepositoryTest` |
| Sunday | The built-in programme rests on Sunday, a custom plan may prescribe Sunday exercises or a Sunday rest day | `WorkoutPlanSundayTest` |
| Import and export | An unsupported file type, an unreadable file and a file that is too large are refused, an export is a document that can be imported again | `SharedDocumentStoreTest`, `MainViewModelPlanTest` |
| Training activity | The heatmap counts the prescribed and the completed exercises per day and derives the rate | `ExerciseActivityTest` |
| State composition | The UI state is a pure function of the stored data | `FitTrackStateComposerTest` |
| Screens | The editor, the pending submissions, the review, the active plan and the activity are driven as the user meets them | `WorkoutPlanUiTest`, `TrailUiTest` |
| Historical navigation | Selecting a date opens its own dashboard, keeps the Today snapshot independent and leaves the stored streak untouched | `HistoricalNavigationTest` |
| Room migrations | The migrations from version 1 to 6 preserve the existing data without fabricating exercise completion, and the migration to version 6 removes older duplicates of a waiting submission | `MigrationTest`, `scripts/verify-room-migration.py` |
| Regression protection | The complete v1.0 suite of the step tracking, the classification, the streaks, the schedule and the accessibility still passes | the whole `:app:testDebugUnitTest` suite |

## 3. Automated-test-only functionality

These parts are implemented and covered by automated tests, but they have not been exercised
on the physical phone yet:

- The import of a plan file through the system file picker.
- The import of a plan that another app shares into FitTrack.
- The export of the active plan through the system file picker.
- The approval of an imported plan with an effective start date and the plan that is used
  from that date.
- The training activity screen with the heatmap on a real device.
- The Room migration from version 4 to 5 and the migration from version 5 to 6 on a real
  device.

## 4. Physical-device-tested functionality

Nothing of v1.1 has been tested on a physical device yet. The v1.0 behaviour that the daily
use depends on was verified on the Nothing A015 and is described in
`docs/V1_RELEASE_HANDOVER.md`; the v1.1 release has to repeat that smoke test, because the
schema version changed.

## 5. Unverified functionality

- The exact rendering of the plan editor and of the heatmap on a small screen.
- The behaviour of the share intent when the shared file is removed by the sending app
  before FitTrack reads it.
- The lifetime of the read permission of a shared document.
- The behaviour of the share intent and of the file picker after a rotation or a process
  death.
- The battery impact of the additional database tables on the daily use.

## 6. Data safety of the upgrade

- The Room migration from version 4 to 5 only adds tables. It never deletes or rewrites a
  step, a check-off, a streak or a schedule.
- The Room migration from version 5 to 6 only adds a column and an index. It removes older
  duplicates of a waiting submission, because the unique index would refuse them. A waiting
  submission itself is never deleted by the migration.
- The migration never backfills a plan for a historical day. The days before the first
  approval keep the built-in programme and the step-only completion rule of their time.
- `install -r` with the existing release certificate keeps the database and the settings
  store. The certificate digest has to stay
  `979fe9795e0a0674df63837c18b98b5537482c597f017d708819a65e3d61a9d3`.
- An imported plan is only used from its effective start date. A date before that date keeps
  the plan it had, also when the plan is approved later.

## 7. Device smoke test for v1.1

The steps of `docs/RELEASE_CHECKLIST.md` are executed first, then:

1. Open Settings and confirm that the workout plan section shows the built-in programme and
   that no plan is waiting for review.
2. Share a plan document into FitTrack from another app, or pick one with the system file
   picker, and confirm that the pending submissions list shows it.
3. Import the same document again and confirm that it is reported as a duplicate and that the
   list still holds one entry.
4. Open the submission, confirm that the plan, its days and its exercises are shown, and
   approve it with an effective start date of today.
5. Confirm that the day of the approval now prescribes the exercises of the imported plan and
   that the day before the approval still prescribes the built-in programme.
6. Export the active plan with the file picker, open the written file and confirm that it
   holds a plan document of the FitTrack format. Import it again and confirm that it is
   accepted.
7. Import a file that is not a plan, confirm that every problem is reported and that the
   broken document can be removed from the pending list.
8. Open the training activity and confirm that the heatmap shows the last weeks, that the
   completion rate matches the check-offs and that a day can be selected with one tap.
9. Reject a second imported plan and confirm that it never changes a day.
