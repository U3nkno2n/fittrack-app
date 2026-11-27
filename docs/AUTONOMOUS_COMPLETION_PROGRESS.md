# FitTrack Autonomous Completion Progress

Living log for the A–F completion mission. One section per phase: finding, fix,
verification, commit.

## Ground rules

- Local-first app. Step counter is the source of truth for steps.
- Never fabricate history, exercise completion, or streak days.
- Longest streak is a permanent high-water mark; it is never lowered.
- Room data and migration compatibility must survive every change.
- No device installs, uninstalls, updates, reboots, or data clears on the user's
  phone. Instrumentation runs against the already-installed release build.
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

**Fix.** Lint policy with warnings treated as errors for new code, CI
workflow, release checklist.

**Verification.** `./gradlew :app:lintRelease`, full unit test run, release
assembly.

## Commits

| Phase | Commit message | Status |
| --- | --- | --- |
| - | Add autonomous completion progress log | done |
| A | Serialize step event processing | done |
| B | Restore safety for device bound tracking state | done |
| C | Harden foreground service startup | done |
| D | Keep last known good settings | done |
| E | Improve accessibility and notification recovery | done |
| F | Add lint policy and release checklist | pending |

`git log --oneline` is the source of truth for commit hashes.

## Limitations

- Debug-variant instrumentation on a device is impossible on this machine
  (no KVM, no system images); tests run against the installed release build.
- Compose UI tests (`TrailUiTest`) cannot run against the release build.
- R8/minified release behavior is unverified on the device by design.
