# Engineering Report — Smart Backup Image Compression Engine (ITLOG Offline / Phifa Log)

## 1. Files Changed
- `app/src/main/java/com/example/domain/BackupManager.kt`
  - Added optional `backupCompressionProfile` field to `BackupSettingsPayload` (serialized and parsed safely).
  - Updated `exportZipToUri`, `exportZipToCacheFile`, and `writeZipBackup` to accept a `BackupCompressionProfile`, progress callback `(processed, total, currentFileName)`, and cancellation predicate `isCancelled`, returning real `BackupCompressionReport` metrics.
  - Built ZIP archives in temporary cache (`backup_zip_build_<uuid>.zip`), validated `backup.json` and every expected non-empty `attachments/` entry via `validateBuiltZipArchive` prior to writing final SAF or cache share targets, and ensured cleanup of staging/temp/partial files on completion, error, or cancellation.
- `app/src/main/java/com/example/data/local/AppPreferences.kt`
  - Added `backupCompressionProfile: BackupCompressionProfile = BackupCompressionProfile.BALANCED` to `UserSettings`, persisted via DataStore key `backup_compression_profile`, with `setBackupCompressionProfile` and restore support in `applyRestoredParameters`.
- `app/src/main/java/com/example/ui/MainViewModel.kt`
  - Added `BackupProgressState`, tracked `activeBackupJob` cancellation (`cancelActiveBackup`), `backupProgress`, and `lastBackupReport`, and attached measured `BackupCompressionReport` to `UiEvent.DocumentSaved`.
- `app/src/main/java/com/example/ui/i18n/AppStrings.kt`
  - Added localized English and French strings for compression profiles, progress/cancel controls, and measured compression report stats.
- `app/src/main/java/com/example/ui/screens/DocsSyncScreen.kt`
  - Added the compact `Original | Balanced | Compact` segmented selector, active progress bar with Cancel button, and reusable `BackupCompressionReportBlock` inside the existing backup card.
- `app/src/main/java/com/example/ui/components/SettingsDialog.kt`
  - Added the synchronized compact `Original | Balanced | Compact` selector inside Section 3 (`Database & Parameters Backup`).
- `app/src/main/java/com/example/ui/AppNavigation.kt`
  - Wired `backupProgress`, `lastBackupReport`, profile selection/restoration, cancellation handling, and measured compression stats inside `FileSavedDialog`.
- `README.md`
  - Documented the three profiles, backup-only flow, non-mutation guarantees, backward compatibility, statistics calculation, known limitations, and test coverage.

## 2. Files Added or Removed
- **Added**:
  - `app/src/main/java/com/example/domain/BackupImageCompressor.kt` — backup-only image optimizer (`BackupCompressionProfile`, `BackupCompressionReport`, `DetectedImageFormat`, `CompressedImageOutcome`, `BackupImageCompressor`).
  - `app/src/test/java/com/example/BackupImageCompressionTest.kt` — Robolectric test suite covering all backup compression, integrity, non-mutation, cancellation, and multi-image end-to-end restore scenarios.
- **Removed**:
  - None in this change set (existing Room schema, migrations, import-time `AttachmentManager`, and exports were untouched).

## 3. Compression Implementation Details
- **Backup-Only Scope**: Optimization runs exclusively into temporary cache files (`cacheDir/backup_compress_temp/`) while streaming ZIP entries; live `filesDir/attachments/` files and live Room DB records/references are never modified.
- **Profiles**:
  - `ORIGINAL`: copies exact original bytes into ZIP.
  - `BALANCED` (default): caps longest visual dimension at `1280 px` (never upscales) with JPEG/lossy WebP quality `78`.
  - `COMPACT`: caps longest visual dimension at `1024 px` (never upscales) with JPEG/lossy WebP quality `65`.
- **Format & Quality Guards**:
  - Inspects file header magic bytes (`JPEG`, `PNG`, `WEBP`, or `UNSUPPORTED`).
  - Decodes bounds first, calculates `inSampleSize`, applies full EXIF orientation matrices, recycles bitmaps per image, keeps PNG lossless when transparency/edges require it, uses lossless/lossy WebP appropriately, and accepts an optimized temp file only when size savings reach at least **5%** (`isMeaningfullySmaller`), otherwise falling back to exact original bytes.
  - Unsupported or corrupted images never abort the backup and remain included with original bytes while listed in `BackupCompressionReport.unoptimizedNames`.

## 4. Compatibility Considerations
- Room database version remains `3` with no schema changes or unnecessary migrations.
- `backup.json` remains `CURRENT_SCHEMA_VERSION = 3` and preserves all attachment filenames (`attachments/<name>`), keeping both older unoptimized backups and newly compressed ZIPs cleanly restorable across versions `1..3` without altering existing staging, promotion, or SQLite rollback logic.
- Import-time image compression (`AttachmentManager`) and Word/PDF/Excel exports remain untouched.

## 5. Tests Created or Updated
- Created `app/src/test/java/com/example/BackupImageCompressionTest.kt` (17 tests) verifying:
  - `Original`, `Balanced`, and `Compact` profiles and comparative output sizes.
  - PNG transparency preservation (transparent/opaque pixel verification), WebP optimization, EXIF `ORIENTATION_ROTATE_90` preservation, and no upscaling of small images.
  - Rejection of larger compressed outputs and savings below the 5% threshold.
  - Safe inclusion of unsupported formats and corrupted images alongside valid photos.
  - Non-mutation of live attachment files (`SHA-256` & byte length) and Room DB rows.
  - Restorability of both older legacy v2 ZIP archives and newly optimized ZIP backups.
  - Temp file cleanup on success/failure, coroutine/predicate cancellation removing incomplete ZIP destinations, DataStore preference persistence/restore, and an end-to-end multi-image backup/size-comparison/fresh-install-restore scenario.

## 6. Test Results
- `./gradlew :app:testDebugUnitTest --console=plain`: **45 passed, 0 failed, 0 skipped** across all 7 suites (`AttachmentManagerTest`: 3, `BackupImageCompressionTest`: 17, `BackupAndRestoreTest`: 12, `ExampleRobolectricTest`: 1, `ExampleUnitTest`: 6, `ParserAndImporterTest`: 3, `PhifaDatabaseAndMigrationTest`: 3).

## 7. Build Results
- `./gradlew :app:assembleDebug --console=plain` and `compile_applet`: **BUILD SUCCESSFUL** with zero Kotlin or resource compilation errors.

## 8. Remaining Limitations
- PNG attachments (such as screenshots/diagrams) are compressed losslessly as PNG rather than lossy JPEG to avoid artifacts and alpha loss, so PNGs already below the profile pixel limit may show minimal savings or retain original bytes under the 5% threshold.
- Unsupported image formats cannot be recompressed and are preserved unchanged in the archive.
- Automated verification ran under JVM/Robolectric rather than a physical Android device or ADB-connected emulator (not available in this environment).
