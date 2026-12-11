# Engineering Report — ITLOG Offline (Phifa Log)

This report summarizes the controlled reliability, data protection, migration safety, attachment handling, testing, documentation, and cleanup improvements completed for **ITLOG Offline (`Phifa Log`)**, while preserving the existing UI, theme, navigation, and offline Room architecture.

---

## 1. Summary of Improvements

- **Hardened JSON & ZIP Backup/Restore**: Replaced whole-file in-memory reads with bounded streaming (`BoundedInputStream`), enforced explicit ZIP size/entry limits, blocked path traversal and unexpected archive entries, rejected unsupported future schema versions (`> 3`), validated record fields/IDs with explicit skip reporting, and added recoverable staging-to-permanent attachment promotion with Room transaction rollback protection.
- **Database Schema Export & Migration Tests**: Preserved `MIGRATION_1_2` and `MIGRATION_2_3`, enabled `exportSchema = true` with KSP exporting snapshots to `app/schemas/`, sanitized attachment paths on entity conversion, and added SQLite migration tests verifying existing rows, null fields, defaults, and attachment columns.
- **Hardened Attachment Management**: Added strict filename & extension allowlist validation, canonical path containment checks inside `files/attachments/`, atomic temp-file writes, duplicate collision renaming, reference-checked orphan cleanup, and startup/cancel/failure temporary file cleanup.
- **Deliberate Android Auto Backup & Device Transfer Policy**: Replaced template XML stubs with explicit rules covering Room SQLite (`phifa_log_local.db` + `-wal`/`-shm`), DataStore settings, and local `attachments/`, while excluding `worklogs/` and `sharedpref/`.
- **Expanded Automated Testing & CI**: Grew unit/Robolectric tests from 7 to 28 tests covering backup/restore, ZIP security, Room CRUD, v1→v2→v3 migrations, attachment safety, and parser/importer edge cases; verified all 4 Firestore rules emulator tests; and added `:app:testDebugUnitTest` to `.github/workflows/build-apk.yml`.
- **Repository Cleanup & Documentation**: Removed one verified unused drawable binary (`img_ops_banner_1796268416717.jpg`) and 13 unused template dependency declarations while retaining Firebase rules/config scaffolding, and added a root `README.md`.

---

## 2. Backup and Restore Changes

- **Strict JSON Validation (`BackupManager.parseJsonText`)**:
  - Rejects empty inputs, malformed JSON, non-object JSON roots, `null` or non-integer `schemaVersion` values, versions `< 1`, and unsupported future schema versions (`> 3`).
  - Accepts schema versions `1..3` with backward compatibility for older backups (including derived `monthKey` and `effortSeconds = effortMinutes * 60`).
  - Validates JSON section types, skips invalid/duplicate work logs, people, departments, roles, and templates, and records `skippedRecords` and `skippedReasons` in `BackupValidationSummary` instead of failing or discarding valid items silently.
- **Bounded Streaming & ZIP Security (`BackupManager.parseFromStream`, `parseZipStream`, `BackupLimits`)**:
  - Added configurable `BackupLimits` (`150 MB` file cap, `250 MB` uncompressed archive cap, `25 MB` single attachment cap, `25 MB` `backup.json` cap, and `2,000` max archive entries).
  - Queries content URI size upfront and wraps input streams in `BoundedInputStream` to avoid loading oversized archives into memory.
  - Rejects ZIP path traversal (`..`, `/`, `\`, `:`, null bytes), unexpected non-attachment entries/subdirectories, duplicate `backup.json` or duplicate attachment filenames, empty attachment entries, and archives missing `backup.json`.
  - Cross-checks all referenced `WorkLog.attachmentPaths` against staged ZIP files and existing device storage, surfacing missing filenames cleanly in `validation.missingAttachments`.
- **Recoverable Transactional Restore (`WorkLogRepository.restoreBackup`, `MainViewModel.confirmBackupRestore`)**:
  - Extracts ZIP attachments into `cacheDir/restore_staging/` and validates staged files before modifying permanent data.
  - On Merge mode, filters out already-existing log IDs so attachments for skipped logs are not duplicated, and passes colliding attachment filenames through collision-safe renaming while remapping `WorkLog.attachmentPaths`.
  - Executes `AttachmentManager.promoteStagedAttachments` (saving rollback backups of any overwritten permanent files) before running `db.withTransaction { ... }` for Room writes.
  - Rolls back newly created and overwritten attachment files if any copy, verification, or database transaction fails; only applies `payload.settings` after `restoreBackup` succeeds.
  - Cleans up staging/rollback files in `finally`, on preview dismissal, on empty parse results, and at app launch (`MainViewModel.init`).
- **Restore Preview & Feedback (`DocsSyncScreen.kt`, `AppStrings.kt`, `MainViewModel.kt`)**:
  - Updated `BackupRestoreReviewDialog` (preserving existing theme and dialog style) to always display all 6 counts (**work logs, people, departments, roles, templates, attachments**), ZIP/JSON format and schema version, a `Validation Notices` box when records are skipped or photos are missing, and clear **Merge New** vs. **Replace All** descriptions.
  - Improved local save/restore feedback messages (including local save confirmation `"Work log saved locally"`, missing-photo / skipped-record counts, and explicit rollback-safe failure notices).

---

## 3. Database and Migration Changes

- Kept `PhifaDatabase` at **version 3** with `MIGRATION_1_2` and `MIGRATION_2_3` intact and zero destructive fallback migrations.
- Enabled `exportSchema = true` in `@Database(...)` inside `PhifaDatabase.kt` and configured `ksp { arg("room.schemaLocation", "$projectDir/schemas") }` in `app/build.gradle.kts`.
- Generated and version-controlled the exported Room schema snapshot at `app/schemas/com.example.data.local.PhifaDatabase/3.json`.
- Updated `WorkLog.toEntity` in `PhifaDatabase.kt` to sanitize `attachmentPaths` through `AttachmentManager.sanitizeAttachmentList`.
- Added Robolectric SQLite migration tests in `PhifaDatabaseAndMigrationTest.kt` verifying real on-disk **v1 → v3** and **v2 → v3** schema upgrades against Room's schema validator while preserving legacy rows, nullable columns, `effortMinutes → effortSeconds` backfill, and `quick_templates` creation.

---

## 4. Attachment Management Changes

Updated `AttachmentManager.kt`:
- **Safe Filenames & Containment**: `sanitizeAttachmentFileName` and `isSafeAttachmentFileName` restrict filenames to `[A-Za-z0-9][A-Za-z0-9._-]{0,115}` with extensions in `{jpg, jpeg, png, webp}`, disallowing path separators, `..`, and null bytes. `resolveSafeFile` enforces canonical path containment inside `context.filesDir/attachments/`.
- **Existence & Readability Checks**: Added `isAttachmentReadable` and `findMissingAttachmentNames` to detect missing, non-regular, unreadable, or 0-byte attachment files.
- **Atomic Writes & Collision Resolution**: `compressAndSaveUri`, `copyFileIntoAttachments`, and `promoteStagedAttachments` write to `.tmp_*.part` temp files, flush/fsync, verify non-zero output size, and promote into target paths. Added `resolveUniqueTargetFileName` (`_1`, `_2`, …) for collision-safe Merge restores.
- **Reference-Safe Cleanup**: `WorkLogRepository.cleanupOrphanedAttachments` queries all rows in `workLogDao.getAllOnce()` first and delegates to `AttachmentManager.cleanupOrphanedAttachments`, which removes unreferenced files and partial `.tmp_*.part` files without ever deleting referenced files. `MainViewModel.deleteAttachmentFile` likewise checks active work logs before removing a file, and `cleanupStaleTempFiles` clears stale `restore_staging*`, `restore_rollback_*`, and `.tmp_*.part` artifacts on launch.
- Preserved EXIF orientation rotation and `1280 px` / `80%` JPEG compression logic unchanged.

---

## 5. Android Backup Configuration Changes

- Preserved `android:allowBackup="true"`, `android:dataExtractionRules="@xml/data_extraction_rules"`, and `android:fullBackupContent="@xml/backup_rules"` in `AndroidManifest.xml`.
- Updated `app/src/main/res/xml/data_extraction_rules.xml` (`minSdk = 31`, Android 12+ active config) and `app/src/main/res/xml/backup_rules.xml`:
  - **Included** in both encrypted `<cloud-backup disableIfNoEncryptionCapabilities="true">` and `<device-transfer>`:
    - `database/.` (`phifa_log_local.db` plus `-wal`/`-shm` sidecars)
    - `file/datastore/phifa_settings.preferences_pb`
    - `file/attachments` (local compressed work-log photos so restored Room records remain valid)
  - **Excluded**:
    - `file/worklogs` (exported documents directory declared in `file_paths.xml`)
    - `sharedpref/.` (no user vault data stored in plain SharedPreferences)
    - `cacheDir` (`exports/`, `restore_staging/`, `restore_rollback_*`), excluded automatically by Android.
- Note: Android Cloud Auto Backup enforces a 25 MB quota, so ITLOG Offline's built-in `.zip` backup remains essential for large photo vaults, whereas `<device-transfer>` carries the full vault.

---

## 6. Tests Added and Their Results

| Test Suite | Tests | Scope Covered | Result |
| --- | :---: | --- | --- |
| `BackupAndRestoreTest.kt` (new) | 12 | JSON/ZIP round-trips with attachments & settings, missing attachments, corrupted/non-object JSON, empty & invalid ZIPs, future schema version rejection (`99`), v1 compatibility, duplicate/invalid record skipping with reasons, ZIP path traversal / unexpected entries / duplicate names, oversized archive/entry/JSON limits, Merge vs Replace + filename collision renaming, partial attachment failure & simulated DB transaction failure rollback + staging cleanup | **12/12 Passed** |
| `PhifaDatabaseAndMigrationTest.kt` (new) | 3 | Room CRUD for all 5 tables + attachment sanitization; SQLite v1→v3 migration preserving rows/nulls/effortSeconds; SQLite v2→v3 migration preserving sub-minute effortSeconds & creating `quick_templates` | **3/3 Passed** |
| `AttachmentManagerTest.kt` (new) | 3 | Safe filename & extension rules, canonical containment, missing-source copy failure, duplicate filename collision resolution, reference-safe orphan cleanup & stale temp cleanup | **3/3 Passed** |
| `ParserAndImporterTest.kt` (new) | 3 | `TagParser` blank/malformed/rich inputs & duration helpers; `OrgImporter` quoted CSV, sections, `ROLES_ONLY`; `DocxManager` TXT date-heading import & invalid `.xlsx` rejection | **3/3 Passed** |
| `ExampleUnitTest.kt` (existing) | 6 | Existing tag parsing, suggestion filtering, effort formatting, Mon–Sat export bounds | **6/6 Passed** |
| `ExampleRobolectricTest.kt` (existing) | 1 | Context `app_name` resource verification (`Phifa Log`) | **1/1 Passed** |
| `firestore.test.js` (existing, emulator) | 4 | Unauthenticated denial, cross-user isolation, owner `work_logs` CRUD/schema rules, owner `people`/`departments`/`roles` validation | **4/4 Passed** |

- **Total JVM Unit & Robolectric Tests**: **28/28 Passed** (`./gradlew :app:testDebugUnitTest --console=plain`).
- **Firestore Security Rules Emulator Tests**: **4/4 Passed** (`firebase emulators:exec --only firestore "FIRESTORE_EMULATOR_HOST=127.0.0.1:8085 node --test firestore.test.js"`).
- **Android Instrumentation Tests (`ExampleInstrumentedTest.kt`)**: **Not executed** in this container environment because no Android Emulator or ADB runtime is available.

---

## 7. Files and Dependencies Removed

### Files Removed
- `app/src/main/res/drawable/img_ops_banner_1796268416717.jpg` (638,587 bytes): Verified via codebase search across all Kotlin sources, XML layouts/resources, manifest, Gradle scripts, and tests to have **zero references**. Removing it avoids bundling an unused ~624 KB asset in the APK.

### Dependencies Removed (`app/build.gradle.kts` & `gradle/libs.versions.toml`)
All entries below were commented-out template dependencies with **zero usages** anywhere in `app/src/`, manifests, or tests:
- `accompanist-permissions` (`0.37.3`)
- `androidx-camera-camera2`, `androidx-camera-core`, `androidx-camera-lifecycle`, `androidx-camera-view` (`1.5.0`)
- `coil-compose` (`2.7.0`)
- `retrofit`, `converter-moshi` (`2.12.0`)
- `okhttp`, `logging-interceptor` (`4.10.0`)
- `moshi-kotlin`, `moshi-kotlin-codegen` (`1.15.2`)
- `play-services-location` (`21.3.0`)

---

## 8. Files Deliberately Retained

- **Firebase Scaffolding & Rules Verification**:
  - `firebase.json`, `firebase-blueprint.json`, `firestore.rules`, `firestore.test.js`, `app/google-services.json`, `app/src/main/res/values/firebase_applet_config.xml`, plus the commented Firebase BOM / Auth / Firestore / AI Logic / App Check / Credentials entries in `app/build.gradle.kts` and `gradle/libs.versions.toml`.
  - **Reason**: Intentionally retained as documented future cloud-sync scaffolding and active emulator-tested security rules (`4/4` passing), matching `ITLOG Offline`'s roadmap without enabling network calls in the offline APK.
- **Configuration & Template Files**:
  - `.env.example` (required by the Secrets Gradle Plugin configured in `app/build.gradle.kts`).
  - `app/src/main/res/values/colors.xml` (standard Android resource template file).
  - `app/src/main/res/drawable/ic_launcher_art_1796268416758.jpg` (actively referenced by `ic_launcher_foreground.xml`).
  - `app/src/androidTest/java/com/example/ExampleInstrumentedTest.kt` (standard instrumentation test entry point).
  - `.github/workflows/build-apk.yml`, Gradle wrapper files, `debug.keystore`, `metadata.json`.

---

## 9. Build Verification Results

- **Unit & Robolectric Suite**: `./gradlew :app:testDebugUnitTest --console=plain` — **PASSED** (`28 tests`, `0 failures`, `0 errors`).
- **Debug APK Build**: `./gradlew :app:assembleDebug --console=plain` — **PASSED**; verified output `app/build/outputs/apk/debug/app-debug.apk` (`60 MB`).
- **Platform Compilation Check**: `compile_applet` — **PASSED**.
- **Firestore Emulator Rules Suite**: `firebase emulators:exec --only firestore "FIRESTORE_EMULATOR_HOST=127.0.0.1:8085 node --test firestore.test.js"` — **PASSED** (`4/4` tests).
- **CI Workflow (`.github/workflows/build-apk.yml`)**: Verified syntax and updated to execute `:app:testDebugUnitTest` prior to `:app:assembleDebug` (live GitHub Actions runner execution was not triggered locally).
- **Regression & Secret Hygiene Check**: Confirmed `applicationId = "com.aistudio.phifalog.kpqzmv"`, `namespace = "com.example"`, `minSdk = 31`, `targetSdk = 36`, and `signingConfigs` remain unchanged; verified zero unresolved references to removed files/dependencies and zero newly introduced hardcoded secrets or private keys.

---

## 10. Remaining Limitations or Recommended Future Work

1. **On-Device / Emulator Instrumented UI Verification**: Instrumented tests (`ExampleInstrumentedTest.kt` and Compose UI tests) were not executed locally due to the absence of ADB/Android emulator support in this container; running `:app:connectedDebugAndroidTest` on a physical device or emulator is recommended to verify Storage Access Framework (SAF) folder pickers and notification permissions end-to-end.
2. **Release APK Signing**: Release builds require `RELEASE_KEYSTORE_BASE64`, `STORE_PASSWORD`, and `KEY_PASSWORD` configured in GitHub Secrets / CI environment and were not compiled locally.
3. **Combined Effort Expression Parsing**: `TagParser.parseDurationSeconds` currently reads the first numeric token (for example `/effort:1.5h` → `90 min`, whereas `/effort:1h30mn` parses `1h`); supporting compound `XhYmn` expressions can be added cleanly in a future parser update with matching tests.
4. **Historical v1/v2 Exported Schema JSONs**: `3.json` is now exported automatically by KSP, while v1 and v2 schemas are covered explicitly in `PhifaDatabaseAndMigrationTest.kt`. Future schema bumps (`version >= 4`) will automatically emit `4.json`, `5.json`, etc. into `app/schemas/`.

---

## Key Changed Files

- `app/src/main/java/com/example/domain/BackupManager.kt`
- `app/src/main/java/com/example/domain/AttachmentManager.kt`
- `app/src/main/java/com/example/data/WorkLogRepository.kt`
- `app/src/main/java/com/example/data/local/PhifaDatabase.kt`
- `app/src/main/java/com/example/ui/MainViewModel.kt`
- `app/src/main/java/com/example/ui/screens/DocsSyncScreen.kt`
- `app/src/main/java/com/example/ui/i18n/AppStrings.kt`
- `app/src/main/res/xml/data_extraction_rules.xml`
- `app/src/main/res/xml/backup_rules.xml`
- `app/schemas/com.example.data.local.PhifaDatabase/3.json`
- `app/build.gradle.kts` & `gradle/libs.versions.toml`
- `.github/workflows/build-apk.yml`
- `README.md`
- `app/src/test/java/com/example/BackupAndRestoreTest.kt`
- `app/src/test/java/com/example/PhifaDatabaseAndMigrationTest.kt`
- `app/src/test/java/com/example/AttachmentManagerTest.kt`
- `app/src/test/java/com/example/ParserAndImporterTest.kt`
