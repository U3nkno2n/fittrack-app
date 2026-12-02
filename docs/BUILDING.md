# Building FitTrack

Everything that is needed to build, test and sign FitTrack from the source.

- [Prerequisites](#prerequisites)
- [Build](#build)
- [Test](#test)
- [The migration verification](#the-migration-verification)
- [Signing](#signing)
- [Continuous integration](#continuous-integration)
- [Install an update without losing data](#install-an-update-without-losing-data)

Related documents: [Architecture](ARCHITECTURE.md) · [Features](FEATURES.md) ·
[Privacy](PRIVACY.md)

## Prerequisites

| Requirement | Version |
| --- | --- |
| JDK | 17 |
| Android Gradle Plugin | 8.13.2 |
| Gradle | 8.13 (the wrapper downloads it) |
| Kotlin | 2.3.21 |
| Android SDK | compile and target SDK 36, build tools for API 36 |
| JDK for the CI | Temurin 17 |

The build needs an `Android SDK` with the platform of API 36 and the build tools. Point the build
at your SDK with a `local.properties` file in the root of the repository:

```properties
sdk.dir=/path/to/Android/sdk
```

The repository has a single module, `app`. The application id is `com.fittrack.app`, the minimum
SDK is 29 (Android 10) and the target SDK is 36.

## Build

```bash
./gradlew :app:assembleDebug      # debug APK
./gradlew :app:assembleRelease    # signed release APK
```

The release APK is written to `app/build/outputs/apk/release/app-release.apk`.

The release build is not minified (R8 stays off) so that the exact build can be verified on the
device.

## Test

```bash
./gradlew :app:testDebugUnitTest          # JVM unit tests
./gradlew :app:lintDebug                  # Android lint, warnings are errors
./gradlew :app:validateDebugScreenshotTest# screenshot reference validation
./gradlew :app:assembleDebug :app:assembleRelease
```

The JVM suite covers the domain rules, the Room migrations, the repositories and the Compose
screens. The screens run with Robolectric, so they need no device.

`lintDebug` treats warnings as errors. The three dependency version checks stay disabled, because
they report available upgrades rather than a code quality problem.

The instrumentation tests live in `app/src/androidTest` and need a connected device or an
emulator:

```bash
./gradlew :app:connectedDebugAndroidTest
```

## The migration verification

The chain of the Room migrations is verified statically as well:

```bash
python3 scripts/verify-room-migration.py
```

The script rebuilds every old schema from the exported schemas, applies the migration statements
that the Kotlin source really runs and compares the result with the exported schema of the new
version. It also checks that the existing rows survive, that no foreign key is broken, that no
unique index holds a duplicate and that the duplicate cleanup of a migration really removes the
older rows. It exits with a non-zero status when a check fails, so it runs in the continuous
integration as well.

## Signing

The release build is signed with the key described in `keystore.properties`, which is never
committed. `keystore.properties` needs `storeFile`, `storePassword`, `keyAlias` and
`keyPassword`; `./gradlew :app:validateReleaseSigning` fails with a readable message when the
configuration is incomplete.

The signing identity of a release has to stay the same, otherwise Android refuses the update and
the installation has to be removed — and with it the history.

## Continuous integration

`.github/workflows/ci.yml` runs on every push and pull request against `main`:

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
python3 scripts/verify-room-migration.py
```

## Install an update without losing data

```bash
adb install -r app/build/outputs/apk/release/app-release.apk
```

`install -r` keeps the application data, so the Room database and the DataStore survive the
update. The release key must stay the same for an update to be accepted; a different key forces an
uninstall and the loss of the history.

Do not uninstall the app and do not clear its data during an update. The steps, the history, the
streaks and the stored workout plans are kept, and the update does not change them.
