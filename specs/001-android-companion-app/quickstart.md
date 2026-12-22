# Quickstart Validation Guide: Optional Android Companion App

**Feature**: `001-android-companion-app` | **Plan**: [plan.md](./plan.md) | **Protocol**: [wear-datalayer-protocol.md](./contracts/wear-datalayer-protocol.md)

## Prerequisites

- JDK 21 (toolchain configured for JVM 17 target).
- Android SDK with `compileSdk 37.1` / `targetSdk 36` installed.
- Offline Robolectric SDK 34 artifact configured via `syncRobolectricSdk` and `robolectricSdk34` (`gradle/libs.versions.toml`).
- For manual end-to-end validation: paired Wear OS watch (`minSdk 34`) and Android phone (`minSdk 29`).

## Automated Verification Suite

Run from the repository root once all modules are implemented:

```powershell
./gradlew :shared:test :app:testDebugUnitTest :mobile:testDebugUnitTest :app:koverHtmlReportDebug :app:koverVerifyDebug :mobile:koverHtmlReportDebug :mobile:koverVerifyDebug detekt ktlintCheck :app:lintDebug :mobile:lintDebug :app:compileDebugAndroidTestKotlin :mobile:compileDebugAndroidTestKotlin :app:assembleDebug :mobile:assembleDebug :app:assembleStaging :mobile:assembleStaging
```

Expected outcome:
- All tasks exit with code `0`.
- Kover line coverage is `>= 58%` on debug variants for both `:app` and `:mobile`.
- Detekt and Ktlint report zero violations.

## Post-Build Audits

1. **Merged manifests** (`:app` and `:mobile`, `debug` and `staging`):
   - `android.permission.INTERNET` is absent.
   - `android:allowBackup="false"` is present.
   - `com.google.android.wearable.standalone="true"` is present on `:app`.
2. **Localization & emoji audit**:
   - Strict key parity between `values/strings.xml` and `values-fr/strings.xml` in `:app` and `:mobile`.
   - Zero emoji characters in UI strings and notifications.
3. **R8 capability retention**:
   - Verify `@array/android_wear_capabilities` (`precious_watch` / `precious_companion`) survives resource shrinking in both `:app` and `:mobile` `staging` APKs.

## Manual End-to-End Scenarios (Paired Watch + Phone)

1. **Install matching builds**: Install `app-debug.apk` on the watch and `mobile-debug.apk` on the paired phone (shared `com.diabb.precioustracker.debug` + debug key).
2. **Watch autonomy**: Uninstall `:mobile` and verify Start / Pause / Resume / Finish, Tile, and Complication work with zero Logcat errors.
3. **Initial sync**: Reinstall `:mobile`, open it, verify "Connected" status banner with watch name and synced snapshot data matching the watch.
4. **Bidirectional commands**: Run Start -> Pause -> Resume -> Finish from phone (verify watch + Tile + Complication update), then mutate from watch (verify open phone updates within ~2s).
5. **Offline read-only & SAF export**: Disable Bluetooth on phone -> verify read-only banner with last sync timestamp, disabled write controls, readable History/Medical/Settings, and working offline JSON export with unencrypted warning. Re-enable Bluetooth -> verify automatic reconnect & resync.
6. **Cross-device backup round-trip**: Export JSON on phone -> import while connected (`ALREADY_UP_TO_DATE`), modify a session or spermogram, re-import -> verify restoration without duplicates.
7. **Battery sanity**: Confirm zero repeating sync wakeups in standby via Android Studio Profiler / Battery Historian when companion is out of range or closed.
