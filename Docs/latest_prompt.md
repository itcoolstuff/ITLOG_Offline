ITLOG Offline — Photo Management & Dashboard Intelligence Upgrade

Project context

You are working on the existing Android application ITLOG Offline.

Repository: https://github.com/itcoolstuff/ITLOG_Offline
Branch: "main"

This is an existing, functional Kotlin Android application built with Jetpack Compose, Room, DataStore, and offline-first architecture.

The application already supports:

- Work log creation and management.
- Local database storage.
- Attachments and image compression.
- PDF, Excel, and DOCX exports.
- JSON/ZIP backup and restore.
- Dashboard metrics, charts, filters, and drilldowns.
- Executive report generation.

This is an enhancement task, NOT a redesign or rewrite.

First inspect the existing codebase carefully. Understand the current architecture, attachment workflow, database models, dashboard calculations, and UI conventions before changing anything.

Preserve all existing working functionality.

---

SCOPE 1 — Improve Photo Capture and Selection

1.1 Add direct camera capture

Currently, users must take pictures separately and then select them from the in-app gallery.

Add a direct camera option inside the existing work-log attachment interface.

Users should have two clear actions:

- Take Photo — opens the device camera and captures a picture directly into the current work log.
- Choose Photos — opens the Android photo picker and allows multiple selections.

Use Android's appropriate Activity Result APIs.

For camera capture:

- Use "ActivityResultContracts.TakePicture()".
- Create a safe destination URI for the photo before launching the camera.
- Use the existing application storage conventions and FileProvider where appropriate.
- Handle cancellation, camera errors, and failed captures.
- Ensure temporary files are cleaned up when appropriate.
- Do not require broad storage permissions unnecessarily.

A successfully captured photo must be imported into the existing attachment system.

1.2 Multiple photo selection

Replace the current single-photo picker with:

"ActivityResultContracts.PickMultipleVisualMedia(3)"

Requirements:

- Allow selecting up to 3 photos per selection operation.
- Users can repeat the operation to add more photos.
- Retain the existing maximum of 6 attachments per work log.
- Calculate remaining capacity before opening the picker.
- Never allow the user to exceed the six-photo limit.
- If only two attachment slots remain, allow at most two selections.

1.3 Stability and memory management

Stability is particularly important.

The existing "AttachmentManager.compressAndSaveUri()" already handles image processing and internal storage.

Reuse it wherever possible.

Do not introduce a second image-processing architecture without a compelling technical reason.

Process selected images sequentially, not all at once.

Requirements:

- Avoid loading several full-resolution images into memory simultaneously.
- Preserve the existing image compression behavior:
  - Maximum edge: 1280 px.
  - JPEG quality: 80.
- Do not weaken existing filename validation or safe-path handling.
- Handle unsupported, corrupted, inaccessible, or invalid images gracefully.
- If one image fails, continue processing the remaining selected images.
- Keep successfully imported images even if another image fails.
- Show a clear progress indicator while importing multiple photos.
- Show a useful result, such as 2 of 3 photos successfully added.
- Prevent duplicate processing from rapid repeated taps.
- Ensure the work log's attachment list is updated correctly.

1.4 Attachment interface

Keep the existing visual identity and attachment interface style.

Improve the interface only where necessary to accommodate the new workflow.

The user should be able to:

- Take a photo.
- Select multiple existing photos.
- Preview attached photos.
- Remove an attached photo.
- Add more photos while capacity remains.
- See the current attachment count, for example "3/6".

Do not introduce a complicated new gallery system.

---

SCOPE 2 — Improve Dashboard Intelligence

The dashboard already contains useful metrics and visualizations.

Do not remove or replace existing features.

Preserve:

- Existing KPI cards.
- Signal/noise visualization.
- Department demand chart.
- Weekly activity cadence.
- Top requesters/roles.
- Timeframe selection (week/month/all).
- Existing drilldown interactions.
- Executive report and sharing functionality.

Build on the existing "DashboardMetrics" architecture.

The goal is to make the dashboard more informative about daily IT operations and the work being performed.

2.1 Today's activity — At a glance

Add a compact section highlighting today's activity.

Display metrics such as:

- Work logs created today.
- Total recorded effort today.
- Completed tasks.
- Pending or ongoing tasks.
- Emergency interventions.
- Routine interventions.
- Number of work logs containing photographic evidence.

Use actual data from the database.

Clearly distinguish task counts from recorded effort.

Do not assume that recorded effort equals elapsed working time.

2.2 Daily activity timeline

Add a chronological daily activity section.

Display available information such as:

- Work-log title or description.
- Requester.
- Department.
- Issue category.
- Status.
- Recorded effort, where available.
- Timestamp, but only if the underlying data actually stores a reliable timestamp.

Important:
If the application does not store a reliable time-of-day or event timestamp, do not invent one.

Use the actual available date information and organize entries accordingly.

Allow the user to open an activity to view its corresponding work-log details.

Keep the timeline compact and readable. Avoid overwhelming the dashboard.

2.3 Personal productivity insights

Add a section with useful statistics derived from actual work-log data.

Potential metrics:

- Average work logs per active day.
- Total recorded effort over the selected period.
- Most active weekday.
- Most frequently supported department.
- Most common issue category.
- Number of active days.
- Completed versus pending task ratio.

Only implement metrics that can be calculated reliably from existing fields.

Avoid meaningless gamification, invented scores, or arbitrary productivity ratings.

Do not present task count as a measure of work quality.

2.4 Period comparisons

Improve the dashboard's ability to show changes over time.

Where reliable data exists, compare:

- This week versus last week.
- This month versus last month.
- Current period versus previous equivalent period.

Useful comparisons include:

- Work-log volume.
- Recorded effort.
- Emergency interventions.
- Completed tasks.

Show absolute values and simple percentage changes where meaningful.

Handle zero-value previous periods safely. Do not display misleading percentages or divide by zero.

Ensure comparisons use consistent date boundaries and respect the user's local date.

2.5 IT Operations Pulse

Add a compact operational intelligence section.

Highlight:

- Most active departments.
- Most frequent issue categories.
- Emergency versus routine workload.
- Departments generating recurring requests.
- Requesters generating repeated requests, where the data supports this.

The purpose is to help identify workload patterns and recurring IT support needs.

Do not label someone or a department as problematic simply because they generate many requests.

Use neutral language such as:

- Most supported departments.
- Frequent request categories.
- Repeated support requests.

2.6 Weekly executive summary

Improve the existing executive report rather than creating a competing reporting system.

Include, where supported by the data:

1. Reporting period.
2. Total work logs.
3. Total recorded effort.
4. Completed and pending work.
5. Emergency interventions.
6. Departments supported.
7. Main issue categories.
8. Important accomplishments or work-log highlights.
9. Outstanding tasks.
10. Notable workload changes compared with the previous period.

Keep the report professional, concise, and suitable for management.

Preserve existing copy/share functionality.

Do not fabricate accomplishments or conclusions.

---

DESIGN REQUIREMENTS

Preserve ITLOG's existing visual identity.

The interface should remain:

- Professional.
- Practical.
- Desktop-inspired, but mobile-friendly.
- Easy to read.
- Efficient rather than decorative.

Use the existing console-style blue and white palette, with restrained status colors:

- Green for completed or healthy states.
- Yellow for warnings or attention.
- Red for critical situations.

Avoid:

- Excessive colors.
- Large decorative cards.
- Unnecessary animations.
- Tiny text.
- Excessive charts.
- Redundant information.

Use compact cards, readable labels, clear numerical values, and sensible spacing.

The dashboard should feel like a useful IT operations console, not a colorful business intelligence demo.

---

TECHNICAL AND DATA SAFETY REQUIREMENTS

These requirements are mandatory.

1. Preserve the existing offline-first architecture.
2. Do not introduce cloud dependencies or external services.
3. Preserve all existing work logs, attachments, references, and settings.
4. Avoid database schema changes unless absolutely necessary.
5. If a migration is necessary, implement it safely and test it.
6. Do not reset, recreate, or clear the database.
7. Do not change backup or restore behavior unnecessarily.
8. Reuse existing attachment storage and compression logic.
9. Do not break PDF, Excel, or DOCX exports.
10. Do not change unrelated application screens.
11. Keep existing navigation and interaction patterns.
12. Avoid unnecessary third-party dependencies.
13. Maintain compatibility with the project's existing Android SDK and dependency versions.

Do not silently remove existing features to simplify implementation.

---

TESTING AND VALIDATION

Before considering the task complete, test the following.

Photo functionality

- Direct camera capture works.
- Camera cancellation is handled correctly.
- Multiple selection works, up to three photos per operation.
- Users can add more photos in a subsequent operation.
- Six attachments is enforced as the maximum.
- Sequential compression works.
- Failed image imports do not destroy successfully imported images.
- Removing attachments works.
- Existing attachments remain available after restarting the application.
- Backup and restore still preserve attachments.

Dashboard functionality

- Today's metrics are calculated correctly.
- Completed and pending counts match actual work-log statuses.
- Recorded effort is calculated correctly.
- Period comparisons handle empty periods safely.
- Department and category statistics are accurate.
- Timeline entries use real stored dates/timestamps only.
- Existing dashboard filters and drilldowns still work.
- Executive report generation remains functional.

Final validation

- Run the existing unit tests.
- Add or update tests for new metric calculations and attachment behavior.
- Build the debug APK successfully.
- Check for compilation errors and important warnings.
- Verify that existing navigation and screens still work.

---

IMPLEMENTATION APPROACH

Work incrementally.

1. Inspect the existing implementation.
2. Identify the smallest set of files that need changes.
3. Implement the photo workflow.
4. Validate photo handling and attachment persistence.
5. Extend dashboard calculations.
6. Add dashboard UI components.
7. Extend the existing executive report.
8. Run tests and build the application.
9. Review the final changes for regressions.

Do not perform a broad refactor.

Do not replace working code simply because a different architecture is available.

If an existing feature already satisfies a requirement, preserve and reuse it.

If a requested metric cannot be calculated reliably from existing data, explain why instead of inventing a value.

Final response

When finished, provide:

- A concise summary of implemented changes.
- Files modified.
- Any database migrations, if applicable.
- Tests performed and their results.
- Build status.
- Any limitations or remaining issues.

Priority: Reliability, data preservation, offline operation, and a better daily user experience.

The result should feel like a natural evolution of ITLOG Offline, not a different application.
