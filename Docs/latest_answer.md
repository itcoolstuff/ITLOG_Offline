# Engineering Report — Photo Management & Dashboard Intelligence Upgrade (ITLOG Offline / Phifa Log)

## 1. Summary of Implemented Changes

### Scope 1 — Photo Capture & Multiple Photo Selection
- **Direct Camera Capture (`TakePicture`)**: Added **Take Photo** alongside **Choose Photos** in both the Log Composer strip (`LogScreen.kt`) and `EditWorkLogDialog` (`LogDialogs.kt`). Uses `ActivityResultContracts.TakePicture()` with safe `FileProvider` URIs pointing inside `cacheDir/camera_temp/`. No broad storage permissions or extra runtime camera permissions are required. Temp capture files are deleted immediately after import, cancellation, or error, and stale `camera_temp` artifacts are cleaned up by `AttachmentManager.cleanupStaleTempFiles`.
- **Multiple Photo Selection (`PickMultipleVisualMedia`)**: Replaced single-photo picking with capacity-aware launcher selection (`PickVisualMedia` when 1 slot remains, `PickMultipleVisualMedia(2)` when 2 remain, `PickMultipleVisualMedia(3)` when 3+ remain), enforcing up to 3 photos per pick and the strict 6-photo limit per work log across repeated operations.
- **Sequential Compression & Memory Safety**: Reuses `AttachmentManager.compressAndSaveUri()` (max edge `1280 px`, JPEG quality `80`, existing filename validation) inside `AttachmentManager.compressAndSaveUrisSequentially()`, processing images one at a time, isolating per-image failures so partial batches still save, blocking duplicate concurrent imports via `photoImportMutex` in `MainViewModel`, showing a live linear progress indicator (`Importing X of Y...`), and reporting accurate results (e.g., `2 of 3 photo(s) added`).

### Scope 2 — Dashboard Intelligence Upgrade
- **Preserved Existing Console**: Retained all existing KPI cards, Signal/Noise donut chart, Department Demand bars, Mon–Sat cadence chart, Top Requesters list, timeframe chips (`Week`, `Month`, `All Time`), click-to-drill filters, and copy/share executive brief actions.
- **Today's Activity — At a Glance**: Added `TodayActivitySummary` and `TodayAtAGlanceCard` showing today's logged entries, recorded effort (explicitly separated from task count and shift length), completed vs. pending/ongoing counts, emergency vs. routine counts, and logs with photographic evidence.
- **Daily Activity Timeline**: Added `DailyTimelineEntry` and `DailyTimelineCard` organized chronologically per entry date. Displays stored `HH:mm` timestamps only for reliable `LogSource.CHAT` entries whose epoch matches the entry's date (imported entries with synthetic `09:00` times omit fabricated times). Tapping any timeline row opens `EditWorkLogDialog` directly over the dashboard for inspection, photo preview/editing, and status updates.
- **Personal Workload Insights**: Added `ProductivityInsights` and `ProductivityInsightsCard` calculating active days, average logs per active day, total recorded effort, most active weekday, most supported department, most common issue category, and completed vs. pending ratio strictly from database rows (no invented scores).
- **Period-over-Period Comparisons**: Added `PeriodComparisonSummary` (`calculateSafePercentChange`) comparing current vs. previous week/month across volume, recorded effort, completed tasks, and emergencies using consistent local date boundaries and zero-safe percentage formatting (`null` / `0 prior` when previous period is 0).
- **IT Operations Pulse**: Added `OpsPulseSummary` and `OpsPulseCard` showing emergency vs. routine/project split, most supported departments, frequent request categories, and neutral recurring department/requester patterns (`>= 2` requests) with drill-down chips.
- **Executive Summary Report (`bossReportText`)**: Expanded the plain-text executive summary with all 10 management sections derived strictly from stored data while preserving copy and Android Share actions.

## 2. Files Created & Modified
- **Created**:
  - `app/src/main/java/com/example/domain/DashboardAnalytics.kt` — Pure, testable analytics and executive summary engine (`TodayActivitySummary`, `DailyTimelineEntry`, `ProductivityInsights`, `PeriodComparisonSummary`, `OpsPulseSummary`).
  - `app/src/test/java/com/example/PhotoWorkflowAndDashboardMetricsTest.kt` — Robolectric test suite covering camera temp lifecycle/cancellation, sequential batch compression/capacity caps, today's metrics, real timeline timestamps, zero-safe period comparisons, operations pulse, and the 10-point executive report.
- **Modified**:
  - `app/src/main/res/xml/file_paths.xml` — Exposed `cache_dir/camera_temp/` for `FileProvider`.
  - `app/src/main/java/com/example/domain/AttachmentManager.kt` — Added `AttachmentBatchImportResult`, camera temp/FileProvider URI helpers, `compressAndSaveCameraFile`, `compressAndSaveUrisSequentially`, and `camera_temp` cleanup.
  - `app/src/main/java/com/example/ui/MainViewModel.kt` — Added `PhotoImportProgress`, mutex-guarded `attachPhotosFromUris` & `attachCameraPhotoFromFile`, extended `DashboardMetrics`, and delegated metric calculation to `DashboardAnalytics`.
  - `app/src/main/java/com/example/ui/components/LogDialogs.kt` — Added shared `rememberPhotoAttachmentActions` (`TakePicture` + `PickVisualMedia`/`PickMultipleVisualMedia(2/3)`), dual camera/gallery buttons, progress bar, and `X/6` counter in `EditWorkLogDialog`.
  - `app/src/main/java/com/example/ui/screens/LogScreen.kt` — Updated composer strip with **Take Photo** & **Choose Photos (X/6)** chips and live batch import progress.
  - `app/src/main/java/com/example/ui/screens/DashboardScreen.kt` — Added Today's Activity, Daily Activity Timeline, Period Comparisons, Personal Workload Insights, and IT Operations Pulse cards matching Phifa Log's white/blue/status palette.
  - `app/src/main/java/com/example/ui/AppNavigation.kt` — Wired new batch/camera photo handlers into `LogScreen` and enabled opening `EditWorkLogDialog` / `PhotoPreviewDialog` directly from Dashboard timeline entries.
  - `app/src/main/java/com/example/ui/i18n/AppStrings.kt` — Refactored `AppStrings` from a large constructor `data class` into an `@Immutable interface` with `EnglishStrings` / `FrenchStrings` singleton `object`s (preventing Dalvik/ART 255-argument register overflow / `VerifyError` on startup) and added all English/French UI strings for the new photo workflow and dashboard intelligence features.

## 3. Database Migrations
- **None**. Room database remains on schema version `3`; all metrics, photo attachments, timeline timestamps, and backup/restore behaviors operate cleanly on existing `WorkLog` fields without altering tables or requiring migrations.

## 4. Tests Performed & Results
- `./gradlew :app:testDebugUnitTest :app:assembleDebug --console=plain`: **51 passed, 0 failed, 0 skipped** across all 8 test suites (`PhotoWorkflowAndDashboardMetricsTest`: 6, `AttachmentManagerTest`: 3, `BackupImageCompressionTest`: 17, `BackupAndRestoreTest`: 12, `ParserAndImporterTest`: 3, `PhifaDatabaseAndMigrationTest`: 3, `ExampleRobolectricTest`: 1, `ExampleUnitTest`: 6).

## 5. Build Status
- `./gradlew :app:assembleDebug --console=plain` and `compile_applet`: **BUILD SUCCESSFUL** with zero Kotlin or resource compilation errors.

## 6. Limitations / Notes
- `ActivityResultContracts.TakePicture()` and `PickMultipleVisualMedia` launcher intents are wired through standard Jetpack Compose Activity Result APIs and verified up to the `FileProvider` URI / sequential `AttachmentManager` storage layer in Robolectric; interactive device camera/gallery sheet behavior should be spot-checked on hardware or emulator (no live ADB/emulator available in this container).
- Note regarding existing behavior: in `AttachmentManager` under Robolectric, `ShadowBitmapFactory` returns mock bitmaps for arbitrary non-empty text bytes, so the Robolectric partial-failure test uses an unreadable missing URI to exercise stream/decoder failure deterministically alongside real valid JPEGs.
