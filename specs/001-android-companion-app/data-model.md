# Data Model: Optional Android Companion App

**Feature**: `001-android-companion-app` | **Date**: 2026-12-21 | **Spec**: [spec.md](./spec.md)

All wire/snapshot models live in `:shared` (`kotlinx.serialization`, `ignoreUnknownKeys = true`) and are strictly read-only on `:mobile`.

## 1. Snapshot & Domain Entities (`:shared`)

### `CompanionSnapshot`
Point-in-time read-only export of all watch state, cached atomically in `filesDir/companion_state_v1.json` on `:mobile`.

| Field | Type | Notes |
|---|---|---|
| `protocolVersion` | `Int` | Must match `WearProtocol.PROTOCOL_VERSION` (`1`). |
| `revisionEpochMs` | `Long` | Watch timestamp when snapshot was built. |
| `settings` | `SnapshotSettings` | Current watch goal, reminders, and next-test override. |
| `sessions` | `List<SnapshotSession>` | All wear sessions with ordered segments. |
| `spermTests` | `List<SnapshotSpermTest>` | All spermogram entries. |

### `SnapshotSettings`
Mirrors watch `AppSettings` stored in DataStore (`precious_v2_prefs`).

| Field | Type | Validation |
|---|---|---|
| `goalHours` | `Int` | `1..24` (`MIN_GOAL_HOURS..MAX_GOAL_HOURS`) |
| `goalNotifEnabled` | `Boolean` | Goal-reached watch alert toggle |
| `pauseNotifEnabled` | `Boolean` | Prolonged-pause watch alert toggle |
| `morningNotifEnabled` | `Boolean` | Morning reminder toggle |
| `morningReminderHour` / `Minute` | `Int` | `0..23` / `0..59` |
| `eveningNotifEnabled` | `Boolean` | Evening forgotten-wear reminder toggle |
| `eveningReminderHour` / `Minute` | `Int` | `0..23` / `0..59` |
| `nextTestOverrideEpochMs` | `Long?` | Optional custom target date; `null` uses automatic +90 days |

### `SnapshotSession` & `SnapshotSegment`
| Entity | Field | Type | Rules |
|---|---|---|---|
| `SnapshotSession` | `id` | `Long` | Unique watch Room ID. |
| | `startedAtEpochMs` | `Long` | Determines local start date for daily totals & streaks (midnight continuity). |
| | `endedAtEpochMs` | `Long?` | `null` while `ACTIVE` or `PAUSED`. |
| | `state` | `SnapshotSessionState` | `ACTIVE`, `PAUSED`, `COMPLETED`. |
| | `isManual` | `Boolean` | `true` for user-entered past sessions. |
| | `segments` | `List<SnapshotSegment>` | Ordered, non-overlapping wear intervals. |
| `SnapshotSegment` | `startedAtEpochMs` | `Long` | Interval start. |
| | `endedAtEpochMs` | `Long?` | `null` only for the live segment of an `ACTIVE` session. |

**State Transitions (Watch Room triggers enforce <= 1 non-completed session):**
- `NONE` --(`Start`)--> `ACTIVE`
- `ACTIVE` --(`Pause`)--> `PAUSED`
- `PAUSED` --(`Resume`)--> `ACTIVE`
- `ACTIVE` | `PAUSED` --(`Finish`)--> `COMPLETED`

### `SnapshotSpermTest`
| Field | Type | Validation |
|---|---|---|
| `id` | `Long` | Unique watch Room ID. |
| `dateEpochMs` | `Long` | Test date. |
| `concentrationMillionPerMl` | `Double?` | Optional; WHO thresholds: `< 1.0` contraceptive, `1.0..<15.0` intermediate, `>= 15.0` normal. |
| `mobilityPercent` | `Int?` | Optional; `0..100`. |
| `abstinenceDays` | `Int?` | Optional; `1..30` (`MIN_ABSTINENCE_DAYS..MAX_ABSTINENCE_DAYS`). |
| `note` | `String` | Trimmed and truncated to `MAX_NOTE_LENGTH = 1_000`. |

## 2. RPC Command & Response Models (`:shared`)

### `WatchCommand` (`@Serializable sealed interface`)
- `Start`
- `Pause`
- `Resume`
- `Finish`
- `RequestSnapshot`
- `ClearAll`
- `AddManualSession(startEpochMs: Long, endEpochMs: Long)`
- `RemoveWearTime(startEpochMs: Long, endEpochMs: Long, targetDateEpochDay: Long? = null)`
- `DeleteSession(sessionId: Long)`
- `AddSpermTest(dateEpochMs: Long, concentrationMillionPerMl: Double?, mobilityPercent: Int?, abstinenceDays: Int?, note: String)`
- `DeleteSpermTest(id: Long)`
- `UpdateSettings(settings: SnapshotSettings)`
- `SetNextTestOverride(epochMs: Long?)`

### `WatchResponse` & `CommandStatus`
| Field | Type | Notes |
|---|---|---|
| `status` | `CommandStatus` | `OK`, `INVALID_RANGE`, `FUTURE_END`, `OVERLAP`, `NO_OVERLAP`, `INVALID_PAYLOAD`, `ALREADY_UP_TO_DATE`, `UNSUPPORTED_VERSION`, `ERROR` |
| `revisionEpochMs` | `Long?` | Optional updated watch snapshot revision. |
| `importedSessions` | `Int` | Populated for backup import responses. |
| `importedTests` | `Int` | Populated for backup import responses. |
| `settingsApplied` | `Boolean` | Populated for backup import responses. |

## 3. Backup Schema (`:shared`)

- `BackupPayloadV1` (+ `BackupSettings`, `BackupSession`, `BackupSegment`, `BackupSpermTest`) moved verbatim from `:app` `BackupManager.kt` to preserve 100% JSON v1 / app v2.x compatibility.
- Helper: `CompanionSnapshot.toBackupPayload(exportedAtEpochMs: Long): BackupPayloadV1` enables offline SAF export from the last cached snapshot.

## 4. Connection State (`:mobile`)

- `WatchConnectionState` sealed interface:
  - `PlayServicesUnavailable`
  - `WatchAppNotInstalled`
  - `Disconnected`
  - `Connected(nodeId: String, displayName: String)`

## 5. Domain Constants (`:shared/domain/DomainConstants.kt`)

- `MIN_GOAL_HOURS = 1`, `MAX_GOAL_HOURS = 24`
- `MIN_ABSTINENCE_DAYS = 1`, `MAX_ABSTINENCE_DAYS = 30`
- `MAX_NOTE_LENGTH = 1_000`
- `SPERM_CYCLE_DAYS = 90L`
- `SPERM_CONTRACEPTIVE_THRESHOLD = 1.0`
- `SPERM_NORMAL_THRESHOLD = 15.0`
- `OVERTIME_THRESHOLD_HOURS = 24L`
