# EventTracker Database Enhancement

Wency M. Ecclesiastre | CS 499 Milestone Four

## Project contents

This folder is the complete enhanced Android project. `../Original_EventTracker/` contains the unchanged CS 360 source baseline. The submission narrative is a separate Word document.

## Earlier work and new database work

The CS 360 baseline stored shared events, display date/time strings, and plaintext account passwords. Its upgrade dropped the tables. Milestone 2 introduced the related schema, account ownership, salted password hashes, atomic event/reminder writes, and legacy-data isolation to support scheduled reminders. Milestone 3 added the whole-schedule algorithm checker. Those earlier changes are preserved, not counted as newly written in Milestone Four.

New in Milestone Four:

- Database version 3 with sequential upgrades from versions 1 and 2. App version 4.0; the package ID is unchanged.
- Stronger stored-data constraints: reject empty or space-only titles and zone IDs, non-integer timestamps, invalid event durations, and non-integer reminder lead times. Existing foreign keys, status rules, one-reminder-per-event uniqueness, and cascade cleanup remain.
- A production range query with bound account and time parameters, exposed by the **Starts in the next 7 days** checkbox. The complete-agenda view remains available when unchecked.
- Row-count and foreign-key checks during upgrade. Existing event/reminder IDs and their AUTOINCREMENT high-water values are retained, including deleted high IDs. Existing version-two credential metadata and the legacy archive are left intact.
- Additional JVM and Android database tests, plus the query-plan analysis recorded below.

## Schema and relationships

```mermaid
erDiagram
    Users ||--o{ Events : owns
    Events ||--o| Reminders : has
    Users {
        INTEGER id PK
        TEXT username UK
        TEXT algorithm
        INTEGER iterations
        BLOB salt
        BLOB hash
    }
    Events {
        INTEGER id PK
        INTEGER user_id FK
        TEXT title
        INTEGER start_at
        INTEGER end_at
        TEXT zone_id
        TEXT location
        TEXT notes
    }
    Reminders {
        INTEGER id PK
        INTEGER event_id FK,UK
        INTEGER trigger_at
        INTEGER lead_minutes
        TEXT status
    }
```

Timestamps are UTC epoch milliseconds; `zone_id` stores the display zone. Required fields use NOT NULL. Events require `end_at > start_at`. Allowed reminder lead values are 0, 5, 15, 30, or 60 minutes; statuses are pending, blocked, sent, or expired. The editor currently offers one optional reminder per event, so `event_id` is unique. Multiple reminders are outside this version's scope.

`LegacyEvents` preserves original version-one rows with their original columns. It has no inferred relationship to Users because the original data recorded neither an owner nor an end time.

## Migration and recovery policy

`DatabaseSchema.java` holds explicit version-two and version-three SQL snapshots. A fresh install creates version three. A version-one upgrade first converts accounts to salted hashes while preserving account IDs and archives original events; it then performs the version-two-to-three upgrade. A version-two upgrade preserves current users, events, reminders, and any existing archive.

The version-two-to-three step creates replacement event/reminder tables, copies all columns and explicit IDs, removes the old child and parent tables, and renames the replacements. Indexes are recreated. It checks row counts, foreign-key integrity, and ID counters. SQLiteOpenHelper wraps the entire upgrade chain in one transaction. Any failure is propagated so the previous schema, data, and database version roll back together. Unsupported versions fail rather than silently dropping data. The app does not guess corrections to invalid existing rows.

Foreign keys are enabled in onConfigure, before upgrade begins. This rebuild replaces both parent and child tables in dependency order; it is specific to this schema, which has no additional application triggers or views to recreate.

The archive stays in the app-private database and is excluded from normal account queries. There is no archive import/export UI in this release. Retain it locally during recovery review. Import requires explicit authorization, verified ownership, and verified start/end times; without those facts, do not assign a row to an account. Delete archive data only after the data owner explicitly approves deletion or confirms recovery. No automatic retention deadline or deletion is implemented. Review any older backups separately; this app excludes its event database from Android backup. A local account boundary is not protection against a compromised device. Publish source and generated fixtures only, never a live database or real credentials.

## Agenda range behavior

Unchecked means all saved events for the signed-in account. Checked means events whose **start time** is at or after the current instant and before 168 elapsed hours later. The upper endpoint is excluded. This is a rolling duration, not seven calendar dates; an already-started event is not included solely because it is still in progress. Saved display time zones do not change the UTC comparison. Changing the filter only reads data. **Check Full Schedule** still checks all saved events, including those outside the displayed date range.

The production query uses this predicate and ordering on the event/reminder LEFT JOIN:

```sql
WHERE e.user_id = ? AND e.start_at >= ? AND e.start_at < ?
ORDER BY e.start_at, e.id
```

The application binds all three values. Normal find, update, and delete operations still match both account and event ID. Internal schema identifiers are fixed developer constants; user-supplied values never become SQL identifiers.

## Query plan and measured comparison

The composite index `Events_account_start(user_id, start_at, id)` already existed in Milestone 2. Milestone Four evaluates it for the new date-range query rather than presenting the index as newly added. `Reminders_status_trigger(status, trigger_at)` is retained for reminder recovery queries.

The host check used SQLite 3.53.1, Python 3.12.14, Linux x86_64, and an in-memory generated database with 20,000 events across 100 accounts. Each account had 200 events starting one day apart. The query selected account 42, from day 50 inclusive to day 57 exclusive, returning seven rows. Both conditions used the same data and returned identical results. Twenty warm-up queries preceded nine batches of 100 queries per condition. These are exploratory measurements from one process, not Android or disk-I/O performance claims.

| Condition | Median time per query in milliseconds | Event access |
|---|---:|---|
| Composite index present | 0.014711 | Index search; no temporary sort |
| Composite index removed in disposable fixture only | 0.518462 | Table scan and temporary ORDER BY sort |

With the index, EXPLAIN QUERY PLAN reported `SEARCH e USING INDEX Events_account_start`. Without it, it reported `SCAN e` and `USE TEMP B-TREE FOR ORDER BY`. Both plans used the reminder's unique event-ID index for the LEFT JOIN. Query-plan wording can vary by SQLite version. Indexes consume storage and add write work; this measurement does not quantify that overhead or guarantee a universal speedup.

Batch means in milliseconds per query:

| Batch | Index present | Index absent |
|---|---:|---:|
| 1 | 0.016808 | 0.524569 |
| 2 | 0.015406 | 0.566546 |
| 3 | 0.019875 | 0.514895 |
| 4 | 0.014711 | 0.512635 |
| 5 | 0.014507 | 0.518462 |
| 6 | 0.013837 | 0.535943 |
| 7 | 0.015441 | 0.619192 |
| 8 | 0.014557 | 0.511719 |
| 9 | 0.013678 | 0.499958 |

## Build and test

Use JDK 21 as the Gradle JDK and Android SDK Platform 36.1. Minimum Android API remains 23. Extract the ZIP and open this `Enhanced_EventTracker` folder in Android Studio. Trust the project and sync Gradle. Run `app` on the Pixel 6 API 35 emulator or another compatible device. To exercise a normal upgrade, install over the earlier enhanced app with the same package ID and signing key; do not uninstall or clear app storage first. A fresh emulator tests only fresh installation, not preservation of your existing records.

From this folder in Windows PowerShell:

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest
```

With an emulator running:

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest
```

On macOS/Linux replace `.\gradlew.bat` with `./gradlew`.

Verified for this version (JVM, build, lint, and host results from November 21, 2026; new device and manual results from December 4, 2026):

- All 47 JVM tests passed: 22 service, 20 algorithm, 4 agenda-range, and 1 starter test.
- Debug app build, lint, and Android test APK compilation succeeded. Lint reported zero errors and 53 warnings, not a warning-free result.
- Ten host SQLite checks passed using the production schema and migration SQL: constraints, range boundaries/scoping, cascade cleanup, rollback, version-two data/ID/archive preservation, empty upgrade, and index selection. The host driver reproduces transaction/count/sequence orchestration; it does not execute Android SQLiteOpenHelper or replace on-device integration tests.
- On December 4, 2026, all 15 Android integration tests passed on the Pixel 6 API 35 emulator (10 new database tests, 4 existing repository tests, 1 starter): zero skipped, zero failed, BUILD SUCCESSFUL in 3 minutes 57 seconds. These tests execute Android SQLiteOpenHelper against isolated generated fixtures, including version-one and version-two upgrades to version three.
- Manual checks on December 4 confirmed account creation and login, and the new date filter: an event starting tomorrow remained visible when checked, an event starting ten days later was hidden, and unchecking restored both.
- The live Users table was empty before the new account was created. Preservation of the user's earlier personal records was therefore not verified in this session; migration preservation was verified by the isolated on-device fixtures. Reboot reminder recovery and future-alarm cancellation remain unconfirmed manually.

Android database tests use only `database-enhancement-test.db` and `milestone-test.db`, never the live `EventTracker.db`. Fixtures cover fresh schema, two-account access, range ordering/bounds, query-plan index use, duplicate/invalid reminders, cascade deletion, failed writes, wrong login/injection-shaped username, preserved credentials and IDs, populated and empty version-two upgrades, rollback, and multiple-account version-one migration.

## Short emulator walkthrough

1. Install the updated app over the prior enhanced version. Check that existing accounts and events remain. Test credentials should be kept separately from the public source package.
2. On the agenda, verify that **Starts in the next 7 days** is initially unchecked. Add a no-reminder event starting tomorrow and another starting ten days from now.
3. Check the filter. Only the event starting tomorrow should appear, along with any other events starting within the rolling window. Uncheck it; both events should return. The filter must not delete anything.
4. Confirm that **Check Full Schedule** still checks the complete saved agenda. In a second account, the first account's events must remain hidden.
5. Run the connected Android tests above and record the actual completion count and failures before claiming device verification.

## Code locations and review focus

- DatabaseSchema.java: schema snapshots, stronger constraints, migration statements, range predicate.
- DatabaseHelper.java: version-three creation, sequential upgrades, row counts, foreign-key checks, ID-counter preservation, existing credential handling.
- SQLiteEventRepository.java: bound range query and account checks; existing atomic saves and scoped operations.
- AgendaRange.java and EventService.java: validated rolling time window and repository coordination.
- EventListActivity.java and activity_event_list.xml: range filter, empty state, and stale-result protection.
- DatabaseEnhancementTest.java: isolated Android database validation.
- AgendaRangeTest.java and EventServiceTest.java: range and fixed-clock behavior.

All main Java files are under `app/src/main/java/com/example/eventtracker/`; tests are in the matching `test` and `androidTest` source sets. Feedback is welcome on the migration failure policy, legacy-data handling, the one-reminder scope, and the distinction between host SQL verification and device results.

## References

Google. (n.d.). *SQLiteOpenHelper*. https://developer.android.com/reference/android/database/sqlite/SQLiteOpenHelper

SQLite. (n.d.). *EXPLAIN QUERY PLAN*. https://sqlite.org/eqp.html
