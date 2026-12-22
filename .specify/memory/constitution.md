# PreciousTracker Constitution

## Core Principles

### I. Privacy-First & Offline Autonomy (NON-NEGOTIABLE)

All Android modules (`:app` and `:mobile`) MUST declare zero `android.permission.INTERNET` permissions and zero network, analytics, or cloud crash-reporting SDKs. Every Android manifest MUST set `android:allowBackup="false"` with restrictive `data_extraction_rules.xml`. The Wear OS app (`:app`) MUST remain 100% standalone (`com.google.android.wearable.standalone="true"`) with zero functional or battery impact when no companion app is installed. Companion synchronization (ADR-07) MUST use local-only Wear OS Data Layer channels (`CapabilityClient`, `MessageClient.sendRequest()`, `ChannelClient`) strictly filtered on `node.isNearby == true` after checking `GoogleApiAvailability`; `DataClient` MUST NOT be used because it automatically backs up `DataItem` and `Asset` objects to Google Cloud. Notifications MUST remain punctual and use `VISIBILITY_PRIVATE` with no sensitive text on lock screens.

### II. Single Source of Truth & Data Integrity

The Wear OS Room database (`precious_v2.db`) and DataStore (`precious_v2_prefs`) are the sole authoritative store. The Android companion (`:mobile`) MUST NOT maintain a writable local database and MUST operate read-only offline from an atomic local snapshot cache (`companion_state_v1.json`). At most one `ACTIVE` or `PAUSED` wear session MUST exist at any time, enforced by SQLite triggers in `PreciousDatabase.onCreate`; any future `Migration` recreating `wear_sessions` MUST recreate those triggers. Overlapping wear intervals MUST be rejected (`WearEngine.hasOverlap`), sessions MUST attach to their local start date for midnight continuity, and all time reads MUST go through injectable `TimeSource`. JSON backups (`BackupPayloadV1`) MUST preserve v2.x backward compatibility, write atomically, enforce a 2 MiB read bound, and import transactionally without duplicates.

### III. Strict Unidirectional Data Flow & Lifecycle Safety

UI features MUST follow strict UDF: stateful Hilt `XxxRoute` (`collectAsStateWithLifecycle`) delegating to stateless `@Immutable` `XxxScreen` composables with previews. Every watch mutation MUST flow through `TrackingController` (`syncAfterMutation()` for session/goal mutations; `syncRemindersOnly()` for reminder-only preferences) to keep Watch UI, Tile, Complication, Workers, and Companion synchronized. Closing save/delete mutations under Jetpack Navigation 3 MUST run inside `withContext(NonCancellable)` before emitting navigation close events. Wear Compose M3 screens MUST pair `ScreenScaffold(scrollState = ...)` and scrollable `EdgeButton` with `TransformingLazyColumn`, mount `AlertDialog` conditionally with `PreciousDialogConfirmButton` / `PreciousDialogDismissButton`, wrap pickers in `PreciousPickerScaffold`, and guard card deletions with `SwipeToReveal`. Companion Material 3 screens MUST enforce edge-to-edge (`enableEdgeToEdge()`, `window.isNavigationBarContrastEnforced = false`), `adjustResize` with `imePadding()` on text inputs, and `contentPadding` on scrollable lists.

### IV. Bilingual Parity & Zero-Emoji UI

English (`values/strings.xml`) and French (`values-fr/strings.xml`) resources MUST maintain strict key parity across `:app` and `:mobile`, filtered via `localeFilters += listOf("en", "fr")`. All UI copy and notifications MUST contain zero emoji characters. Time displays MUST respect the system 12h/24h setting.

### V. Lean Architecture, Deterministic Testing & Build Hygiene

Keep architecture minimal: `:shared` (pure Kotlin JVM) owns wire protocol contracts, `BackupPayloadV1`, and pure analytics to prevent watch/phone drift without speculative abstractions or dead code. Keep `proguard-rules.pro` free of redundant `-keep` rules (rely on library consumer rules, protecting `@array/android_wear_capabilities` via `res/raw/keep.xml`). Robolectric unit and Compose UI tests MUST execute 100% offline against the pinned `robolectricSdk34` / `syncRobolectricSdk` configuration. Tests MUST validate behavior (primary flows and high-impact edge cases for integrity, sync, and backups) while maintaining the Kover debug line coverage floor (`>= 58%`).

## Packaging & Security Constraints

- **Multi-APK Identity**: `:app` and `:mobile` MUST share `applicationId = "com.diabb.precioustracker"` (with `applicationIdSuffix = ".debug"` in `debug` and `staging`) and the same signing key, while using distinct `namespace` values and distinct `versionCode` ranges (`:app` sequential; `:mobile` offset `100000+`).
- **Build Variant Safety**: `staging` MUST remain non-debuggable, profilable, R8-optimized, and suffixed `.debug` so it coexists safely with `release` on personal devices. `staging` builds MUST NEVER be distributed publicly (`forbiddenStagingTasks` and `checkReleaseSigning` guards MUST stay active).
- **Transfer & Battery Guardrails**: Data Layer transfers MUST be bounded to `2 MiB` with bounded gzip decompression (`GzipCodec.decompressBounded`). Watch snapshot pushes MUST debounce (`400 ms`) and return immediately when no nearby companion node is reachable. `WearableListenerService.onRequest` MUST execute on a lifecycle-bound coroutine scope with an `8_000 ms` timeout and MUST NEVER call `runBlocking`.

## Development Workflow & Quality Gates

- **Mandatory Pre-PR Verification**: Before opening or merging a PR, all unit tests, Kover debug coverage reports and checks (`>= 58%`), `detekt`, `ktlintCheck`, `lintDebug`, `compileDebugAndroidTestKotlin`, `assembleDebug`, and `assembleStaging` MUST pass across active modules (`:shared`, `:app`, `:mobile`).
- **Post-Build Audits**: Merged `debug` and `staging` manifests MUST be verified for absence of `android.permission.INTERNET`, presence of `android:allowBackup="false"`, and `standalone="true"` on `:app`. Staging R8 APKs MUST retain `@array/android_wear_capabilities`.
- **Documentation Alignment**: Architectural decisions MUST be recorded as ADRs in `docs/ARCHITECTURE.md`; any privacy-relevant change MUST update `PRIVACY.md` and `AGENTS.md` in the same change.

## Governance

This constitution is the authoritative governance baseline for Spec Kit workflows (`specify`, `plan`, `tasks`, `implement`) in PreciousTracker. Amendments require documented rationale, semantic versioning (`MAJOR` for incompatible principle removals or redefinitions, `MINOR` for new principles or material expansions, `PATCH` for wording clarifications), and alignment with `AGENTS.md` and `docs/ARCHITECTURE.md`. Every specification, plan, and PR review MUST verify compliance with Core Principles and Quality Gates; any added module, abstraction, or dependency MUST be justified explicitly before building. Refer to `AGENTS.md` and `docs/ARCHITECTURE.md` for runtime engineering guidance.

**Version**: 1.0.0 | **Ratified**: 2026-12-21 | **Last Amended**: 2026-12-21
