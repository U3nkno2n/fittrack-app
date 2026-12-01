# Release checklist

Run every step before a release build is published. The release signing key lives in
`keystore.properties`, which is never committed.

## Verify

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
./gradlew :app:validateDebugScreenshotTest
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
python3 scripts/verify-room-migration.py
```

`lintDebug` fails on warnings as well as errors. The dependency version
checks are disabled in the build; review available upgrades manually.

After the release build, verify the artifact:

```bash
$ANDROID_HOME/build-tools/36.0.0/apksigner verify --print-certs \
  app/build/outputs/apk/release/app-release.apk
$ANDROID_HOME/build-tools/36.0.0/aapt2 dump badging \
  app/build/outputs/apk/release/app-release.apk | head -1
sha256sum app/build/outputs/apk/release/app-release.apk
```

The certificate digest has to stay `979fe9795e0a0674df63837c18b98b5537482c597f017d708819a65e3d61a9d3`.
A different certificate forces an uninstall on the user's phone and loses the history.

## Device smoke test

The release build must be installed with `adb install -r` over the existing
install so the Room database and the settings store survive. Every step below
needs the explicit approval of the user.

1. Open the app: Today shows the current day, Week shows the current week.
2. Walk a few steps and confirm the step count rises on Today.
3. Open a past day from Week, change an exercise check-off, and confirm the
   change is stored for that date only.
4. Confirm the longest streak never drops below the stored high-water mark.
5. Confirm the tracking notification is visible, that tapping it opens the app
   and that the service survives the screen being turned off.
6. Force stop the app, reopen it and confirm the tracking notification returns
   and that the day is not reported as a tracking gap.
7. Reboot the phone, open the app and confirm that tracking resumes and that
   the reboot day is reported as partially tracked.
8. Revoke the activity permission, reopen the app and confirm that the tracking service stops
   and that the settings screen reports the missing permission. A day that was already observed
   is reported as partially tracked, a day that was never observed is reported as a tracking
   gap. Grant the permission again and confirm that tracking resumes.

## Workout plan smoke test

These steps apply to a release that ships the plan import (v1.1 and later).

1. Open Settings and confirm that the workout plan section shows the active
   programme and that the pending submissions list is empty.
2. Import a plan file with the system file picker, or share one into FitTrack
   from another app, and confirm that it appears as a pending submission.
3. Import the same file again and confirm that it is reported as a duplicate and
   that the pending list still holds one entry.
4. Open the submission and confirm that the plan, its days and its exercises are
   shown. Reject it and confirm that no day changes.
5. Import the plan again, approve it with an effective start date of today and
   confirm that today prescribes the exercises of the imported plan.
6. Open the day before the approval and confirm that it still prescribes the
   programme that was effective on that date.
7. Export the active plan with the file picker, open the written file and
   confirm that it holds a plan document of the FitTrack format. Import it again
   and confirm that it is accepted.
8. Import a file that is not a plan, confirm that every problem is reported and
   that the broken document can be removed from the pending list.
9. Open the training activity and confirm that the heatmap and the completion rate
   match the recorded check-offs and that a day can be selected with one tap.
10. Open the Week screen and confirm that every weekday shows the focus of the
    plan of that date and that no weekday can be edited there. The settings
    screen has no weekly schedule section any more.
11. Import a plan document that describes fewer than seven weekdays and confirm
    that it is refused with the list of the missing weekdays.

## Data safety

- Room schema files in `app/schemas` are committed and match the database
  version in `AppDatabase`.
- Every schema change ships with a migration and a migration test.
- `python3 scripts/verify-room-migration.py` rebuilds every old schema, applies the
  migration statements of the source and checks the schema, the rows, the foreign
  keys and the unique indexes. It exits with a non-zero status when a check fails.
- Backup rules (`res/xml/backup_rules.xml`, `res/xml/data_extraction_rules.xml`)
  list exactly what leaves the device.
- The step counter baseline is fingerprinted with the device identity, so a
  restored backup cannot fabricate steps on another device.
- A migration never backfills a workout plan for a historical day, so an import
  cannot rewrite the past.
- The content hash of a waiting submission is unique, so the same document can
  never wait twice.
- The approved plan version is the only authority for the dates that it covers.
  The legacy weekly schedule and a stored day override only decide the dates
  that no version covers.

## Known limitations

- The Compose UI tests (`TrailUiTest`) need a debug target app and cannot run
  against an installed release build.
- R8 stays disabled: a minified build cannot be verified on a device without
  replacing the installed app.
- The Room migrations, the exercise completion over a database reopen and the
  full tracking gap classification are covered by the automated tests only; see
  `docs/V1_RELEASE_HANDOVER.md` for the exact split.
- The instrumentation suite `MainViewModelMutationTest` runs unexecuted on this
  machine, the completion of a rest day after the daily step goal was not shown
  on a device, and the warning of a legacy plan version that misses a weekday
  was not shown on a device. These are testing gaps, not confirmed defects; see
  "Phase M" of `docs/AUTONOMOUS_COMPLETION_PROGRESS.md`.
