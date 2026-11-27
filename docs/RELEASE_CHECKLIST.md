# Release checklist

Run every step before a release build is published. The release signing key
lives in `keystore.properties`, which is never committed.

## Verify

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
./gradlew :app:validateDebugScreenshotTest
./gradlew :app:assembleRelease
```

`lintDebug` fails on warnings as well as errors. The dependency version
checks are disabled in the build; review available upgrades manually.

## Device smoke test

The release build must be installed with `adb install -r` over the existing
install so the Room database and the settings store survive.

1. Open the app: Today shows the current day, Week shows the current week.
2. Walk a few steps and confirm the step count rises on Today.
3. Open a past day from Week, change an exercise check-off, and confirm the
   change is stored for that date only.
4. Confirm the longest streak never drops below the stored high-water mark.
5. Confirm the tracking notification is visible and the service survives the
   screen being turned off.

## Data safety

- Room schema files in `app/schemas` are committed and match the database
  version in `AppDatabase`.
- Every schema change ships with a migration and a migration test.
- Backup rules (`res/xml/backup_rules.xml`, `res/xml/data_extraction_rules.xml`)
  list exactly what leaves the device.

## Known limitations

- The Compose UI tests (`TrailUiTest`) need a debug target app and cannot run
  against an installed release build.
- R8 stays disabled: a minified build cannot be verified on a device without
  replacing the installed app.
