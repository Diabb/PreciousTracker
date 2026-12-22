# Contract: Wear OS Local-Only Data Layer Protocol (v1)

**Feature**: `001-android-companion-app` | **ADR**: ADR-07 | **Protocol Version**: `1`

## 1. Transport Principles (Non-Negotiable)

- **Allowed APIs**: `CapabilityClient`, `MessageClient.sendRequest()`, `ChannelClient`.
- **Forbidden API**: `DataClient` (automatically backs up `DataItem`/`Asset` to Google Cloud).
- **Mandatory Guards**:
  1. Check `GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS` before any Wearable API call.
  2. Filter all nodes strictly with `node.isNearby == true` before sending or accepting health data.
  3. Zero `android.permission.INTERNET` on both `:app` and `:mobile`.

## 2. Capabilities & R8 Protection

| Module | Capability Name | Declaration |
|---|---|---|
| `:app` (Wear OS) | `precious_watch` | `app/src/main/res/values/wear.xml` (`android_wear_capabilities`) |
| `:mobile` (Android) | `precious_companion` | `mobile/src/main/res/values/wear.xml` (`android_wear_capabilities`) |

Both modules MUST include `res/raw/keep.xml` containing `tools:keep="@array/android_wear_capabilities"` to prevent R8 resource shrinking from breaking discovery in `staging` and `release`.

## 3. Paths & Channel Bindings

| Path | Direction | Transport | Encoding & Limits |
|---|---|---|---|
| `/precious/cmd/v1` | Phone -> Watch | `MessageClient.sendRequest()` | UTF-8 JSON `WatchCommand` -> UTF-8 JSON `WatchResponse`; `COMMAND_TIMEOUT_MS = 8_000L`. |
| `/precious/snapshot/v1` | Watch -> Phone | `ChannelClient` | Gzip-compressed UTF-8 JSON `CompanionSnapshot`; `MAX_TRANSFER_BYTES = 2 * 1024 * 1024` (2 MiB); `400 ms` watch debounce. |
| `/precious/backup/import/v1` | Phone -> Watch | `ChannelClient` | Gzip-compressed UTF-8 JSON `BackupPayloadV1`; `MAX_TRANSFER_BYTES = 2 * 1024 * 1024` (2 MiB). |

Manifest intent filters:
- `:app` `WatchWearableListenerService`: `REQUEST_RECEIVED` (`wear://*/precious/cmd/v1`), `CHANNEL_EVENT` (`wear://*/precious/backup/import/v1`).
- `:mobile` `MobileWearableListenerService`: `CHANNEL_EVENT` (`wear://*/precious/snapshot/v1`).

## 4. Resilience & Threading Rules

- **No nearby companion**: `WearCompanionSync` queries `CapabilityClient.getCapability("precious_companion", FILTER_REACHABLE)` filtered on `node.isNearby`. Empty result returns immediately (zero channel opens, zero radio wakeups).
- **Bounded decompression**: Both receivers MUST use `GzipCodec.decompressBounded(input, MAX_TRANSFER_BYTES)` returning `null` if payload exceeds `2 MiB` (zip-bomb protection) and always close channels in `finally`.
- **Non-blocking watch listener**: `WatchWearableListenerService.onRequest` runs on a lifecycle-bound `serviceScope` (`SupervisorJob() + ioDispatcher`, cancelled in `onDestroy()`), wrapped in `withTimeout(COMMAND_TIMEOUT_MS)`, completing a `TaskCompletionSource<ByteArray>` — **never `runBlocking`**.
- **Version check**: Incompatible `protocolVersion` returns `CommandStatus.UNSUPPORTED_VERSION` and is ignored cleanly.

## 5. Command -> Status Mapping

| Command | Possible `CommandStatus` Outcomes | Side Effect on Watch |
|---|---|---|
| `Start`, `Pause`, `Resume`, `Finish` | `OK`, `ERROR` | Mutates session via `TrackingController` -> `syncAfterMutation()` + debounced snapshot push. |
| `RequestSnapshot` | `OK`, `ERROR` | Immediately calls `pushSnapshotToNode(senderNodeId)`. |
| `AddManualSession` | `OK`, `INVALID_RANGE`, `FUTURE_END`, `OVERLAP`, `ERROR` | Maps `ManualSessionResult`. |
| `RemoveWearTime` | `OK`, `INVALID_RANGE`, `FUTURE_END`, `NO_OVERLAP`, `ERROR` | Maps `RemoveWearTimeResult`. |
| `DeleteSession` | `OK`, `ERROR` | Deletes session -> `syncAfterMutation()`. |
| `AddSpermTest` | `OK`, `INVALID_RANGE`, `ERROR` | Trims note to `1_000` chars -> inserts -> notifies companion. |
| `DeleteSpermTest` | `OK`, `ERROR` | Deletes test -> notifies companion. |
| `UpdateSettings` | `OK`, `INVALID_RANGE`, `ERROR` | Writes DataStore via `applySettings()` -> `syncAfterMutation()`. |
| `SetNextTestOverride` | `OK`, `ERROR` | Updates override -> notifies companion. |
| `ClearAll` | `OK`, `ERROR` | Clears Room + DataStore -> notifies companion; phone purges local cache. |
| Any malformed payload | `INVALID_PAYLOAD` | No mutation performed. |
| Backup import channel | `OK`, `ALREADY_UP_TO_DATE`, `INVALID_PAYLOAD`, `ERROR` | Transactional `BackupManager.importJsonContent(rawJson)` + snapshot push. |
