ITLOG Offline — Reliability, Data Protection & Project Cleanup

You are working on my existing Android application, ITLOG Offline, in the GitHub repository:

https://github.com/itcoolstuff/ITLOG_Offline

This is an existing application that I like. It has already been developed, and its current functionality, visual identity, navigation, and general user experience should be preserved.

Your task is to perform a controlled engineering improvement phase focused on:

1. Reliability and data integrity.
2. Backup and restore safety.
3. Database migration management.
4. Attachment handling.
5. Automated testing.
6. Android backup configuration.
7. Removal of genuinely unnecessary project files and dependencies.
8. Documentation and build verification.

This is NOT a redesign, rewrite, or opportunity to replace the existing architecture with a new one.

---

PHASE 1 — UNDERSTAND THE EXISTING APPLICATION

Before changing anything:

1. Inspect the complete repository and understand its architecture.
2. Identify the main application components, data models, repositories, database, ViewModels, screens, utilities, and build configuration.
3. Identify all existing functionality and how the components depend on each other.
4. Inspect the current GitHub Actions build workflow.
5. Inspect all existing tests.
6. Inspect Firebase-related files and determine whether they are actively used, prepared for future functionality, or obsolete.
7. Identify files and dependencies that are genuinely unused.

The current project uses:

- Kotlin.
- Jetpack Compose.
- Room for local database storage.
- DataStore for preferences.
- Android notifications and reminders.
- PDF, Excel, and DOCX export functionality.
- JSON and ZIP backup/restore.
- Local attachment storage.
- Firestore security rules and associated tests/configuration.

Verify these details against the actual source before making assumptions.

Produce a short audit identifying:

- What works and should remain untouched.
- Reliability weaknesses.
- Missing tests.
- Potential data-loss risks.
- Unused files and dependencies.
- Recommended changes.

Do not begin a broad rewrite.

PHASE 2 — BACKUP AND RESTORE HARDENING

This is the highest-priority improvement.

The application already supports JSON and ZIP backups, including attachments. Preserve this functionality and improve its reliability.

A. Validate backup files

Improve backup import validation.

The application should:

- Reject invalid or corrupted JSON.
- Validate the backup schema version.
- Reject unsupported future schema versions rather than silently interpreting them.
- Validate required fields and data types.
- Handle missing optional fields safely.
- Detect duplicate or invalid record IDs.
- Validate dates, timestamps, and attachment references.
- Provide understandable error messages.

Do not silently discard important user data during import.

Where records are skipped because they are invalid, report the number and reason.

B. Protect against oversized ZIP files

The current ZIP import implementation reads the archive into memory and extracts attachment files into a staging directory.

Improve this process.

Implement sensible configurable limits for:

- Maximum backup file size.
- Maximum uncompressed archive size.
- Maximum individual attachment size.
- Maximum number of archive entries.
- Maximum backup JSON size.

Prevent ZIP bombs and excessive memory consumption.

Reject:

- Invalid archive entries.
- Unexpected file paths.
- Duplicate attachment filenames.
- Unexpected file types.
- Archives missing the required backup data.

Use safe extraction practices. Never allow archive paths to write outside the intended staging directory.

Avoid loading unnecessarily large files entirely into memory. Prefer bounded streaming where practical.

C. Make restore operations recoverable

Review the existing restore process carefully.

Currently, attachments are copied into permanent internal storage before the database restore transaction completes.

Improve this behavior.

The desired process:

1. Read and validate the backup.
2. Extract attachments into temporary staging storage.
3. Verify that required attachment files exist and are readable.
4. Prepare the database restore.
5. Copy or promote validated attachments into permanent storage safely.
6. Restore database records inside an appropriate Room transaction.
7. Confirm that the restore completed successfully.
8. Clean up temporary files.

If the database restore fails, do not leave the application in an inconsistent state.

If attachment copying fails, do not silently create database records that reference missing attachments.

Implement rollback or cleanup where practical.

Ensure temporary files are cleaned up after:

- Successful restore.
- Failed restore.
- Cancelled restore.
- Interrupted operations where cleanup can safely occur on the next application launch.

D. Improve restore feedback

Before replacing existing data, clearly inform the user.

Show a preview containing:

- Number of work logs.
- Number of people.
- Number of departments.
- Number of roles.
- Number of templates.
- Number of attachments.

Clearly distinguish between:

- Merge/import without replacing existing records.
- Full restore replacing existing records.

Never silently replace existing user data.

Keep the current interface and visual style. Improve the existing dialogs rather than introducing a new design system.

E. Test backup and restore

Create tests covering:

- JSON backup export and import.
- ZIP backup export and import.
- Backup containing attachments.
- Missing attachment files.
- Corrupted JSON.
- Invalid ZIP.
- Empty backup.
- Unsupported schema version.
- Duplicate attachment names.
- Oversized archives.
- Partial extraction failures.
- Database restore failures.
- Merge versus replace behavior.
- Older supported backup versions.

Verify that a complete backup can be restored without losing information.

PHASE 3 — DATABASE AND MIGRATION SAFETY

The existing Room database is version 3 and already contains migrations from versions 1 to 2 and 2 to 3.

Preserve these migrations.

Do not replace them with destructive migration.

Required improvements

1. Enable Room schema export.
2. Create and maintain a schema directory in the repository.
3. Store exported database schema snapshots under version control.
4. Ensure future schema changes include explicit migrations.
5. Add migration tests using representative earlier database versions.
6. Verify that old records remain intact after migration.
7. Verify that existing attachments and references remain valid.
8. Test migrations involving missing, null, or default values where applicable.

Use the existing Room architecture.

Do not change the database structure unless there is a clear technical requirement.

If a schema change becomes necessary, explain why before implementing it.

PHASE 4 — ATTACHMENT MANAGEMENT

Review AttachmentManager and all attachment-related repository operations.

Improve:

- Safe filename handling.
- File existence checks.
- Failed copy handling.
- Duplicate filename handling.
- Storage cleanup.
- Invalid attachment reference handling.
- Attachment recovery after backup restoration.

Ensure that attachment files remain inside the application's internal attachment directory.

Do not delete attachments that are still referenced by existing work logs.

Add a safe orphan-attachment cleanup mechanism if appropriate.

It must first verify that a file is not referenced by any existing record.

Preserve the existing image compression and orientation-handling functionality.

PHASE 5 — ANDROID BACKUP CONFIGURATION

Review:

- AndroidManifest.xml.
- backup_rules.xml.
- data_extraction_rules.xml.

The current backup XML files are largely templates.

Define a deliberate backup policy.

Determine which application data should be included in Android Auto Backup and device transfer, and which data should be excluded.

Pay particular attention to:

- Work logs.
- People and organizational data.
- Application preferences.
- Attachments.
- Temporary export and restore files.

Avoid unintended exposure or duplication of sensitive application data.

Do not disable Android backup blindly. Make an informed decision based on the actual storage architecture.

The application's own JSON/ZIP backup and restore must remain available and reliable independently of Android's automatic backup mechanisms.

Document the final policy.

PHASE 6 — AUTOMATED TESTING

Expand the current testing strategy without unnecessarily complicating the project.

Add meaningful tests for:

- Room database operations.
- Database migrations.
- Backup serialization.
- Backup validation.
- ZIP extraction.
- Attachment management.
- Restore consistency.
- Tag parsing.
- Invalid and incomplete log entries.
- Import edge cases.

Review the existing Firestore security tests.

Determine whether they are still relevant to the current application architecture.

If they are relevant, make their execution reproducible and retain them.

If Firebase-related files are not actively used by the application, do not automatically delete them. First determine whether they are retained intentionally for security rules, future cloud functionality, or deployment.

The test suite should catch regressions without requiring unnecessary infrastructure.

PHASE 7 — OFFLINE RELIABILITY AND USER FEEDBACK

The application is called ITLOG Offline. Local operation is a fundamental requirement.

Verify that ordinary logging, browsing, editing, searching, and exporting continue to work without an internet connection wherever those functions are intended to be local.

Do not introduce an internet requirement for ordinary logging.

If any cloud-related functionality currently exists, make its state understandable.

Users should not be left wondering whether their information has been saved.

Provide clear feedback for:

- Successful local saves.
- Failed local saves.
- Failed imports and exports.
- Backup failures.
- Restore completion.
- Restore failure.

Avoid unnecessary background synchronization or additional cloud services.

Do not invent cloud synchronization features that the application does not currently implement.

PHASE 8 — CLEAN UP THE REPOSITORY

I explicitly want unnecessary files removed.

However, perform this carefully.

First, inventory the repository.

Inspect all files and determine whether they are:

1. Required application source files.
2. Required build or configuration files.
3. Required Android resources.
4. Required test files.
5. Required CI/CD files.
6. Documentation.
7. Generated or temporary files.
8. Obsolete or genuinely unused files.

Cleanup rules

Remove files only when their lack of use has been verified.

Check references in:

- Kotlin source.
- XML layouts and resources.
- AndroidManifest.xml.
- Gradle scripts.
- Version catalogs.
- GitHub Actions workflows.
- Firebase configuration.
- Tests.
- Build scripts.

Also review unused dependency declarations in gradle/libs.versions.toml and unused dependencies in the application Gradle configuration.

Remove dependencies only when they are not required by any active source, test, plugin, or build configuration.

Do not remove a dependency simply because it is currently commented out without checking its purpose.

Do not remove:

- Gradle wrapper files.
- Required Gradle configuration.
- Android resources that are referenced indirectly.
- GitHub Actions build workflows.
- Required application metadata.
- Existing migration history.
- Existing tests that still serve a purpose.
- Firebase rules and tests without establishing whether they are still needed.
- .env.example or other required configuration templates.

Pay particular attention to the Firebase-related files:

- firebase.json
- firebase-blueprint.json
- firestore.rules
- firestore.test.js

Determine whether they are active, retained for a planned integration, or obsolete.

Do not delete them just because Firebase dependencies are currently commented out.

If a file is genuinely obsolete, remove it and explain why.

Cleanup report

At the end, provide a list of:

- Files removed.
- Dependencies removed.
- Files retained despite appearing unused.
- Reason for each decision.

Keep the repository clean and maintainable, not artificially minimal.

PHASE 9 — DOCUMENTATION

Add a concise README.md at the repository root if one does not already exist.

It should explain:

- What ITLOG Offline does.
- Main features.
- Technology stack.
- Local database architecture.
- Offline behavior.
- Backup and restore.
- Attachment storage.
- How to build the APK.
- How to run the tests.
- Database migration policy.
- Android backup policy.

Keep the documentation practical and accurate.

Do not claim that a feature exists unless it has been verified in the source.

PHASE 10 — BUILD AND VERIFICATION

After implementing the changes:

1. Run the available unit tests.
2. Run the Android build.
3. Run instrumentation tests where the environment supports them.
4. Run Firestore rules tests if they remain part of the project.
5. Verify that the debug APK can be generated.
6. Verify that the existing GitHub Actions workflow still works.
7. Check for unresolved references to removed files and dependencies.
8. Check that no secrets or credentials have been introduced into the repository.
9. Review the final changes for accidental UI or functionality regressions.

Use the existing Gradle and Android configuration wherever possible.

Do not silently modify the application ID, namespace, signing configuration, minimum SDK, or target SDK.

If a build or test cannot be executed because the environment lacks a required SDK, emulator, secret, or service, report that limitation honestly. Do not claim that it passed.

---

STRICT DEVELOPMENT RULES

These rules are mandatory.

1. Preserve the current UI, visual identity, colors, typography, navigation, and interaction patterns.
2. Do not redesign the dashboard.
3. Do not remove existing application features.
4. Do not replace Room with another database.
5. Do not introduce a new backend.
6. Do not introduce unnecessary dependencies.
7. Do not rewrite working modules merely to make them look cleaner.
8. Avoid large architectural changes.
9. Preserve existing user data and backward compatibility.
10. Do not use destructive database migration.
11. Do not silently discard imported records or attachments.
12. Do not hardcode secrets, passwords, or API keys.
13. Keep the code readable and maintainable.
14. Make the smallest safe change that solves each identified problem.

If you discover a serious architectural issue that cannot be fixed safely within these constraints, explain it and propose a solution rather than making an uncontrolled change.

FINAL DELIVERABLE

When finished, provide a clear engineering report containing:

1. Summary of improvements.
2. Backup and restore changes.
3. Database and migration changes.
4. Attachment management changes.
5. Android backup configuration changes.
6. Tests added and their results.
7. Files and dependencies removed.
8. Files deliberately retained.
9. Build verification results.
10. Remaining limitations or recommended future work.

Include a concise list of the most important changed files.

Final objective:

Make ITLOG Offline a more dependable, recoverable, maintainable application while preserving the product I already like.

Do not turn a working application into a different application.

Improve its engineering quality, protect its data, clean up the repository, and leave its identity intact.
