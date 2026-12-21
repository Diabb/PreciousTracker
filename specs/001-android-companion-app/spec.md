# Feature Specification: Optional Android Companion App

**Feature Branch**: `feat/companion-app`

**Created**: 2026-12-21

**Status**: Draft

**Input**: User description: "Create an optional native Android companion app for PreciousTracker paired with the Wear OS watch app (based on docs/COMPANION_APP_PLAN.md): live wear tracking and remote session controls, 7-day and 30-day history with session editing, spermogram tracking with full-keyboard notes, synchronized watch settings, portable backup export/import, and read-only offline viewing — strictly local nearby sync with zero internet access and full watch autonomy."

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Live Wear Tracking & Remote Session Control (Priority: P1)

A user wearing their thermal contraception ring with a paired watch opens the companion app on their Android phone to check today's wear progress and control the active session (Start, Pause, Resume, Finish) directly from the larger screen when the watch is nearby.

**Why this priority**: Live tracking and session control are the core daily actions of PreciousTracker and establish the primary value of a companion app plus the local watch-to-phone link.

**Independent Test**: Pair a watch and phone, open the companion app, observe live wear progress, trigger Start -> Pause -> Resume -> Finish from the phone, and verify the watch updates accordingly and vice versa. Uninstall the companion and verify the watch operates with zero errors or missing features.

**Acceptance Scenarios**:

1. **Given** the watch is nearby and connected, **When** the user opens the companion app, **Then** the tracker screen displays a connected status banner, the current session state, live elapsed wear time updating every second while active or paused, daily goal progress, estimated completion time, current streak, and next spermogram summary.
2. **Given** the watch is nearby and no session is active, **When** the user taps Start on the phone, **Then** the watch starts a new wear session, reflects the change on the watch and its quick surfaces, and the phone updates to the active wearing state.
3. **Given** a wear session is active or paused and the watch is nearby, **When** the user taps Pause, Resume, or Finish on the phone, **Then** the command executes on the watch with loading and confirmation feedback, and the phone reflects the updated state.
4. **Given** a session is started, paused, resumed, or finished directly on the watch while nearby, **Then** the companion app receives the updated state automatically without manual intervention.
5. **Given** the companion app is not installed on the phone, **Then** the watch app continues to function 100% independently with no errors or background retry loops.

---

### User Story 2 - Read-Only Offline Access & Automatic Resync (Priority: P2)

A user away from their watch (or with local wireless turned off) opens the companion app to review their wear history, statistics, spermogram records, and settings from the last synced state, then resumes editing once the watch is nearby again.

**Why this priority**: Users frequently consult health history or medical records on their phone when the watch is charging or out of range; keeping offline mode strictly read-only preserves a single source of truth and prevents merge conflicts.

**Independent Test**: Sync data once, disconnect the watch, reopen the companion app, verify all four sections remain readable with an offline read-only banner and last-sync timestamp while write controls are disabled, then reconnect and verify automatic resynchronization.

**Acceptance Scenarios**:

1. **Given** the companion previously synced with the watch and the watch is now out of range, **When** the user opens the companion app, **Then** a read-only offline banner with the last sync timestamp is shown, all previously synced data remains visible, and all watch-mutating actions are disabled.
2. **Given** the companion app is open or resumed when the watch comes back within nearby range, **Then** the status transitions to connected, the latest watch state is synchronized, and write controls become enabled.
3. **Given** the watch is nearby and connected, **When** the user triggers a manual refresh, **Then** the companion requests and displays a fresh snapshot from the watch.

---

### User Story 3 - Detailed History, 7/30-Day Trends & Session Editing (Priority: P2)

A user reviews their wear consistency over 7-day and 30-day windows, inspects daily session breakdowns, and corrects past entries on the phone by adding manual wear sessions, removing mistakenly logged wear intervals, or deleting sessions when connected to the watch.

**Why this priority**: Reviewing multi-week trends and editing date/time intervals is significantly faster and clearer on a phone screen than on a watch.

**Independent Test**: Open the History section, toggle between 7-day and 30-day views, open a day detail screen, add a valid manual session, remove a wear interval, and delete a session while connected; verify changes persist on the watch and appear identically on both devices.

**Acceptance Scenarios**:

1. **Given** synced wear history exists, **When** the user views the History tab, **Then** they can toggle between 7-day and 30-day bar charts with a daily goal threshold line, and see current streak, daily average wear time, and count of days meeting the goal.
2. **Given** the user selects a day in the History list, **Then** the day detail view displays all sessions and wear intervals attached to that local start date.
3. **Given** the watch is connected, **When** the user adds a manual wear session with valid non-overlapping start and end times in the past, **Then** the watch saves the session and the updated day appears in the companion.
4. **Given** the watch is connected, **When** the user removes a wear time range from a day or confirms deletion of a session, **Then** the watch applies the edit and updates the companion history.

---

### User Story 4 - Spermogram Tracking & Full-Keyboard Notes (Priority: P3)

A user tracks their 90-day spermogram cycle countdown, views historical concentration trends against WHO reference thresholds, and records detailed spermogram results including long notes comfortably using the phone keyboard.

**Why this priority**: Typing medical notes (up to 1,000 characters) and inspecting concentration history is awkward on a watch; the phone makes medical record-keeping practical.

**Independent Test**: Open the Medical tab, adjust and reset the next spermogram target date, add a spermogram entry with concentration, mobility, abstinence days, and a multi-line note, verify WHO classification and chart display, and delete the entry with confirmation.

**Acceptance Scenarios**:

1. **Given** the user opens the Medical tab, **Then** they see the 90-day countdown to the next spermogram, a concentration history chart with WHO reference thresholds (`1 M/mL` contraceptive threshold and `15 M/mL` normal threshold), classification badges, and full result cards with complete notes.
2. **Given** the watch is connected, **When** the user sets a custom next-test date or resets to the automatic 90-day calculation, **Then** the watch persists the preference and updates the countdown.
3. **Given** the watch is connected, **When** the user submits a new spermogram with date, optional concentration, optional mobility percentage, optional abstinence days (1 to 30), and multi-line notes (up to 1,000 characters), **Then** the watch stores the entry and it appears on both devices.
4. **Given** the watch is connected, **When** the user confirms deletion of a spermogram result, **Then** the entry is removed from the watch and the companion.

---

### User Story 5 - Synchronized Settings, Portable Backup & Full Data Wipe (Priority: P3)

A user configures their daily wear goal and watch reminders from the phone, exports or imports portable backup files through the phone's system file picker, or clears all tracked data when needed.

**Why this priority**: Configuring multiple reminder schedules and managing backup files via the phone's file system is far more convenient than on a watch, while keeping backups user-controlled and offline.

**Independent Test**: Update goal and reminder times from Settings while connected and verify they apply on the watch; export a backup file offline, modify data, re-import the backup file while connected, and verify data restoration; test Clear All with confirmation.

**Acceptance Scenarios**:

1. **Given** the watch is connected, **When** the user changes the daily wear goal (1h to 24h) or watch reminder settings (goal reached, prolonged pause, morning reminder + time, evening forgotten-wear reminder + time), **Then** the watch persists the settings and reschedules its reminders accordingly.
2. **Given** at least one synced snapshot exists (even when offline), **When** the user chooses Export Backup, **Then** the app warns that the exported file is unencrypted and lets the user save a portable backup file via the phone's file picker.
3. **Given** the watch is connected, **When** the user selects a valid backup file (2 MiB or smaller) via Import Backup, **Then** the watch validates and imports it without creating duplicate entries, reports whether data was restored or already up to date, and refreshes the companion.
4. **Given** the watch is connected, **When** the user confirms Clear All Data in the danger zone, **Then** all tracked data is erased on the watch and the phone's local cache is purged.

---

### Edge Cases

- **Watch app not installed or paired phone without watch app**: Companion displays a clear setup guidance state rather than an error; watch remains 100% standalone when companion is absent.
- **Local wearable services unavailable on the phone**: Companion degrades gracefully with a clear informational status and does not crash.
- **Watch disconnects mid-action or command times out**: Action fails cleanly within 8 seconds with clear user feedback; no partial or phantom local state is written.
- **Midnight crossing & continuous wear over 24 hours**: Sessions remain attached to their local start date for daily totals and streaks; continuous wear exceeding 24 hours displays an overtime warning.
- **Invalid session edit**: Manual sessions with overlapping intervals, inverted start/end times, or end times in the future are rejected with a clear reason (pre-validated on the phone and authoritatively enforced by the watch).
- **Oversized or invalid backup import**: Files larger than 2 MiB or containing malformed/incompatible data are rejected cleanly before modifying watch data.
- **Idempotent re-import**: Importing a backup identical to current watch data reports "already up to date" with zero duplicate sessions or spermograms.
- **Language & formatting**: Every user-visible string exists in both English and French with zero emoji characters, and times follow the system 12-hour or 24-hour preference.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The companion app MUST be strictly optional; the watch app MUST continue operating 100% independently with zero functional loss or background battery drain when no companion is installed or nearby.
- **FR-002**: All communication between watch and phone MUST occur strictly over a local nearby device-to-device link with zero internet permission and zero cloud storage or cloud relay of health data.
- **FR-003**: The watch MUST remain the sole source of truth for all sessions, spermograms, and settings; the companion app MUST store only a read-only local snapshot cache for offline viewing and MUST NOT queue offline write commands.
- **FR-004**: The companion app MUST display live connection status (connected with watch name, offline read-only with last sync timestamp, watch app not installed, or wearable services unavailable).
- **FR-005**: When connected, the companion app MUST allow starting, pausing, resuming, and finishing wear sessions on the watch and reflect live wear duration, daily goal progress, estimated completion time, continuous >24h overtime warning, current streak, and next spermogram countdown.
- **FR-006**: The companion app MUST provide 7-day and 30-day history views with daily goal comparison charts, streak, daily average, goal-met day counts, and per-day session/interval details attached to each session's local start date.
- **FR-007**: When connected, the companion app MUST allow adding manual wear sessions (rejecting overlaps, invalid ranges, and future end times), removing wear time intervals, and deleting individual sessions after confirmation.
- **FR-008**: The companion app MUST provide a Medical view showing the 90-day spermogram countdown (with editable target date override and reset to automatic when connected), concentration chart with WHO thresholds (`1 M/mL` and `15 M/mL`), classification badges, full notes, and (when connected) adding spermograms (abstinence 1–30 days, notes up to 1,000 characters) and deleting entries after confirmation.
- **FR-009**: When connected, the companion app MUST allow viewing and updating the daily wear goal (1h–24h) and watch reminder preferences (goal reached, prolonged pause, morning reminder and time, evening forgotten-wear reminder and time).
- **FR-010**: The companion app MUST allow exporting a portable backup file (compatible with watch backups) via the phone's system file picker even while offline from the last synced snapshot, accompanied by an unencrypted-file warning.
- **FR-011**: When connected, the companion app MUST allow importing a portable backup file (bounded to 2 MiB) via the phone's system file picker, validating and restoring it transactionally and idempotently on the watch.
- **FR-012**: When connected, the companion app MUST provide a confirmed "Clear All Data" action that erases all watch data and purges the phone's local cache.
- **FR-013**: Both watch and companion apps MUST prevent automatic OS cloud backup of app data and MUST provide full English and French localization with zero emoji characters and system-aware 12h/24h time formatting.
- **FR-014**: Watch-to-phone synchronization MUST be event-driven (on watch state mutation, companion open/resume, or explicit refresh) with zero periodic background polling.

### Key Entities

- **Companion Snapshot**: Point-in-time read-only copy of all watch state (protocol version, revision timestamp, settings, wear sessions with intervals, and spermogram records) cached locally on the phone for offline viewing and offline backup export.
- **Wear Session**: A tracked or manual wear period with start time, optional end time, status (wearing, paused, completed), manual flag, and ordered wear intervals; always attributed to its local start date.
- **Spermogram Record**: A medical test entry containing test date, optional concentration (M/mL), optional mobility (%), optional abstinence duration (1–30 days), and free-text notes (up to 1,000 characters).
- **Watch Settings**: Daily wear goal (1h–24h), reminder toggles and times (goal, pause, morning, evening), and optional custom next-spermogram date override.
- **Watch Command & Response**: A direct request sent from the connected phone to perform a single mutation or sync request on the watch, returning a structured outcome (success, validation rejection such as overlap/future-end/invalid-range, already up to date, or error).
- **Portable Backup**: A versioned, self-contained export of settings, wear sessions, intervals, and spermogram records interchangeable between watch and phone, bounded to 2 MiB.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Users can launch the companion app and start, pause, resume, or finish a wear session on a nearby watch with confirmation feedback in under 3 seconds under normal nearby connection conditions.
- **SC-002**: Any mutation performed on the watch appears in an open nearby companion app within 2 seconds without manual refresh, and any mutation performed from the phone is reflected on the watch and its quick surfaces immediately upon confirmation.
- **SC-003**: When disconnected, 100% of previously synced tracker, history, medical, and settings data remains readable offline, offline backup export succeeds, and 100% of watch-mutating controls are visibly disabled.
- **SC-004**: Users can record a complete spermogram entry including a multi-line note (up to 1,000 characters) on the phone in under 60 seconds with zero input clipping when the on-screen keyboard is open.
- **SC-005**: Exported phone backups import cleanly on the watch (and vice versa) with 100% data fidelity and zero duplicate entries on repeated import.
- **SC-006**: When the companion app is uninstalled or out of range, the watch performs zero background sync retries or wakeups and exhibits zero errors during normal daily operation.
- **SC-007**: 100% of user-visible strings across both watch and companion exist in English and French with zero emoji characters, and both apps declare zero internet permissions and disable OS cloud backup.

## Assumptions

- Users already own a Wear OS watch running PreciousTracker paired with an Android phone (Android 10 / API 29 or higher) over a standard local wearable pairing.
- Both apps are installed from the same distribution channel (matching application identity and signing) so the local wearable link authorizes communication automatically.
- Offline write queueing and multi-device conflict resolution are explicitly out of scope for V1; the watch remains the sole writable source of truth.
- Cloud synchronization, user accounts, and encrypted backup formats are out of scope for V1 (exports remain plain portable files with an explicit user warning).
