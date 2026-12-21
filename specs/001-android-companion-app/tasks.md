# Tasks: Optional Android Companion App

**Input**: Design documents from `/specs/001-android-companion-app/`

**Prerequisites**: [plan.md](./plan.md), [spec.md](./spec.md), [research.md](./research.md), [data-model.md](./data-model.md), [contracts/wear-datalayer-protocol.md](./contracts/wear-datalayer-protocol.md), [quickstart.md](./quickstart.md)

**Tests**: Included per Constitution Principle V (unit, repository, ViewModel, Robolectric Compose UI, and smoke instrumented tests; Kover debug line coverage `>= 58%`).

**Organization**: Tasks are grouped by user story (`US1`–`US5`) to enable independent implementation and testing after shared foundation completion.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: Maps task to user story from `spec.md` (`US1`–`US5`); omitted for Setup, Foundational, and Polish phases
- Exact file paths relative to repository root (`C:\Users\Gwenael\AndroidStudioProjects\PreciousTracker`)

---

## Phase 1: Setup (Governance, ADR-07 & Multi-Module Config)

**Purpose**: Record ADR-07 privacy/architecture governance and wire the 3-module Gradle build (`:shared`, `:app`, `:mobile`).

- [ ] T001 [P] Document 3-module topology (`:shared`, `:app`, `:mobile`) and ADR-07 local-only Wear OS Data Layer in `docs/ARCHITECTURE.md`
- [ ] T002 [P] Document optional Android companion privacy disclosures (zero `INTERNET`, no `DataClient` cloud, `isNearby` local link via Play Services Wearable, `allowBackup="false"`, unencrypted SAF JSON exports) in `PRIVACY.md`
- [ ] T003 [P] Update Section 1 (ADR-07 / `standalone=true` / zero `INTERNET`) and Section 3 (3-module verification command) in `AGENTS.md`
- [ ] T004 Add `:shared` and `:mobile` module includes in `settings.gradle.kts`
- [ ] T005 Declare `kotlin.jvm` plugin (`apply false`) in `build.gradle.kts`
- [ ] T006 Add `play-services-wearable` (`20.0.1`), `kotlinx-coroutines-play-services` (`1.11.0`), `compose-material3`, `compose-ui-graphics`, and `kotlin-jvm` plugin entries in `gradle/libs.versions.toml`

---

## Phase 2: Foundational (`:shared`, `:app` Data Layer & `:mobile` Core)

**Purpose**: Core shared contracts, watch Data Layer bridge, and mobile app infrastructure required before user story UI phases.

**CRITICAL**: No user story work can begin until this phase is complete.

### `:shared` Pure Kotlin JVM Module

- [ ] T007 Create pure Kotlin JVM Gradle config (`java-library`, `kotlin.jvm`, `kotlin.serialization`, JDK 21 / JVM 17, Detekt, Ktlint, JUnit 4) in `shared/build.gradle.kts`
- [ ] T008 [P] Define protocol constants (`PROTOCOL_VERSION`, capabilities, paths, `MAX_TRANSFER_BYTES`, `COMMAND_TIMEOUT_MS`) per `contracts/wear-datalayer-protocol.md` in `shared/src/main/kotlin/com/diabb/precioustracker/shared/protocol/WearProtocol.kt`
- [ ] T009 [P] Define `@Serializable` wire models (`CompanionSnapshot`, `SnapshotSettings`, `SnapshotSession`, `SnapshotSessionState`, `SnapshotSegment`, `SnapshotSpermTest`, `WatchCommand`, `WatchResponse`, `CommandStatus`) citing canonical field constraints `CompanionSnapshot.protocolVersion`, `SnapshotSettings.goalHours`, `SnapshotSettings.morningReminderHour`, `SnapshotSettings.morningReminderMinute`, `SnapshotSettings.eveningReminderHour`, `SnapshotSettings.eveningReminderMinute`, `SnapshotSettings.nextTestOverrideEpochMs`, `SnapshotSession.startedAtEpochMs`, `SnapshotSession.endedAtEpochMs`, `SnapshotSession.state`, `SnapshotSegment.endedAtEpochMs`, `SnapshotSpermTest.concentrationMillionPerMl`, `SnapshotSpermTest.mobilityPercent`, `SnapshotSpermTest.abstinenceDays`, `SnapshotSpermTest.note`, and `WatchResponse.status` from `data-model.md` in `shared/src/main/kotlin/com/diabb/precioustracker/shared/protocol/CompanionModels.kt`
- [ ] T010 [P] Implement `compress` and bounded anti-zip-bomb `decompressBounded` in `shared/src/main/kotlin/com/diabb/precioustracker/shared/protocol/GzipCodec.kt`
- [ ] T011 [P] Move `BackupPayloadV1` (+ `BackupSettings`, `BackupSession`, `BackupSegment`, `BackupSpermTest`) and add `CompanionSnapshot.toBackupPayload(exportedAtEpochMs)` in `shared/src/main/kotlin/com/diabb/precioustracker/shared/backup/BackupPayload.kt`
- [ ] T012 [P] Define shared domain constants (`DomainConstants.kt`) and move `DurationFormat.kt` in `shared/src/main/kotlin/com/diabb/precioustracker/shared/domain/DomainConstants.kt` and `shared/src/main/kotlin/com/diabb/precioustracker/shared/domain/DurationFormat.kt`
- [ ] T013 Implement pure `SnapshotAnalytics` (live progress, local-start-date daily summaries, streak, 7d/30d charts, daily average, overlap pre-check, 90-day next spermogram, WHO classification) in `shared/src/main/kotlin/com/diabb/precioustracker/shared/domain/SnapshotAnalytics.kt`
- [ ] T014 [P] Add wire serialization, gzip round-trip, and >2 MiB zip-bomb rejection tests in `shared/src/test/kotlin/com/diabb/precioustracker/shared/ProtocolAndCodecTest.kt`
- [ ] T015 [P] Add `SnapshotAnalytics` parity tests (midnight crossing, >24h overtime, streak, 30d window, WHO thresholds, `toBackupPayload`) in `shared/src/test/kotlin/com/diabb/precioustracker/shared/SnapshotAnalyticsTest.kt`

### `:app` Wear OS Data Layer Integration

- [ ] T016 Add `:shared`, `play-services-wearable`, and `kotlinx-coroutines-play-services` dependencies and bump `versionCode = 13` / `versionName = "2.4.0"` in `app/build.gradle.kts`
- [ ] T017 Refactor `BackupManager` to reuse `BackupPayloadV1` DTOs from `:shared` (preserving `BackupManagerTest` compatibility) in `app/src/main/java/com/diabb/precioustracker/core/backup/BackupManager.kt`
- [ ] T018 [P] Create `CompanionSync` interface (`notifyStateChanged()`) in `app/src/main/java/com/diabb/precioustracker/core/domain/CompanionSync.kt`
- [ ] T019 Inject `CompanionSync`, notify on all state/settings/spermogram/clearAll mutations, and add `applySettings(AppSettings)` and `buildCompanionSnapshot()` in `app/src/main/java/com/diabb/precioustracker/core/domain/TrackingController.kt`
- [ ] T020 Implement `@Singleton WearCompanionSync` (`400 ms` debounce, `GoogleApiAvailability` check, `FILTER_REACHABLE` + `isNearby == true`, gzipped `ChannelClient` push, `pushSnapshotToNode`) in `app/src/main/java/com/diabb/precioustracker/surfaces/companion/WearCompanionSync.kt`
- [ ] T021 Implement injectable `WatchCommandHandler` decoding `WatchCommand`, rejecting incompatible protocol versions with `CommandStatus.UNSUPPORTED_VERSION`, enforcing `SnapshotSpermTest.note` trimming/truncation (`data-model.md`), mapping `ManualSessionResult`/`RemoveWearTimeResult` to `WatchResponse.status` (`data-model.md`), and executing against `TrackingController` in `app/src/main/java/com/diabb/precioustracker/surfaces/companion/WatchCommandHandler.kt`
- [ ] T022 Implement `@AndroidEntryPoint WatchWearableListenerService` (`onRequest` via lifecycle-bound `serviceScope` + `withTimeout(COMMAND_TIMEOUT_MS)` + `TaskCompletionSource`, never `runBlocking`; `onChannelOpened` for `PATH_BACKUP_IMPORT_CHANNEL` with `isNearby` and `2 MiB` bound) in `app/src/main/java/com/diabb/precioustracker/surfaces/companion/WatchWearableListenerService.kt`
- [ ] T023 [P] Add `precious_watch` capability in `app/src/main/res/values/wear.xml`, R8 keep rule in `app/src/main/res/raw/keep.xml`, and register `WatchWearableListenerService` filters in `app/src/main/AndroidManifest.xml`
- [ ] T024 Bind `CompanionSync -> WearCompanionSync` in `app/src/main/java/com/diabb/precioustracker/core/di/CoreModule.kt` and provide `FakeCompanionSync` in `app/src/test/java/com/diabb/precioustracker/PreciousTestRule.kt`
- [ ] T025 Add RPC command handler tests (all commands, overlap/futureEnd/notes, invalid payload, `CompanionSync` notifications) in `app/src/test/java/com/diabb/precioustracker/surfaces/companion/WatchCommandHandlerTest.kt`

### `:mobile` Companion Foundations

- [ ] T026 Create `:mobile` Gradle config (`namespace = "com.diabb.precioustracker.mobile"`, `applicationId = "com.diabb.precioustracker"`, `minSdk = 29`, `targetSdk = 36`, `compileSdk = 37.1`, `versionCode = 100013`, `versionName = "2.4.0"`, `localeFilters += listOf("en", "fr")`, `debug`/`release`/`staging`, `checkReleaseSigning`, `forbiddenStagingTasks`, Detekt, Ktlint, Kover `minBound(58)`, offline Robolectric SDK 34) in `mobile/build.gradle.kts`
- [ ] T027 [P] Create `:mobile` manifest (zero `INTERNET`, `allowBackup="false"`, `adjustResize`, `MobileWearableListenerService`), `precious_companion` `wear.xml`, R8 `keep.xml`, `data_extraction_rules.xml`, empty `proguard-rules.pro`, and `PreciousMobileApp.kt` in `mobile/src/main/AndroidManifest.xml`, `mobile/src/main/res/values/wear.xml`, `mobile/src/main/res/raw/keep.xml`, `mobile/src/main/res/xml/data_extraction_rules.xml`, `mobile/proguard-rules.pro`, and `mobile/src/main/java/com/diabb/precioustracker/mobile/PreciousMobileApp.kt`
- [ ] T028 [P] Implement atomic `LocalSnapshotStore` (`filesDir/companion_state_v1.json`, `.tmp` -> `fsync` -> atomic rename, `Mutex`, `StateFlow<CompanionSnapshot?>`) in `mobile/src/main/java/com/diabb/precioustracker/mobile/core/data/LocalSnapshotStore.kt`
- [ ] T029 Implement `WatchConnectionState`, `WatchBridge` interface, `DataLayerWatchBridge` (`GoogleApiAvailability`, `CapabilityClient` `precious_watch`, `isNearby == true`, `sendRequest` + `8_000 ms` timeout, `ChannelClient` gzipped import <= `2 MiB`), `MobileWearableListenerService` (bounded gzip decompress, verify `CompanionSnapshot.protocolVersion` per `data-model.md` and ignore incompatible versions cleanly -> `LocalSnapshotStore`), and `CompanionRepository` façade in `mobile/src/main/java/com/diabb/precioustracker/mobile/core/datalayer/`
- [ ] T030 [P] Create Material 3 dark OLED theme (`PreciousMobileTheme.kt` with `ConnectionBanner` & `PreciousHeroRing` Canvas), vector XML icons, and bilingual zero-emoji strings in `mobile/src/main/java/com/diabb/precioustracker/mobile/core/designsystem/PreciousMobileTheme.kt`, `mobile/src/main/res/values/strings.xml`, and `mobile/src/main/res/values-fr/strings.xml`
- [ ] T031 Implement Navigation 3 `@Serializable NavKey` routes (`TrackerTabKey`, `HistoryTabKey`, `MedicalTabKey`, `SettingsTabKey`, `DayDetailKey`, `AddSessionKey`, `RemoveWearTimeKey`, `AddSpermTestKey`) and edge-to-edge `MainActivity` (`enableEdgeToEdge()`, `window.isNavigationBarContrastEnforced = false`, `Scaffold` + M3 `NavigationBar` + `NavDisplay`) in `mobile/src/main/java/com/diabb/precioustracker/mobile/navigation/MobileRoutes.kt` and `mobile/src/main/java/com/diabb/precioustracker/mobile/MainActivity.kt`

**Checkpoint**: `:shared` tests pass, `:app` compiles and passes `WatchCommandHandlerTest`, `:mobile` compiles with navigation shell ready.

---

## Phase 3: User Story 1 - Live Wear Tracking & Remote Session Control (Priority: P1) 🎯 MVP

**Goal**: Display live wear progress on the phone and allow starting, pausing, resuming, and finishing wear sessions on a nearby watch while preserving 100% watch autonomy.

**Independent Test**: Open companion connected to watch, verify live 1s ring/duration updates and Start -> Pause -> Resume -> Finish round-trip; uninstall companion and verify watch works standalone with zero errors.

- [ ] T032 [P] [US1] Implement `TrackerViewModel` (combining `CompanionRepository` snapshot + connection state, 1s ticker while `SnapshotSession.state` is `ACTIVE`/`PAUSED` per `data-model.md`, overtime >24h flag, streak & next-test summary, RPC command loading/snackbar state) in `mobile/src/main/java/com/diabb/precioustracker/mobile/feature/tracker/TrackerViewModel.kt`
- [ ] T033 [US1] Implement `TrackerRoute` and stateless `@Immutable TrackerScreen` with `@Preview` (connection banner, `PreciousHeroRing`, live duration, goal, estimated end, >24h overtime warning, Start/Pause/Resume/Finish controls, streak & next-test cards) in `mobile/src/main/java/com/diabb/precioustracker/mobile/feature/tracker/TrackerScreen.kt`
- [ ] T034 [US1] Wire `TrackerRoute` into `TrackerTabKey` in `mobile/src/main/java/com/diabb/precioustracker/mobile/MainActivity.kt`
- [ ] T035 [P] [US1] Add unit tests for live progress, remote session commands, and disconnected state in `mobile/src/test/java/com/diabb/precioustracker/mobile/TrackerViewModelTest.kt`

**Checkpoint**: User Story 1 (MVP) is functional and independently testable.

---

## Phase 4: User Story 2 - Read-Only Offline Access & Automatic Resync (Priority: P2)

**Goal**: Allow full read-only browsing of the last cached snapshot when the watch is out of range, disable all mutating actions offline, and automatically resync on foreground resume or manual refresh.

**Independent Test**: Sync once, disconnect watch, verify read-only banner with last-sync timestamp and disabled write buttons across tabs, then reconnect and verify automatic resync and manual refresh.

- [ ] T036 [US2] Wire foreground resume `requestSync()` when connected, manual refresh trigger, and connection-banner states (`PlayServicesUnavailable`, `WatchAppNotInstalled`, `Disconnected` with last-sync timestamp, `Connected`) across `mobile/src/main/java/com/diabb/precioustracker/mobile/MainActivity.kt` and `mobile/src/main/java/com/diabb/precioustracker/mobile/core/datalayer/CompanionRepository.kt`
- [ ] T037 [P] [US2] Add atomic write/reload/corruption-recovery tests in `mobile/src/test/java/com/diabb/precioustracker/mobile/LocalSnapshotStoreTest.kt`
- [ ] T038 [P] [US2] Add repository tests for offline read-only gating, RPC success/overlap/timeout, `requestSync()`, and snapshot ingestion in `mobile/src/test/java/com/diabb/precioustracker/mobile/CompanionRepositoryTest.kt`

**Checkpoint**: Offline read-only mode and automatic/manual resync verified independently.

---

## Phase 5: User Story 3 - Detailed History, 7/30-Day Trends & Session Editing (Priority: P2)

**Goal**: Provide 7-day/30-day wear bar charts, stats, day detail inspection, and connected-only manual session addition, wear-time removal, and confirmed session deletion.

**Independent Test**: Toggle 7d/30d charts, open a day detail screen, add a manual session (verifying overlap/future-end rejection), remove a wear interval, and delete a session while connected.

- [ ] T039 [P] [US3] Implement `HistoryViewModel` (7d/30d toggle, `SnapshotAnalytics` summaries/charts, day detail state, local overlap pre-validation, connected-only `AddManualSession`/`RemoveWearTime`/`DeleteSession` commands citing `SnapshotSession.startedAtEpochMs`, `SnapshotSession.endedAtEpochMs`, and `SnapshotSegment.endedAtEpochMs` from `data-model.md`) in `mobile/src/main/java/com/diabb/precioustracker/mobile/feature/history/HistoryViewModel.kt`
- [ ] T040 [US3] Implement `HistoryRoute` and `@Immutable HistoryScreen` (7d/30d toggle, Canvas bar chart with goal line, streak/average/goal-met cards, daily list with `contentPadding`) in `mobile/src/main/java/com/diabb/precioustracker/mobile/feature/history/HistoryScreen.kt`
- [ ] T041 [US3] Implement `DayDetailScreen` (sessions/segments list, confirmed session delete `AlertDialog`, connected-only edit actions) in `mobile/src/main/java/com/diabb/precioustracker/mobile/feature/history/DayDetailScreen.kt`
- [ ] T042 [US3] Implement `SessionEditSheets` (`AddSession` with M3 `DatePickerDialog` + `TimePicker` and overlap/future-end pre-validation; `RemoveWearTime`) in `mobile/src/main/java/com/diabb/precioustracker/mobile/feature/history/SessionEditSheets.kt`
- [ ] T043 [US3] Wire `HistoryTabKey`, `DayDetailKey`, `AddSessionKey`, and `RemoveWearTimeKey` in `mobile/src/main/java/com/diabb/precioustracker/mobile/MainActivity.kt`
- [ ] T044 [P] [US3] Add unit tests for 7d/30d aggregation, overlap validation, and session mutations in `mobile/src/test/java/com/diabb/precioustracker/mobile/HistoryViewModelTest.kt`

**Checkpoint**: History browsing and connected session editing work end-to-end.

---

## Phase 6: User Story 4 - Spermogram Tracking & Full-Keyboard Notes (Priority: P3)

**Goal**: Display the 90-day spermogram countdown, WHO concentration chart/badges, and full notes, and allow connected users to add/delete spermograms and override/reset the next-test date with full phone keyboard support.

**Independent Test**: Adjust/reset next-test date, add a spermogram with concentration, mobility, abstinence days, and a multi-line note (<= 1,000 chars) without keyboard clipping, verify WHO classification, and delete with confirmation.

- [ ] T045 [P] [US4] Implement `MedicalViewModel` (90-day countdown, `SnapshotSettings.nextTestOverrideEpochMs` override/reset, WHO thresholds on `SnapshotSpermTest.concentrationMillionPerMl`, `SnapshotSpermTest.mobilityPercent` (`0..100`) and `SnapshotSpermTest.abstinenceDays` (`1..30`) validation, and `SnapshotSpermTest.note` `<= 1_000` chars per `data-model.md`) in `mobile/src/main/java/com/diabb/precioustracker/mobile/feature/medical/MedicalViewModel.kt`
- [ ] T046 [US4] Implement `MedicalRoute` and `@Immutable MedicalScreen` (90-day countdown card + `DatePickerDialog` override/reset, concentration chart with `1` / `15 M/mL` WHO thresholds, classification badges, full note cards, confirmed delete) in `mobile/src/main/java/com/diabb/precioustracker/mobile/feature/medical/MedicalScreen.kt`
- [ ] T047 [US4] Implement `AddSpermTestScreen` (full keyboard input with `imePadding()`, date picker, optional concentration/mobility/abstinence, multi-line note bounded to `1_000` chars) and wire `MedicalTabKey` + `AddSpermTestKey` in `mobile/src/main/java/com/diabb/precioustracker/mobile/feature/medical/AddSpermTestScreen.kt` and `mobile/src/main/java/com/diabb/precioustracker/mobile/MainActivity.kt`
- [ ] T048 [P] [US4] Add unit tests for 90-day countdown, WHO classification, note length clamping, and add/delete commands in `mobile/src/test/java/com/diabb/precioustracker/mobile/MedicalViewModelTest.kt`

**Checkpoint**: Medical tracking and full-keyboard spermogram entry work independently.

---

## Phase 7: User Story 5 - Synchronized Settings, Portable Backup & Full Data Wipe (Priority: P3)

**Goal**: Synchronize daily goal and watch reminders from the phone, support offline SAF JSON export (with unencrypted warning) and connected SAF JSON import (<= 2 MiB), and provide confirmed Clear All Data.

**Independent Test**: Update goal/reminders while connected, export backup while offline, re-import while connected (idempotent & restore), and confirm Clear All Data wipes watch + local cache.

- [ ] T049 [US5] Implement `exportBackupToUri(Uri)` (offline-capable from cached `CompanionSnapshot.toBackupPayload`) and `importBackupFromUri(Uri)` (bounded `2 MiB` read -> `ChannelClient` import) in `mobile/src/main/java/com/diabb/precioustracker/mobile/core/datalayer/CompanionRepository.kt`
- [ ] T050 [P] [US5] Implement `SettingsViewModel` (validating `SnapshotSettings.goalHours`, `SnapshotSettings.morningReminderHour`, `SnapshotSettings.morningReminderMinute`, `SnapshotSettings.eveningReminderHour`, `SnapshotSettings.eveningReminderMinute` per `data-model.md`, SAF export/import state, confirmed `ClearAll` + cache purge) in `mobile/src/main/java/com/diabb/precioustracker/mobile/feature/settings/SettingsViewModel.kt`
- [ ] T051 [US5] Implement `SettingsRoute` and `@Immutable SettingsScreen` (goal slider/selector, watch reminder toggles & time pickers, SAF `CreateDocument` export with unencrypted warning, SAF `OpenDocument` import connected-only, confirmed danger-zone Clear All, paired watch & Play Services info) and wire `SettingsTabKey` in `mobile/src/main/java/com/diabb/precioustracker/mobile/feature/settings/SettingsScreen.kt` and `mobile/src/main/java/com/diabb/precioustracker/mobile/MainActivity.kt`
- [ ] T052 [P] [US5] Add unit tests for settings updates, offline SAF export, oversized/invalid import rejection, and `ClearAll` cache purge in `mobile/src/test/java/com/diabb/precioustracker/mobile/SettingsViewModelTest.kt` and `mobile/src/test/java/com/diabb/precioustracker/mobile/CompanionRepositoryTest.kt`

**Checkpoint**: All 5 user stories are independently implemented and unit-tested.

---

## Phase 8: Polish, CI/Release Multi-APK & Verification

**Purpose**: End-to-end UI/smoke tests, CI & Multi-APK release automation, and constitution compliance audits.

- [ ] T053 [P] Add Robolectric Compose UI tests covering all 4 bottom-nav tabs, offline read-only state, spermogram note entry, and system 12h/24h time formatting in `mobile/src/test/java/com/diabb/precioustracker/mobile/MobileScreensTest.kt`
- [ ] T054 [P] Add instrumented smoke test in `mobile/src/androidTest/java/com/diabb/precioustracker/mobile/MobileSmokeInstrumentedTest.kt`
- [ ] T055 [P] Extend CI jobs (`Quality & Unit Tests`, `Lint & Debug APK`, `Staging R8 Check`) for `:shared` and `:mobile` in `.github/workflows/ci.yml`
- [ ] T056 [P] Extend release workflow for Multi-APK `versionName` check (`:app` and `:mobile`), shared `KEYSTORE_BASE64` signing, and dual APK + `.sha256` + `mapping.txt` publishing in `.github/workflows/release.yml`
- [ ] T057 Run full automated Gradle verification suite from `specs/001-android-companion-app/quickstart.md` across `:shared`, `:app`, and `:mobile`
- [ ] T058 Execute post-build audits from `specs/001-android-companion-app/quickstart.md` (merged `debug`/`staging` manifests for zero `INTERNET`, `allowBackup="false"`, `standalone="true"` on `:app`; EN/FR parity & zero emoji; `@array/android_wear_capabilities` retention in `staging` R8 APKs)

---

## Dependencies & Execution Order

### Phase Dependencies

- **Phase 1 (Setup)**: Starts immediately.
- **Phase 2 (Foundational)**: Depends on Phase 1; **BLOCKS** Phases 3–7.
  - Within Phase 2: `:shared` (T007–T015) -> `:app` Data Layer (T016–T025) and `:mobile` Foundations (T026–T031) can run in parallel once `:shared` builds.
- **Phases 3–7 (User Stories)**: All depend on Phase 2 completion.
  - Recommended sequential priority order: `US1 (P1)` -> `US2 (P2)` -> `US3 (P2)` -> `US4 (P3)` -> `US5 (P3)`.
  - `US3`, `US4`, and `US5` are mutually independent once Phase 2 is done.
- **Phase 8 (Polish & CI)**: Depends on Phases 3–7.

### Parallel Execution Examples

- **Phase 1**: T001, T002, T003 (docs) in parallel while T004–T006 update Gradle config.
- **Phase 2 (`:shared`)**: T008, T009, T010, T011, T012 in parallel after T007; T014 and T015 in parallel after T013.
- **Phase 2 (`:app` + `:mobile`)**: `:app` Data Layer (T016–T025) and `:mobile` Foundations (T026–T031) in parallel once `:shared` compiles.
- **Phase 8**: T053, T054, T055, T056 in parallel before T057–T058.

## Implementation Strategy

- **MVP First**: Complete Phase 1 + Phase 2 + Phase 3 (`US1`) to get a working, testable watch-to-phone live tracker and remote session controller.
- **Incremental Delivery**: Add `US2` (offline read-only & resync), then `US3` (History 7d/30d & editing), `US4` (Medical & notes), `US5` (Settings & SAF backups), and finish with Phase 8 (UI/smoke tests, CI/release, and post-build audits).
