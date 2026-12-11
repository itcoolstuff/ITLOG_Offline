# ITLOG Offline (Phifa Log)

**ITLOG Offline** (launched as **Phifa Log**) is an offline-first Android operations and work-log application built in Kotlin and Jetpack Compose. All work logs, directory records, photo attachments, reminders, document exports, and full-vault backups run locally on-device with no internet connection or cloud backend required.

---

## Main Features

- **Fast Smart Work Logging (`LogScreen`, `TagParser`)**: Enter natural work notes with inline `@person`, `@department`, `#tag`, `/real`, `/manufactured`, `/routine`, `/project`, `/effort:<duration>`, `/status:<state>`, and `/reminder:<note>` tokens, quick templates, manual date/time/effort overrides, and local photo attachments.
- **Operations Dashboard (`DashboardScreen`)**: Track weekly (Mon–Sat), monthly, and all-time metrics, department demand, issue-type breakdown, top people load, and formatted text reports.
- **Directory & Bulk Import (`PeopleScreen`, `OrgImporter`)**: Manage colleagues (multi-role), departments, and roles, with `.txt`, `.csv`, and `.xlsx` bulk import and preview.
- **Scoped Document Exports (`DocsSyncScreen`, `DocxManager`, `PdfExporter`, `ExcelExporter`)**: Generate Weekly (Mon–Sat) or Monthly `.docx`, `.pdf` (including embedded log photos), and `.xlsx` reports scoped by department, person, or issue type; save directly to a chosen Storage Access Framework (SAF) folder or share via `FileProvider`.
- **Portable Backup & Restore (`BackupManager`, `BackupImageCompressor`, `WorkLogRepository`)**: Export and restore the complete vault as `.json` (text data + settings) or `.zip` (`backup.json` + `attachments/`) with selectable backup-only image compression (`Original`, `Balanced`, `Compact`), real measured compression statistics, live progress & cancellation, validation warnings, Merge vs. Replace All modes, and rollback protection.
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

Preferences (UI language, saved SAF export folder URI/label, GitHub handle, and selected backup compression profile `backup_compression_profile`) are stored in Preferences DataStore (`datastore/phifa_settings.preferences_pb`).

---

## Offline Behavior

- All core logging, browsing, searching, filtering, editing, reminders, photo attachments, document exports (`.docx`, `.pdf`, `.xlsx`), org/log imports, and `.json`/`.zip` backups work **100% offline** via local Room storage, `filesDir`, `cacheDir`, and Android SAF document URIs.
- No live cloud sync network calls are made by the application. Firebase configuration files (`firebase.json`, `firebase-blueprint.json`, `firestore.rules`, `firestore.test.js`, `app/google-services.json`, `firebase_applet_config.xml`) are retained in the repository solely as future cloud-sync scaffolding and security-rule verification artifacts.

---

## Backup and Restore Safety & Smart Image Compression

- **Backup-Only Compression**: Image optimization runs **exclusively in temporary cache (`cacheDir/backup_compress_temp/`) while building `.zip` archives** (`BackupImageCompressor`). Live files inside `filesDir/attachments/` and live Room database rows/references are never modified, overwritten, or recompressed.
- **Compression Profiles (Persisted via `AppPreferences`)**:
  - **Original**: Copies exact original image bytes into the ZIP archive without re-encoding.
  - **Balanced (Default)**: Resizes longest visual edge up to `1280 px` (no upscaling) and targets JPEG/lossy-WebP quality `78`. Preserves transparency cleanly on PNG (lossless) and alpha-bearing WebP images.
  - **Compact**: Resizes longest visual edge up to `1024 px` (no upscaling) and targets JPEG/lossy-WebP quality `65` for smaller shareable backups.
- **Intelligent Per-Image Processing & Fallbacks**:
  - Reads header magic bytes to classify **JPEG**, **PNG**, **WebP**, or unsupported formats; preserves visual EXIF orientation cleanly; applies `inSampleSize` downsampling one image at a time; and recycles bitmaps immediately.
  - **>= 5% Savings Threshold**: An optimized temporary file is used only if it shrinks the image by **at least 5%** relative to the original file; otherwise, exact original bytes are bundled unchanged.
  - Unsupported, unreadable, or corrupted image files never abort the backup and are never dropped—original bytes remain in the archive and are listed cleanly as unoptimized.
- **Atomic Staging & Cancellation Safety**:
  - ZIP archives are written and validated in `cacheDir` (confirming `backup.json` and every non-empty `attachments/` entry exist) **before** writing to the user's final SAF document URI or cache share file.
  - Cancelling an active backup aborts cleanly, deletes temporary working files plus any partial destination file, and never reports success.
- **Measured Compression Statistics**:
  - `BackupCompressionReport` computes exact runtime metrics from real file sizes: original image byte sum, final archived image byte sum, saved bytes (`originalImageBytes - finalImageBytes`), percentage reduction, final ZIP file byte size, processed/optimized/unchanged counts, and any unoptimized filenames.
- **Format, Security & Backward Compatibility**:
  - Restores `.zip` and `.json` backups across `schemaVersion` `1..3` (both older unoptimized backups and newly compressed ZIPs) transparently through existing staging (`cacheDir/restore_staging/`), boundary checks (`150 MB` file, `250 MB` uncompressed, `25 MB` JSON/entry, `2,000` entries, path traversal guards), atomic promotion, and SQLite transaction rollback.
- **Known Limitations**:
  - Transparent or crisp-edge PNG assets are kept in lossless PNG format rather than lossy JPEG, so full-resolution PNG screenshots smaller than `1280 px` / `1024 px` may achieve smaller reductions or retain original bytes under the 5% savings threshold.
  - Unsupported or raw non-JPEG/PNG/WebP formats cannot be recompressed and are preserved as-is.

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
Includes Room CRUD tests, SQLite `v1 → v2 → v3` migration tests, JSON/ZIP backup & restore/rollback tests, smart backup image compression & cancellation tests (`BackupImageCompressionTest`), ZIP security limit tests, `AttachmentManager` tests, and parser/importer tests.

### Run Firestore Security Rules Tests (Optional Future-Sync Verification)
Requires Firebase CLI and Java (Firestore emulator):
```bash
firebase emulators:exec --only firestore "FIRESTORE_EMULATOR_HOST=127.0.0.1:8085 node --test firestore.test.js"
```

### Continuous Integration
GitHub Actions (`.github/workflows/build-apk.yml`) runs `:app:testDebugUnitTest`, builds `:app:assembleDebug` (and signed `:app:assembleRelease` when keystore secrets are present), and uploads the APK artifact.
