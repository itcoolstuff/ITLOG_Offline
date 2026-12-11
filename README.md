# ITLOG Offline (Phifa Log)

**ITLOG Offline** (launched as **Phifa Log**) is an offline-first Android operations and work-log application built in Kotlin and Jetpack Compose. All work logs, directory records, photo attachments, reminders, document exports, and full-vault backups run locally on-device with no internet connection or cloud backend required.

---

## Main Features

- **Fast Smart Work Logging (`LogScreen`, `TagParser`)**: Enter natural work notes with inline `@person`, `@department`, `#tag`, `/real`, `/manufactured`, `/routine`, `/project`, `/effort:<duration>`, `/status:<state>`, and `/reminder:<note>` tokens, quick templates, manual date/time/effort overrides, and local photo attachments.
- **Operations Dashboard (`DashboardScreen`)**: Track weekly (Mon–Sat), monthly, and all-time metrics, department demand, issue-type breakdown, top people load, and formatted text reports.
- **Directory & Bulk Import (`PeopleScreen`, `OrgImporter`)**: Manage colleagues (multi-role), departments, and roles, with `.txt`, `.csv`, and `.xlsx` bulk import and preview.
- **Scoped Document Exports (`DocsSyncScreen`, `DocxManager`, `PdfExporter`, `ExcelExporter`)**: Generate Weekly (Mon–Sat) or Monthly `.docx`, `.pdf` (including embedded log photos), and `.xlsx` reports scoped by department, person, or issue type; save directly to a chosen Storage Access Framework (SAF) folder or share via `FileProvider`.
- **Portable Backup & Restore (`BackupManager`, `WorkLogRepository`)**: Export and restore the complete vault as `.json` (text data + settings) or `.zip` (`backup.json` + `attachments/`) with live record/photo preview, validation warnings, Merge vs. Replace All modes, and rollback protection.
- **Offline Reminders & Home Widget (`ReminderScheduler`, `ReminderReceiver`, `PhifaWidgetProvider`)**: Schedule local notification alarms (surviving reboots via `BOOT_COMPLETED`), optionally launch calendar reminders, and display today/pending counts on a home-screen widget.
- **Bilingual UI (`AppLanguage`, `AppStrings`)**: Switch between English and French in-app.

---

## Technology Stack

- **Language**: Kotlin
- **UI**: Jetpack Compose + Material 3 (`MainActivity`, Navigation Compose)
- **Local Persistence**: Room (`PhifaDatabase`, SQLite version `3`) + Preferences DataStore (`AppPreferences`)
- **Build & Tooling**: Android Gradle Plugin `9.1.1`, Gradle `9.3.1`, KSP `2.3.14` (`minSdk = 31`, `targetSdk = 36`, `compileSdk = 36.1`)
- **Testing**: JUnit 4, Kotlin Coroutines Test, Robolectric `4.16.1`, and Firebase Firestore emulator rules tests (`@firebase/rules-unit-testing`)

---

## Local Database Architecture

`PhifaDatabase` (`phifa_log_local.db`, schema version `3`) stores five Room tables with JSON-serialized string-list `TypeConverter`s (`PhifaTypeConverters`):

- `work_logs` — task text, summary, `dateKey`/`monthKey`, department, issue type, people/custom tags, status, effort (`effortMinutes` & `effortSeconds`), reminder metadata, attachment filenames, source, and timestamps.
- `quick_templates` — reusable quick-log prompt templates and default durations.
- `people` — colleague names, uppercase mention keys, multiple roles, department, and notes.
- `departments` — department names and descriptions.
- `roles` — role names and descriptions.

Preferences (UI language, saved SAF export folder URI/label, GitHub handle) are stored in Preferences DataStore (`datastore/phifa_settings.preferences_pb`).

---

## Offline Behavior

- All core logging, browsing, searching, filtering, editing, reminders, photo attachments, document exports (`.docx`, `.pdf`, `.xlsx`), org/log imports, and `.json`/`.zip` backups work **100% offline** via local Room storage, `filesDir`, `cacheDir`, and Android SAF document URIs.
- No live cloud sync network calls are made by the application. Firebase configuration files (`firebase.json`, `firebase-blueprint.json`, `firestore.rules`, `firestore.test.js`, `app/google-services.json`, `firebase_applet_config.xml`) are retained in the repository solely as future cloud-sync scaffolding and security-rule verification artifacts.

---

## Backup and Restore Safety

- **Format & Schema Checks**: Accepts `schemaVersion` `1..3` and rejects malformed JSON, missing `backup.json`, non-object roots, and unsupported future schema versions (`> 3`). Invalid or duplicate records are skipped with explicit count and per-reason notices rather than failing valid records silently.
- **ZIP Limits & Security**: Bounded streaming checks enforce limits (`150 MB` archive file, `250 MB` uncompressed total, `25 MB` `backup.json`, `25 MB` per attachment, `2,000` max entries) and reject path traversal (`..`, absolute paths, `:` or null bytes), duplicate attachment entries, and unexpected paths.
- **Recoverable Restore & Rollback**:
  1. Validates backup contents and extracts ZIP photos to temporary `cacheDir/restore_staging/`.
  2. Verifies staged attachments are non-empty and readable.
  3. Promotes attachments into `filesDir/attachments/` via atomic temp-file writes while backing up any overwritten files for rollback. On Merge mode, colliding attachment filenames are renamed (`_1`, `_2`, …) and `WorkLog.attachmentPaths` references are remapped accordingly.
  4. Executes Room inserts/clears inside `db.withTransaction`. If the transaction fails, newly copied attachments are deleted and original files are restored.
  5. Cleans up staging/rollback files on success, failure, cancellation, and next app launch.
- **Clear Mode Choice**: The restore preview dialog displays counts for **work logs, people, departments, roles, templates, and attachments**, any validation notices, and distinct **Merge New** (additive) vs. **Replace All** (destructive overwrite) actions.

---

## Attachment Storage

- `AttachmentManager` decodes selected photos with EXIF rotation correction, scales the longest edge to `1280 px`, compresses to `80%` JPEG, and writes atomically (`.tmp_*.part` → final file) inside `context.filesDir/attachments/`.
- All attachment names are strictly validated against safe filename rules (`.jpg`, `.jpeg`, `.png`, `.webp` only, no path separators or `..`) and verified for canonical containment inside `attachments/`.
- Orphan cleanup (`WorkLogRepository.cleanupOrphanedAttachments`) first queries all persisted `work_logs` and never deletes any file still referenced by an existing work log.

---

## Database Migration Policy

- Destructive migrations (`fallbackToDestructiveMigration`) are **disabled**.
- Explicit migrations `MIGRATION_1_2` (`effortSeconds` backfill) and `MIGRATION_2_3` (`reminderTriggerAtEpochMs`, `attachmentPaths`, `quick_templates`) are preserved and tested against real SQLite v1/v2 database files.
- Room `exportSchema = true` is enabled with KSP exporting schema snapshots under `app/schemas/com.example.data.local.PhifaDatabase/` (currently `3.json`). Any future version bump must include an explicit `Migration`, updated schema JSON snapshot, and migration test.

---

## Android Backup Policy

Configured explicitly in `app/src/main/res/xml/data_extraction_rules.xml` (Android 12+, `minSdk = 31`) and `app/src/main/res/xml/backup_rules.xml`:

- **Included in Cloud Auto Backup (`disableIfNoEncryptionCapabilities="true"`) & Device-to-Device Transfer**:
  - `database/.` (`phifa_log_local.db` plus SQLite `-wal`/`-shm` journals)
  - `file/datastore/phifa_settings.preferences_pb`
  - `file/attachments` (compressed local photo attachments referenced by `work_logs`)
- **Excluded**:
  - `file/worklogs` and `sharedpref/.`
  - `cacheDir` (`exports/`, `restore_staging/`, `restore_rollback_*`), which Android excludes automatically.
- **Note**: Because Android Cloud Auto Backup enforces a `25 MB` app quota, users with large photo histories should continue using the in-app `.zip` backup for complete portable archives.

---

## Build & Test Commands

### Build Debug APK
```bash
./gradlew :app:assembleDebug
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`

### Run Unit & Robolectric Tests
```bash
./gradlew :app:testDebugUnitTest
```
Includes Room CRUD tests, SQLite `v1 → v2 → v3` migration tests, JSON/ZIP backup & restore/rollback tests, ZIP security limit tests, `AttachmentManager` tests, and parser/importer tests.

### Run Firestore Security Rules Tests (Optional Future-Sync Verification)
Requires Firebase CLI and Java (Firestore emulator):
```bash
firebase emulators:exec --only firestore "FIRESTORE_EMULATOR_HOST=127.0.0.1:8085 node --test firestore.test.js"
```

### Continuous Integration
GitHub Actions (`.github/workflows/build-apk.yml`) runs `:app:testDebugUnitTest`, builds `:app:assembleDebug` (and signed `:app:assembleRelease` when keystore secrets are present), and uploads the APK artifact.
