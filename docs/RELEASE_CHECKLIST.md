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

## Data safety

- Room schema files in `app/schemas` are committed and match the database
  version in `AppDatabase`.
- Every schema change ships with a migration and a migration test.
- Backup rules (`res/xml/backup_rules.xml`, `res/xml/data_extraction_rules.xml`)
  list exactly what leaves the device.
- The step counter baseline is fingerprinted with the device identity, so a
  restored backup cannot fabricate steps on another device.

## Known limitations

- The Compose UI tests (`TrailUiTest`) need a debug target app and cannot run
  against an installed release build.
- R8 stays disabled: a minified build cannot be verified on a device without
  replacing the installed app.
- The Room migrations, the exercise completion over a database reopen and the
  full tracking gap classification are covered by the automated tests only; see
  `docs/V1_RELEASE_HANDOVER.md` for the exact split.
