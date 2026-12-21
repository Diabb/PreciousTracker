# Phase 0 Research & Architectural Decisions: Optional Android Companion App

**Feature**: `001-android-companion-app` | **Date**: 2026-12-21 | **Spec**: [spec.md](./spec.md)

## 1. Local-Only Wear OS Data Layer (ADR-07)

- **Decision**: Use `CapabilityClient`, `MessageClient.sendRequest()`, and `ChannelClient` exclusively, checking `GoogleApiAvailability` before every call and filtering strictly on `node.isNearby == true`. Exclude `DataClient` completely.
- **Rationale**: Official Wear OS documentation (`training/wearables/data/client-types`) states that `DataClient` automatically backs up `DataItem` and `Asset` objects to Google Cloud. Using direct local-only RPC (`sendRequest`) and transient streams (`ChannelClient`) keeps sensitive health data off Google Cloud while preserving zero `INTERNET` permission on both `:app` and `:mobile`.
- **Alternatives considered**:
  - `DataClient`: Rejected due to automatic Google Cloud backup of health data, conflicting with Constitution Principle I and `PRIVACY.md`.
  - Custom local Bluetooth RFCOMM/GATT sockets: Rejected due to pairing complexity, background reliability issues, and OS battery overhead compared to Play Services Wearable.

## 2. Pure Kotlin JVM `:shared` Module

- **Decision**: Introduce a minimal pure Kotlin JVM Gradle module (`:shared`) hosting wire protocol constants, `@Serializable` DTOs (`CompanionSnapshot`, `WatchCommand`, `WatchResponse`), `GzipCodec`, `BackupPayloadV1`, `DomainConstants`, `DurationFormat`, and `SnapshotAnalytics`.
- **Rationale**: Guarantees compile-time wire compatibility between `:app` and `:mobile` and prevents divergence of WHO thresholds, streak logic, and midnight-attribution rules, with fast JVM-only unit tests.
- **Alternatives considered**:
  - Duplicating DTOs and calculations in `:app` and `:mobile`: Rejected due to high risk of silent serialization/protocol drift.
  - Kotlin Multiplatform (KMP): Rejected as unnecessary complexity since all targets are JVM/Android.

## 3. Atomic Local JSON Snapshot Cache on `:mobile`

- **Decision**: Persist the latest received `CompanionSnapshot` atomically in `context.filesDir/companion_state_v1.json` (`.tmp` write -> flush/`fsync` -> atomic rename) behind a `Mutex`, exposed as `StateFlow<CompanionSnapshot?>`.
- **Rationale**: Watch is the sole writable source of truth and `:mobile` is read-only offline. One year of wear history is ~45 KiB raw (~5 KiB gzipped). Zero duplicate schema, zero migrations, zero phantom sessions.
- **Alternatives considered**:
  - Room database on `:mobile`: Rejected as over-engineering for a read-only cache mirroring an authoritative watch database.
  - In-memory cache only: Rejected because offline reading (User Story 2) and offline backup export (FR-010) must survive process death.

## 4. Lightweight Vector XML Icons

- **Decision**: Use lightweight vector XML drawable icons in `:mobile` matching `:app`.
- **Rationale**: Keeps the R8-minified `:mobile` APK around ~3–4 MiB instead of bloating it with unused glyphs.
- **Alternatives considered**:
  - `androidx.compose.material:material-icons-extended`: Rejected due to large APK size impact for a handful of icons.

## 5. Multi-APK Packaging & Variant Isolation

- **Decision**: Share `applicationId = "com.diabb.precioustracker"` (`.debug` in `debug` and `staging`) and signing keys between `:app` and `:mobile`, with distinct `namespace` values (`com.diabb.precioustracker` vs `com.diabb.precioustracker.mobile`) and distinct `versionCode` ranges (`:app` `13` / `2.4.0`; `:mobile` `100013` / `2.4.0`). Replicate `checkReleaseSigning` and `forbiddenStagingTasks` on `:mobile`.
- **Rationale**: Wear OS Data Layer requires matching `applicationId` and signing certificate for node communication. Distinct `versionCode` values are required for Play/Multi-APK distribution. Matching `.debug` suffixes allow `debug`/`staging` to coexist safely with `release`.
- **Alternatives considered**:
  - Separate `applicationId` per module: Rejected because Wear OS Data Layer will not deliver messages/channels across different application IDs.

## 6. R8 Capability Retention & Lifecycle-Safe Listener Service

- **Decision**: Add `res/raw/keep.xml` (`tools:keep="@array/android_wear_capabilities"`) in both `:app` and `:mobile`. Implement `WatchWearableListenerService.onRequest` using a lifecycle-bound `serviceScope` (`SupervisorJob() + ioDispatcher`, cancelled in `onDestroy()`), `withTimeout(8_000L)`, and `TaskCompletionSource<ByteArray>` (never `runBlocking`). Debounce watch snapshot pushes by `400 ms` in `WearCompanionSync`.
- **Rationale**: Without `keep.xml`, R8 resource shrinking can strip `android_wear_capabilities` in `staging`/`release`, breaking discovery between apps. Non-blocking coroutine execution prevents binder thread stalls/ANRs, and debouncing coalesces rapid mutations into a single ~5 KiB push.
- **Alternatives considered**:
  - `runBlocking` inside `onRequest`: Rejected due to ANR/binder starvation risk.
  - Periodic WorkManager polling: Rejected to guarantee zero background battery drain when companion is absent or out of range (FR-014, SC-006).
