# FitTrack Autonomous Completion Progress

Living log for the A–F completion mission. One section per phase: finding, fix,
verification, commit.

## Ground rules

- Local-first app. Step counter is the source of truth for steps.
- Never fabricate history, exercise completion, or streak days.
- Longest streak is a permanent high-water mark; it is never lowered.
- Room data and migration compatibility must survive every change.
- A device install, an update and a reboot are allowed when the user asks for
  them explicitly. An uninstall and a data clear are never allowed, so the
  history of the phone stays intact.
- Protected file (never stage, modify, commit, or discard):
  `app/src/androidTest/java/com/fittrack/app/ui/MainViewModelMutationTest.kt`.

## Tooling constraints

- No `/dev/kvm` and no emulator system images: instrumentation cannot run
  against a debug target app on this machine.
- Workaround: build the debug `androidTest` APK, re-sign it with the release
  key (`/tmp/opencode/resign-androidtest.sh`), and run it against the installed
  release app. `connectedDebugAndroidTest` is forbidden because the signature
  mismatch triggers an uninstall and destroys app data.
- `TrailUiTest` (Compose UI tests) cannot run against the release target app:
  `ComposeTestActivity` is debug-only.
- Release minification stays off: a minified build cannot be verified on the
  device without replacing the installed app.

## Phase A - step event serialization

**Finding.** `StepTrackingService.onStepReading` launched one coroutine per
sensor event. Concurrent events each read the same stored sensor state, so
deltas were computed from a stale baseline: steps could be counted twice, lost,
or the stored counter could move backwards and make the next event count a
duplicated range.

**Fix.** A single-consumer pipeline: the sensor callback only enqueues readings
(`Channel.trySend`), and one consumer coroutine applies them in FIFO order.
`StepEventProcessor` owns the read-decide-write cycle, so no two readings can
share a baseline. The service keeps the persistence rules in
`RepositoryStepStore`; the processor only decides and orders.

**Verification.** `StepEventProcessorTest` (ordering, no duplicated deltas,
never concurrent store access, counter reset rebase, failure isolation) plus
`:app:testDebugUnitTest` (178 tests, 0 failures) and `:app:assembleDebug`.
Red-green check: making the processor dispatch each reading in its own
coroutine fails 5 of the 6 new tests.

## Phase B - backup and restore safety

**Finding.** `android:allowBackup="true"` with no extraction rules restores the
device-bound `sensor_state` row (raw step counter baseline) and
`tracking_session` onto another device. The restored counter is not comparable
with the new device's counter, which fabricates a large step delta or a false
counter reset, and a restored active session can mark unobserved days as
interrupted.

**Fix.** The sensor baseline is fingerprinted with the device identity
(`Settings.Secure.ANDROID_ID`, stored in the settings store). A baseline from
another device, or from a previous boot of the same device (its monotonic
timestamp is ahead of the current uptime), is discarded instead of being
counted, so a restored install cannot fabricate steps. Interruption
reconciliation is skipped for such a baseline, so a restored session cannot
fabricate incomplete days. The fingerprint is written after a new baseline is
stored, so a crash between the two writes can only lose a baseline, never
count foreign steps. Explicit backup rules now list exactly what is backed up:
the Room database and the settings store.

**Verification.** `SensorBaselineTest` (same device, foreign device, missing
fingerprint, previous boot) plus `:app:testDebugUnitTest` (183 tests, 0
failures) and `:app:assembleDebug`.

**Limitation.** A backup created before this change has no fingerprint; the
first launch on a new device adopts the new identity and trusts the restored
baseline. The previous-boot check still catches most of those cases.

## Phase C - lifecycle and permissions

**Finding.** `StepTrackingService.onCreate` calls `startForeground`
unconditionally. On Android 14+ a health foreground service without
`ACTIVITY_RECOGNITION` throws `SecurityException` while starting the service,
which can crash the app.

**Fix.** The foreground promotion is guarded: `ForegroundPromotion` checks
`ACTIVITY_RECOGNITION` first and contains a platform rejection
(`SecurityException`, `IllegalStateException`) instead of letting it crash the
service. Without a foreground notification the service refuses to start
tracking, marks tracking unavailable and stops itself.

**Verification.** `ForegroundPromotionTest` (skipped without permission,
successful promotion, contained denial, contained rejection) plus
`:app:testDebugUnitTest` (187 tests, 0 failures) and `:app:assembleDebug`.

## Phase D - data consistency

**Finding.** `SettingsStore.settings` catches read failures and emits
`emptyPreferences()`. A transient DataStore read error silently resets the
goal, schedule, and setup-complete flag, sending the user back to the setup
screen and discarding their configuration.

**Fix.** The settings flow keeps the last successfully read preferences and
replays them when a read fails, so a transient DataStore error can no longer
reset the goal, schedule, setup flag or streak. Defaults are used only when
nothing was ever read successfully.

**Verification.** `SettingsStoreFallbackTest` (read failure keeps the last
known values, read failure without a known value falls back to defaults) plus
`:app:testDebugUnitTest` (189 tests, 0 failures) and `:app:assembleDebug`.
Unit tests now run with `unitTests.isReturnDefaultValues = true` so Android
logging calls do not fail the JVM test run.

## Phase E - accessibility and UX

**Finding.** Audit findings: muted and warning colors fail WCAG AA on the app
background, `TrailPill` touch targets are 40dp, icon buttons and state
indicators lack content descriptions, no reduced-motion handling for the
opening animation, and notification permission denial has no recovery path.

**Fix.** Contrast, touch targets, semantics, reduced motion, and a recovery
path for denied notifications.

- `muted` is now `#5E6C5E` (4.62:1 on the background, 4.94:1 on the surface)
  and `warning` is now `#8F5F3C` (4.52:1 / 4.83:1). Both were below the 4.5:1
  WCAG AA threshold for text.
- Interactive pills have a 48dp minimum touch target (they were 40dp).
- Screen and section titles are exposed as headings, the step count is
  announced as "6543 steps" instead of "6,543", and the setup screen announces
  the selected schedule days through a polite live region.
- The opening animation is skipped when the system animation scale is zero
  (`MotionPreference`), and the setup screen applies the status and navigation
  bar insets so its content is not drawn under the system bars.
- A denied notification permission now has a recovery path: the settings
  screen explains that tracking keeps running and links to the app notification
  settings.

**Verification.** `TrailColorsContrastTest` computes the WCAG contrast ratio of
every text colour against the background and the surface and fails below 4.5:1,
`MotionPreferenceTest` covers the reduced motion decision, plus
`:app:testDebugUnitTest` (195 tests, 0 failures), `:app:assembleDebug`,
`:app:lintDebug` (0 errors) and `validateDebugScreenshotTest` after
regenerating the reference images.

## Phase F - release readiness

**Finding.** No lint policy in the build, no CI workflow, and no documented
release checklist. Existing lint report: 0 errors, 12 warnings.

**Fix.** Lint policy with warnings treated as errors, CI workflow, release
checklist.

- `lint { abortOnError = true; warningsAsErrors = true }`. The three
  dependency version checks stay disabled because they report available
  upgrades rather than code quality; upgrades are reviewed manually.
- The remaining warnings are fixed instead of suppressed: the `modifier`
  parameter of `WeekScreen` moved to the first optional position, and the
  launcher icons moved out of the obsolete `mipmap-anydpi-v26` folder. Only the
  device identifier lookup carries an explicit suppression, because the
  fingerprint is the point of that code.
- `.github/workflows/ci.yml` runs the unit tests, lint and the debug build on
  every push and pull request.
- `docs/RELEASE_CHECKLIST.md` lists the verification commands, the device
  smoke test and the data safety rules.

**Verification.** `:app:testDebugUnitTest` (195 tests, 0 failures),
`:app:lintDebug` (0 issues), `:app:assembleDebug`,
`:app:validateDebugScreenshotTest` and `:app:assembleRelease`. The release
APK is signed with the existing release certificate
(`979fe9795e0a0674df63837c18b98b5537482c597f017d708819a65e3d61a9d3`), so an
in-place update keeps the Room database and the settings store.

## Phase G - tracking gap classification

**Finding.** `markTrackingUnavailable` derived the last observed day from the last *step
event* (`lastEventWallMs`). Three consequences:

- A day the service had observed completely was downgraded to `PARTIAL` whenever the user
  had not walked that day, so a fully tracked day turned into a tracking gap.
- The current day was marked `NO_DATA` even while the service was observing it.
- The days between the last step and today were never recorded at all, so they stayed
  "missed" instead of "tracking gap".

The service also stopped itself only after a database round trip, although a service that was
started with `startForegroundService()` has to post its notification within five seconds.
A rejected foreground promotion could therefore kill the application, and the service asked
the system to restart it (`START_STICKY`) even though it had just refused to track.

**Fix.**

- `TrackingAvailability.plan` derives the plan from the last service contact
  (`lastSyncAt`): the day the service stopped on stays partially tracked, the days after it
  are recorded as unobserved, and recorded steps are never overwritten.
- `StepRepository.markUnobservedDays` writes the gap records in one transaction and only for
  days that do not hold a record yet.
- The plan is bounded by the start of the user history, so a restored baseline from another
  device cannot produce a gap record for every day since the beginning of the epoch.
- `TrackingShutdown` stops the service first and writes the availability state on a scope
  that outlives the service. The refusal paths return `START_NOT_STICKY`.
- `MainActivity` records the unavailable tracking state when it opens without the activity
  permission and no longer crashes when the platform rejects the foreground service start.
- A baseline that is discarded after a reboot marks the current day as partially tracked.
  `BaselineDecision` now distinguishes a foreign device from a previous boot.

**Verification.** `TrackingAvailabilityTest` (six cases), `TrackingShutdownTest` (the service
stops before the bookkeeping, a failing bookkeeping is reported),
`RoomPersistenceTest` (gap records keep recorded steps and stay idempotent),
`SensorBaselineTest` (the two discard reasons). `:app:testDebugUnitTest` (208 tests, 0
failures), `:app:lintDebug` (0 issues) and `:app:assembleDebug`.

## Phase H - Sunday stays a full rest day

**Finding.** The approved plan gives Sunday no exercises, but the settings screen still
offered an exercise choice for Sunday and showed it as saved. The choice was silently
ignored by the plan builder, so the stored schedule and the shown schedule disagreed.

**Fix.** The schedule stores Sunday as a rest day and reads it back as one, and both the
setup and the settings screen only offer the rest option for Sunday.

**Verification.** `WeeklyScheduleTest` (Sunday is a rest day, also for a schedule that was
stored before the fix), `ScheduleSelectionTest` (an exercise choice for Sunday is stored as a
rest day). `:app:testDebugUnitTest` (208 tests, 0 failures) and `:app:lintDebug` (0 issues).

**Follow-up.** A per-date classification override for Sunday was still stored as an exercise
day although the day is always planned as a rest day, and the setup test still asked for an
exercise choice on a Sunday that the schedule no longer offers. The override is now stored as a
rest day and the setup test selects the Sunday rest option.

**Verification.** `RoomPersistenceTest` (a Sunday exercise override is stored as a rest day),
`TrailUiTest` (the setup test compiles and selects all seven days).
`:app:testDebugUnitTest` (208 tests, 0 failures), `:app:lintDebug` (0 issues) and
`:app:assembleDebugAndroidTest`.

## Phase I - release engineering and documentation

**Finding.** The release artifact was built but not documented: there was no README, no
handover and the progress log stopped at phase F.

**Fix.** `README.md` describes what FitTrack does, the architecture, the step tracking, the
classification and streak rules, the exercise storage, the migrations, the permissions, the
build and test commands, the update installation and the known limitations.
`docs/V1_RELEASE_HANDOVER.md` separates the verified, the automated-test-only, the
physical-device-tested and the unverified functionality. `docs/RELEASE_CHECKLIST.md` now also
lists the artifact verification commands and the complete device smoke test.

**Verification.** `:app:testDebugUnitTest` (208 tests, 0 failures), `:app:lintDebug` (0
issues), `:app:validateDebugScreenshotTest`, `:app:assembleDebug`, `:app:assembleRelease`.
The release APK is signed with the existing release certificate
(`979fe9795e0a0674df63837c18b98b5537482c597f017d708819a65e3d61a9d3`), is zip aligned, declares
no `INTERNET` permission and contains no test or debug only dependency.

| | |
| --- | --- |
| Artifact | `app/build/outputs/apk/release/app-release.apk` |
| Size | 25,868,941 bytes |
| SHA-256 | `478a02ca7618b221238904c61ec9c2c95ed215e4001abdfc8136e244f56a0ec3` |
| Version | 1.0.0 (version code 1) |

The screenshot validation is sensitive to the load of the machine and crashed once when it
ran together with a clean build and all other checks in a single invocation. It passed on its
own and the failure was a resource problem of the build executor, not a difference in the
rendered images.

## Phase J - physical device verification

**Finding.** The release artifact was built and documented, but the phone was never connected,
so no device claim was possible.

**Fix.** The signed release build was installed over the existing installation with
`adb install -r`, which keeps the Room database and the settings store of the daily use. The
complete device smoke test of `docs/RELEASE_CHECKLIST.md` was then executed on the Nothing
A015 (Android 16, SDK 36).

**Verification.** The app opens on the current day with the stored goal, the recorded steps and
the stored longest streak; the week overview lists Monday to Sunday and shows Sunday as a rest
day; a short walk raised the step count from 2,822 to 2,943; a past day can be opened from the
week, an exercise check-off is stored for that date only and the other days keep their own
state; the longest streak stayed at its stored high-water mark of 3 days; the tracking
notification is visible, brings the app to the front when it is tapped and stays alive while
the screen is off; after a force stop the service and the notification come back and the day
is not reported as a tracking gap; after a reboot the boot receiver restarts the tracking and
the reboot day is reported as partially tracked; revoking the activity permission stops the
service and removes the notification and the settings screen reports the missing permission,
and granting it again brings the tracking back.

**Finding.** A day that was already observed until the permission was revoked is reported as
partially tracked and not as a full tracking gap. That is the honest classification, but the
checklist expected a tracking gap, so the wording of the checklist and of the handover now
describes both cases.

## Phase K - v1.1 device verification

**Finding.** The v1.0 installation was signed with the release key, so the debug build could not
be installed over it and the data of the daily use could not be copied: the release build is not
debuggable and `adb backup` is deprecated on Android 16. The upgrade path was the release
variant of the current source, installed with `adb install -r` over the existing installation,
which keeps the database and the settings store and exercises the real Room migration from
version 4 to version 6.

**Verification.** The migration created the plan tables on the live database and kept every
stored row: 8 day records, 18 exercise completion rows, the weekly schedule with Saturday and
Sunday as rest days, the goal of 10,000 steps, the history start and the longest streak of 3
days were all unchanged. A plan that was shared into the running app arrived as a pending
submission, the same document shared twice stayed one submission, and two broken documents were
stored as invalid submissions with the reason of the failure; an unreadable document was
reported and stored nowhere. A plan that was imported with the file picker arrived as a pending
submission, and the approval made it active from the chosen date: the week overview then showed
Sunday as an exercise day for that plan, while the days before the approval kept the built-in
programme. The rejection left the active plan untouched. The export wrote a document that the
app can import again, and the editor created a new version while the days that already happened
kept their plan. The heatmap shows the tracked days, the rest days and the days that were never
tracked, and a day can be opened from it. The instrumentation tests of the repository run against
the installed release build after the test package is re-signed with the release key.

**Fix.** The shared plan arrived in a second activity, so the message about the import was shown
in a hidden window; the activity is a single task now. The exported document was kept in a
`remember` state, so a rotation while the file picker was open lost it and the export failed; the
document is built again when the picker returns, and the name of the exported file is cleaned,
because a plan name may hold characters that a file name must not contain. A saved plan ended
without a confirmation; it now reports the plan and the date it becomes active.

## Phase L - the imported plan is the only schedule

**Finding.** The app had two schedules that could contradict each other. The imported workout
plan prescribed the days, but a second, manual weekly schedule in the setup, in the settings and
in the Week screen could still say something else, and the resolver let a stored day override
and the legacy schedule win over an approved plan. A weekday that a plan did not describe was
silently treated as a rest day, so an incomplete plan hid a training day. The Sunday rest day
was a rule outside of the plan data, so a plan could never prescribe Sunday exercises.

**Fix.**

- `WorkoutPlanJson` rejects a document that does not define all seven weekdays:
  `plan.days: the plan has to define all seven weekdays. Missing: ...`. The plan editor
  validates the same rule and can no longer remove a weekday, so a saved plan is always
  complete.
- `WorkoutPlanResolver.resolve` gives a stored plan version the sole authority for the dates it
  covers. The legacy weekly schedule and a stored day override only decide the dates that no
  version covers, so they can never change what an imported plan prescribes. A snapshot of a
  finished day still wins for that day, so the history never changes.
- The Sunday rest day is no longer a rule of the schedule. `WeeklySchedule` has no weekday of
  its own, the built-in programme keeps its Sunday full rest day as plan data
  (`BodyweightWorkoutSchedule.asSchedule()` / `asDefinition()`), and a custom plan decides on
  its own whether Sunday carries exercises.
- The manual schedule is gone. The setup asks for the step goal and the permission, the settings
  screen has no schedule section, and the Week screen is a read-only history that shows the
  focus of the plan of every date.
- A version that was stored before the seven weekday rule keeps the rest day that it always had
  and is reported: `WorkoutPlanResolver.missingWeekdays` fills `ActivePlanUi.missingWeekdays`
  and the plan screen shows an "Incomplete plan" warning.

**Verification.** `JsonPlanAuthorityTest` (12 cases: the plan decides every weekday, the legacy
schedule cannot override it, a day override cannot override it, the goal applies on a rest day,
an exercise day needs its exercises, the streaks, the longest streak high-water mark, the legacy
fallback before the first approval, the effective date of a new plan, the snapshot of a finished
day, the rejection of an incomplete plan, the completeness of the built-in programme), the
updated `WorkoutPlanJsonTest`, `WorkoutPlanEditorTest`, `WorkoutPlanResolutionTest`,
`WorkoutPlanSundayTest`, `WeeklyScheduleTest`, `RoomPersistenceTest`, `FitTrackStateComposerTest`
and `TrailUiTest`. `:app:testDebugUnitTest` (488 tests, 0 failures), `:app:lintDebug` (0 issues),
`python3 scripts/verify-room-migration.py` (every migration of the chain, all rows kept) and
`:app:validateDebugScreenshotTest` (18 reference images).

**Limitation.** The instrumentation tests cannot run against a debug target app on this machine
(no KVM, no system images), and the protected `MainViewModelMutationTest` therefore stays
unexecuted. The APIs that it uses (`MainViewModel.updateSchedule`, `setDayTypeOverride`,
`state.week[].hasOverride`, `state.week[].dayType`) were kept for that reason.

## Phase M - the v1.2.0 release

**Finding.** The example of the plan format in the `README.md` was not a plan that the app
accepts. It used the members `dayOfWeek` and `repetitions`, which the format does not know, and
it described only one weekday, which a plan must not do. A user who copies the example of the
documentation into the file picker gets seven validation errors instead of a plan.

**Fix.** The example describes all seven weekdays with the member names of the format (`day`,
`reps`). `ReadmePlanExampleTest` parses the example of the `README.md` with the parser that an
import uses, so the example cannot drift from the format again.

**Verification.** The release build, the complete unit test suite (489 tests, 0 failures), the
lint report (no issues) and the Room migration verification (every migration of the chain) pass
for version 1.2.0 / version code 3. The release APK is signed with the certificate
`979fe9795e0a0674df63837c18b98b5537482c597f017d708819a65e3d61a9d3`, the same certificate as the
installed application, and it is not debuggable. The physical device (Nothing A015, Android 16)
was updated with `adb install -r`: the data of the installation stayed intact, and the new plan
authority was exercised on the device with three imported plans (complete, incomplete, approved
from a future date).

**Remaining verification for the next update.** These are testing gaps, not confirmed defects:

1. `MainViewModelMutationTest` (the protected instrumentation suite) still runs unexecuted,
   because the machine has no KVM and no system image and the debug instrumentation would
   uninstall the application. Its APIs are unchanged and the suite is unchanged.
2. The completion of a rest day after the daily step goal is reached could not be shown on the
   device, because the step count of the day cannot be raised to the goal. The rule is covered by
   `JsonPlanAuthorityTest` and by the device check that a rest day keeps the goal applied.
3. The "Incomplete plan" warning of a legacy plan version that misses a weekday was not shown on
   the device, because no such version exists in the installation. The rule is covered by
   `WorkoutPlanSundayTest` and by `JsonPlanAuthorityTest`.

## Phase N - the documentation of the project

**Finding.** The README of the v1.2.0 release was one file of 350 lines that described the app in
the order of its implementation: the architecture, the features, the plan format, the build, the
privacy and the verification status stood next to each other, and the file held no screenshot at
all. The release page of the project showed nothing of the app.

**Fix.** The README is now the public face of the project: the icon, the four screenshots of the
app, the features, the rules of a day, the pipeline of the tracking, the plan format, the
installation with the checksum of the published APK, the privacy and the verification status. The
detail moved into the `docs` folder:

- `docs/FEATURES.md` — the behaviour of every feature, the day classification, the completion rules
  and the streaks.
- `docs/ARCHITECTURE.md` — the layers, the components, the tracking pipeline and the migrations.
- `docs/WORKOUT_PLANS.md` — the JSON format, the validation and the approval workflow.
- `docs/BUILDING.md` — the prerequisites, the build, the tests, the signing and the update.
- `docs/PRIVACY.md` — the permissions, the stored data and the backup behaviour.

`DocumentationReferenceTest` checks every local reference of the README and of the documents of the
`docs` folder against the files of the repository and every anchor against the headings of its
document. The documents are declared as an input of the test task, so a change of a document runs
the check again. A reference to a removed file fails the test: the red-green check breaks the path
of one screenshot and the test fails with the name of the missing file.

**Verification.** `:app:testDebugUnitTest` (491 tests, 0 failures), `:app:lintDebug` (0 issues),
`python3 scripts/verify-room-migration.py` (every migration of the chain, all rows kept) and
`:app:validateDebugScreenshotTest` (the reference images of the screens).

## Commits

| Phase | Commit message | Status |
| --- | --- | --- |
| - | Add autonomous completion progress log | done |
| A | Serialize step event processing | done |
| B | Restore safety for device bound tracking state | done |
| C | Harden foreground service startup | done |
| D | Keep last known good settings | done |
| E | Improve accessibility and notification recovery | done |
| F | Add lint policy and release checklist | done |
| G | Classify tracking gaps from service liveness | done |
| G | Bound tracking gap records to the user history | done |
| H | Keep Sunday a full rest day in the schedule | done |
| H | Keep Sunday overrides consistent with the rest day | done |
| I | Document the v1 release | done |
| J | Record the physical device verification | done |
| K | Deliver a shared plan to the running FitTrack window | done |
| K | Make the plan export survive a rotation | done |
| K | Confirm a saved plan in the user interface | done |
| L | Let the imported plan decide every weekday | done |
| L | Show the plan instead of a manual schedule | done |
| L | Cover the plan authority with a regression suite | done |
| L | Document the single plan authority | done |
| M | Correct the plan example of the README | done |
| M | Prepare the v1.2.0 release | done |
| N | Rewrite the README and split the documentation | done |
| N | Keep the references of the documentation valid | done |

`git log --oneline` is the source of truth for commit hashes.

## Limitations

- Debug-variant instrumentation on a device is impossible on this machine
  (no KVM, no system images); tests run against the installed release build.
- Compose UI tests (`TrailUiTest`) cannot run against the release build.
- R8/minified release behavior is unverified on the device by design.
- The Room migrations, the exercise completion over a database reopen and the full
  tracking gap classification are covered by the automated tests only; see
  `docs/V1_RELEASE_HANDOVER.md` for the exact split.

