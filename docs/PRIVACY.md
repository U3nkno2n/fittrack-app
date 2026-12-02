# FitTrack privacy

What FitTrack stores, what it asks for and what leaves the phone.

- [Network behaviour](#network-behaviour)
- [Permissions](#permissions)
- [What is stored](#what-is-stored)
- [Backup and restore](#backup-and-restore)
- [No account, no advertising, no subscription](#no-account-no-advertising-no-subscription)

Related documents: [Features](FEATURES.md) · [Architecture](ARCHITECTURE.md) ·
[Building](BUILDING.md)

## Network behaviour

**FitTrack has no network access at all.**

The application declares no `INTERNET` permission in `AndroidManifest.xml`, and it has no HTTP
client, no analytics SDK, no crash reporting and no telemetry library among its dependencies. The
only way data could leave the device is a permission that the app does not have.

This is the reason why FitTrack needs no account, asks for no personal data and shows no
advertising: there is nowhere for an advertisement to be fetched from.

The app itself opens no connection. The only transfer of the data is the one of the operating
system, when it transfers a backup to another device; that is described in
[Backup and restore](#backup-and-restore).

## Permissions

| Permission | Why |
| --- | --- |
| `ACTIVITY_RECOGNITION` | Required for the step counter and for the `health` foreground service. Requested at setup, recoverable from Settings. |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_HEALTH` | The tracking service runs as a foreground service so it keeps counting in the background. |
| `RECEIVE_BOOT_COMPLETED` | Restarts tracking after a reboot. |
| `POST_NOTIFICATIONS` | Shows the ongoing tracking notification. Tracking keeps running when it is denied. |

The step counter is declared as an optional feature (`android.hardware.sensor.stepcounter` with
`required="false"`), so the app can still be installed on a device without it. Without a step
counter there are no steps to count.

No storage permission is requested. The database and the preferences live in the private storage of
the app. A plan file is read from the location that the user selected with the system file picker,
and only its parsed content is kept — as a pending submission in the database. The export writes
to the location that the user chose, and nothing else is written outside of the app.

## What is stored

Everything FitTrack knows stays on the device, in two stores:

| Store | Content |
| --- | --- |
| Room database (`fittrack.db`) | The steps and the tracking status of every day, the exercise check-offs per date, the step counter baseline with its device fingerprint, the tracking session, the workout plans with their versions, the pending submissions and the snapshots of the finished days. |
| DataStore (`fittrack_settings.preferences_pb`) | The daily step goal, the current and the longest streak, the start of the history, the exercise tracking boundary and the device identity of the step counter baseline. |

The imported plan documents are stored in the pending submissions until they are approved or
removed. A document that could not be read is stored nowhere.

The step counter baseline is the only device-bound value in the store. It is fingerprinted with
the device identity (`ANDROID_ID`) and is discarded when it comes from another device or from a
previous boot, so a restored backup can never fabricate steps.

## Backup and restore

Android's backup is enabled, and the backup rules list exactly what is included: the Room
database and the preferences file. Nothing else of the app is backed up.

A restored baseline is not comparable with the counter of the new device, so it is discarded
instead of being counted. The history of the restored days is kept, but no steps are invented for
them.

## No account, no advertising, no subscription

| Claim | Why it holds |
| --- | --- |
| No account | The app has no sign-in, no registration and no user identity. The setup asks for the step goal and the activity permission, nothing else. |
| No advertising | There is no advertising SDK among the dependencies, and no network access to fetch an advertisement with. |
| No subscription | There is no billing library and no paid feature. Every feature of the app is part of the release. |
| No telemetry | There is no analytics or crash reporting SDK, and no network access to send anything with. |
| No internet permission | `android.permission.INTERNET` is not declared in the manifest. |
