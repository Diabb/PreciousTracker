# Implementation Plan: Optional Android Companion App

**Branch**: `feat/companion-app` | **Date**: 2026-12-21 | **Spec**: [spec.md](./spec.md)

**Note**: Reference source: `docs/COMPANION_APP_PLAN.md` and `.specify/memory/constitution.md` v1.0.0.

## Summary

Add an optional native Android companion app (`:mobile`) and a pure Kotlin JVM shared module (`:shared`) to the PreciousTracker mono-repo, connected to the existing Wear OS app (`:app`) over **local-only** Wear OS Data Layer primitives (`CapabilityClient`, `MessageClient.sendRequest()`, `ChannelClient`) strictly filtered on `node.isNearby == true`. The watch remains the sole writable source of truth (`standalone = true`, Room + DataStore), while `:mobile` operates read-only offline from an atomic JSON snapshot cache (`filesDir/companion_state_v1.json`). V1 delivers live tracking & remote controls, 7/30-day history & session editing, spermograms with full-keyboard notes (<= 1,000 chars), synchronized settings, SAF JSON backup export/import (<= 2 MiB), and confirmed Clear All.

## Technical Context

**Language/Version**: Kotlin `2.4.21` (JDK 21 toolchain, JVM 17 target), AGP `9.5.3`, Gradle `9.9.4`

**Primary Dependencies**: `compose-bom:2026.12.00`, `androidx.compose.material3:material3`, `androidx.navigation3` `1.2.2`, `hilt` `2.61`, `kotlinx-serialization-json` `1.13.0`, `kotlinx-collections-immutable` `0.5.2`, `com.google.android.gms:play-services-wearable:20.0.1`, `org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.11.0`, existing `:app` Room `2.8.5`, DataStore `1.3.0`, Wear Compose `1.7.2`

**Storage**: Watch Room (`precious_v2.db`) + DataStore (`precious_v2_prefs`) as sole writable source of truth; Phone atomic JSON file (`filesDir/companion_state_v1.json`) for read-only offline cache

**Testing**: JUnit `4.13.2`, MockK `1.14.13`, Turbine `1.2.1`, Coroutines Test `1.11.0`, Robolectric `4.18.1` offline SDK 34 (`14-robolectric-10818077-i7`), Compose UI Test, Kover `0.9.11` (`>= 58%` debug line coverage), Detekt `1.23.8`, Ktlint `15.0.1`

**Target Platform**: `:shared` (JVM 17), `:app` (Wear OS `minSdk 34`, `targetSdk 36`, `compileSdk 37.1`), `:mobile` (Android `minSdk 29`, `targetSdk 36`, `compileSdk 37.1`)

**Project Type**: Multi-module Android + Wear OS mono-repo (`:shared`, `:app`, `:mobile`)

**Performance Goals**: RPC command round-trip < 3s nearby; watch mutation reflected on nearby phone < 2s (`400 ms` watch debounce + ~5 KiB gzipped snapshot); zero background polling or wakeups when companion is absent or out of range

**Constraints**: Zero `android.permission.INTERNET`, `android:allowBackup="false"`, `com.google.android.wearable.standalone="true"` on `:app`, `node.isNearby == true` only (no `DataClient` cloud), `2 MiB` max transfer bound, `8_000 ms` command timeout, EN/FR parity, zero emoji, Multi-APK shared `applicationId` (`com.diabb.precioustracker` / `.debug`) with distinct `versionCode` (`:app` `13`, `:mobile` `100013`)

**Scale/Scope**: 3 Gradle modules, 4 bottom-nav tabs + 4 detail/editor routes in `:mobile`, ~1 year of wear data (~45 KiB raw JSON / ~5 KiB gzipped)

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle / Gate | Status (Pre-Phase 0) | Status (Post-Phase 1) | Evidence |
|---|---|---|---|
| **I. Privacy-First & Offline Autonomy** | PASS | PASS | Zero `INTERNET` on `:app` & `:mobile`, `allowBackup="false"`, `standalone="true"` on `:app`, `CapabilityClient` + `MessageClient.sendRequest` + `ChannelClient` with `isNearby == true` and `GoogleApiAvailability` check; `DataClient` excluded (ADR-07). |
| **II. Single Source of Truth & Data Integrity** | PASS | PASS | Watch Room/DataStore sole writable store; `:mobile` read-only via atomic `companion_state_v1.json`; `BackupPayloadV1` moved to `:shared` (2 MiB bounded, idempotent). |
| **III. Strict UDF & Lifecycle Safety** | PASS | PASS | `XxxRoute` + `@Immutable XxxScreen`, `TrackingController` calls `CompanionSync.notifyStateChanged()`, `enableEdgeToEdge()`, `window.isNavigationBarContrastEnforced = false`, `adjustResize` + `imePadding()`, `contentPadding`. |
| **IV. Bilingual Parity & Zero-Emoji UI** | PASS | PASS | `localeFilters += listOf("en", "fr")`, strict `values/strings.xml` / `values-fr/strings.xml` parity, zero emoji, system 12h/24h format. |
| **V. Lean Architecture, Testing & Build Hygiene** | PASS | PASS | `:shared` pure Kotlin JVM prevents wire drift; no Room on `:mobile`; XML vector icons; `res/raw/keep.xml` for capabilities; offline Robolectric SDK 34; Kover `>= 58%`. |
| **Packaging & Security Constraints** | PASS | PASS | Shared `applicationId` + signing, distinct `namespace` & `versionCode` (`13` vs `100013`), `staging` `.debug` + `forbiddenStagingTasks` + `checkReleaseSigning`, `2 MiB` & `8_000 ms` bounds, `400 ms` debounce, no `runBlocking`. |
| **Documentation & Quality Gates** | PASS | PASS | Step 0 updates `docs/ARCHITECTURE.md` (ADR-07), `PRIVACY.md`, `AGENTS.md`; CI/release workflows updated for `:shared` and `:mobile`. |

## Project Structure

### Documentation (this feature)

```text
specs/001-android-companion-app/
├── spec.md                                # Feature specification
├── plan.md                                # This file
├── research.md                            # Phase 0 architectural decisions
├── data-model.md                          # Phase 1 entities, schemas, validation & state transitions
├── quickstart.md                          # Phase 1 automated & manual validation guide
├── contracts/
│   └── wear-datalayer-protocol.md         # Phase 1 wire protocol & Data Layer contract
└── checklists/
    └── requirements.md                    # Specification quality checklist (16/16 pass)
```

### Source Code (repository root)

```text
settings.gradle.kts                        # include(":shared", ":app", ":mobile")
build.gradle.kts                           # declare kotlin.jvm plugin apply false
gradle/libs.versions.toml                  # play-services-wearable, coroutines-play-services, compose-material3, kotlin-jvm
docs/ARCHITECTURE.md                       # 3-module topology + ADR-07
PRIVACY.md                                 # Optional companion privacy disclosure
AGENTS.md                                  # ADR-07 invariant + 3-module verification command
.github/workflows/
├── ci.yml                                 # Add :shared & :mobile checks
└── release.yml                            # Multi-APK version check, signing & publishing

shared/
├── build.gradle.kts                       # Pure Kotlin JVM (toolchain 21 / target 17, serialization, Detekt, Ktlint)
└── src/
    ├── main/kotlin/com/diabb/precioustracker/shared/
    │   ├── protocol/
    │   │   ├── WearProtocol.kt
    │   │   ├── CompanionModels.kt
    │   │   └── GzipCodec.kt
    │   ├── backup/
    │   │   └── BackupPayload.kt
    │   └── domain/
    │       ├── DomainConstants.kt
    │       ├── DurationFormat.kt
    │       └── SnapshotAnalytics.kt
    └── test/kotlin/com/diabb/precioustracker/shared/
        ├── ProtocolAndCodecTest.kt
        └── SnapshotAnalyticsTest.kt

app/
├── build.gradle.kts                       # :shared, play-services-wearable, coroutines-play-services, versionCode=13 (2.4.0)
└── src/
    ├── main/
    │   ├── AndroidManifest.xml            # WatchWearableListenerService (REQUEST_RECEIVED + CHANNEL_EVENT)
    │   ├── res/
    │   │   ├── values/wear.xml            # precious_watch capability
    │   │   └── raw/keep.xml               # R8 keep @array/android_wear_capabilities
    │   └── java/com/diabb/precioustracker/
    │       ├── core/backup/BackupManager.kt
    │       ├── core/di/CoreModule.kt
    │       ├── core/domain/CompanionSync.kt
    │       ├── core/domain/TrackingController.kt
    │       └── surfaces/companion/
    │           ├── WearCompanionSync.kt
    │           ├── WatchCommandHandler.kt
    │           └── WatchWearableListenerService.kt
    └── test/java/com/diabb/precioustracker/
        ├── PreciousTestRule.kt            # FakeCompanionSync
        └── surfaces/companion/WatchCommandHandlerTest.kt

mobile/
├── build.gradle.kts                       # applicationId=com.diabb.precioustracker, minSdk=29, versionCode=100013 (2.4.0)
├── proguard-rules.pro                     # Empty (consumer rules only)
└── src/
    ├── main/
    │   ├── AndroidManifest.xml            # Zero INTERNET, allowBackup=false, adjustResize, MobileWearableListenerService
    │   ├── res/
    │   │   ├── values/wear.xml            # precious_companion capability
    │   │   ├── values/strings.xml         # EN strings (zero emoji)
    │   │   ├── values-fr/strings.xml      # FR strings (strict parity, zero emoji)
    │   │   ├── raw/keep.xml               # R8 keep @array/android_wear_capabilities
    │   │   └── xml/data_extraction_rules.xml
    │   └── java/com/diabb/precioustracker/mobile/
    │       ├── PreciousMobileApp.kt
    │       ├── MainActivity.kt
    │       ├── navigation/MobileRoutes.kt
    │       ├── core/
    │       │   ├── data/LocalSnapshotStore.kt
    │       │   ├── datalayer/
    │       │   │   ├── WatchConnectionState.kt
    │       │   │   ├── WatchBridge.kt
    │       │   │   ├── DataLayerWatchBridge.kt
    │       │   │   ├── MobileWearableListenerService.kt
    │       │   │   └── CompanionRepository.kt
    │       │   └── designsystem/PreciousMobileTheme.kt
    │       └── feature/
    │           ├── tracker/   (TrackerViewModel.kt, TrackerScreen.kt)
    │           ├── history/   (HistoryViewModel.kt, HistoryScreen.kt, DayDetailScreen.kt, SessionEditSheets.kt)
    │           ├── medical/   (MedicalViewModel.kt, MedicalScreen.kt, AddSpermTestScreen.kt)
    │           └── settings/  (SettingsViewModel.kt, SettingsScreen.kt)
    ├── test/java/com/diabb/precioustracker/mobile/
    │   ├── LocalSnapshotStoreTest.kt
    │   ├── CompanionRepositoryTest.kt
    │   ├── TrackerViewModelTest.kt
    │   ├── HistoryViewModelTest.kt
    │   ├── MedicalViewModelTest.kt
    │   ├── SettingsViewModelTest.kt
    │   └── MobileScreensTest.kt
    └── androidTest/java/com/diabb/precioustracker/mobile/
        └── MobileSmokeInstrumentedTest.kt
```

**Structure Decision**: 3-module Gradle mono-repo (`:shared`, `:app`, `:mobile`) keeping the existing `:app` module name untouched so git history, CI caches, and watch builds stay clean.

## Complexity Tracking

| Addition / Deviation | Why Needed | Simpler Alternative Rejected Because |
|---|---|---|
| New `:shared` Kotlin JVM module | Single source of truth for `@Serializable` wire DTOs, `BackupPayloadV1`, protocol constants, `GzipCodec`, and `SnapshotAnalytics` shared by `:app` and `:mobile`. | Duplicating DTOs and calculations across `:app` and `:mobile` risks silent wire/backup drift and duplicated business logic. |
| No Room in `:mobile` (deliberate simplification) | Watch is the sole writable source of truth and `:mobile` is read-only offline. | Room + migrations on `:mobile` would duplicate schema, risk phantom state, and add unnecessary maintenance (~45 KiB raw JSON / ~5 KiB gzipped suffices for 1 year of data). |
