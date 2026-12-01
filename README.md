# PhysioTrack QA

Offline-first Android app for Thaha's physiotherapy appointments and advance-session packages.

## Stack
- Kotlin, Jetpack Compose, Material 3
- Room / SQLite local database
- MVVM-style ViewModel + StateFlow
- AlarmManager for appointment reminders (15 minutes before)
- WorkManager for the daily schedule summary
- Android share sheet for JSON backup; Storage Access Framework for JSON import

## Build

Requirements: JDK 17, Android SDK Platform 35, Android Build Tools 35.x, and an internet connection for the first Gradle/dependency download.

```bash
# Linux / macOS
./gradlew assembleDebug

# Windows
.\gradlew.bat assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

The included `gradlew` / `gradlew.bat` bootstrap the pinned Gradle 8.9 distribution into the user's Gradle cache. This workspace did not contain an Android SDK, Gradle installation, or cached Gradle wrapper JAR, and outbound DNS/network access was unavailable, so an APK could not be compiled or verified here. The project should be built on a machine with the requirements above.

## Data rules
- A client buys an advance package; there is no per-session invoice logic.
- Completing a scheduled appointment decrements remaining sessions once.
- Cancelling a scheduled appointment does not change the balance.
- Remaining sessions do not expire at month end.
- Adding a package adds the new session count and advance amount to the client's running totals.
- Client and appointment records are stored locally in Room.

## Reminders and Android permissions
- Android 13+ notification permission is requested at startup.
- Android 12+ exact-alarm access is user-controlled. The Settings screen links to the system permission page. If exact alarms are unavailable, an inexact alarm is scheduled instead.
- Daily summary is scheduled as a 24-hour periodic WorkManager task with its first run aligned to the next 8:00 AM. Android may defer WorkManager execution to preserve battery.

## Backup
Export shares a JSON backup through Android's share sheet. Import opens a JSON document and replaces the current local database. Keep a second copy of backups somewhere safe before importing.

## Notes / current implementation boundaries
- This is an initial functional build, not a Play Store release candidate. Test reminder delivery on the target phone and Android version.
- Appointment date/time is entered in local device time using `YYYY-MM-DD` and `HH:MM`.
- WhatsApp opens a prefilled English reminder. The reminder text automatically switches to the advance-renewal message when one or fewer sessions remain.
- The UI supports appointment completion and cancellation; session notes are stored by the data model but the initial UI currently completes without prompting for a note.
- Import/export includes clients, appointments and package renewal history.
