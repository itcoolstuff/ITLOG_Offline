lITLOG Offline — Smart Backup Image Compression Engine

You are working on the existing Android application ITLOG Offline.

Repository: https://github.com/itcoolstuff/ITLOG_Offline

Your task is to implement a complete, production-quality Smart Backup Image Compression Engine.

This is a focused engineering improvement to the existing backup and restore system. Do not redesign the application or unnecessarily modify unrelated features.

1. Main objective

Optimize images when creating ZIP backups so that backup files are significantly smaller while retaining good visual quality.

The application must continue to:

- Work entirely offline.
- Preserve all work logs, records, references, and attachments.
- Restore backups successfully on a newly installed application.
- Support existing backups created by previous versions.
- Maintain the current user interface, navigation, branding, and functionality.

Critical rule: Never modify, replace, or recompress the original images stored in the application's attachment directory.

Compression must happen exclusively during ZIP backup creation.

2. Audit the existing implementation first

Before changing anything, inspect the existing code and understand:

- "BackupManager"
- "AttachmentManager"
- "WorkLogRepository"
- "BackupPayload"
- ZIP backup creation and parsing
- Attachment filename handling
- Work log attachment references
- Existing backup and restore tests
- Existing backup UI and settings

Follow the actual repository structure and use the existing architecture.

Do not create duplicate managers, competing backup implementations, or unnecessary abstractions.

Preserve existing backup compatibility.

3. Compression profiles

Implement three backup compression profiles:

Profile| Maximum image dimension| Quality target| Purpose
Original| Original dimensions| Original quality| Preserve original image bytes
Balanced| 1280 px| 75–80| Recommended default
Compact| 1024 px| 60–70| Smaller backups

These are initial targets, not guaranteed output sizes. Adapt compression based on image type, dimensions, and actual results.

Balanced must be the default profile.

The Original profile must preserve original image bytes.

4. Intelligent image processing

Implement an image-processing pipeline that:

1. Identifies the image format.
2. Reads image dimensions.
3. Determines whether resizing is necessary.
4. Applies the selected compression profile.
5. Removes unnecessary metadata when re-encoding.
6. Preserves visual orientation, including EXIF rotation.
7. Preserves transparency when processing PNG images.
8. Compares the resulting image size against the original.
9. Uses the compressed result only when it provides meaningful savings.
10. Falls back to the original file whenever processing fails or compression is not beneficial.

Do not blindly convert every image to JPEG.

Consider the image content:

- JPEG photographs: use adaptive JPEG compression.
- PNG screenshots, diagrams, and images containing text: preserve transparency and use an appropriate lossless or safe optimization strategy.
- WebP images: preserve or optimize the format when supported.
- Unsupported or corrupted images: include the original file instead of silently skipping it.

Avoid unnecessary repeated lossy compression.

If the optimized result is not at least 5% smaller than the original, retain the original bytes.

Do not upscale images.

5. Memory and performance

ITLOG must remain efficient on ordinary Android devices.

The compression engine must:

- Avoid loading many full-resolution images into memory simultaneously.
- Process images individually.
- Use appropriate bitmap downsampling.
- Release bitmap resources promptly.
- Use temporary/cache storage for optimized files.
- Avoid storing additional permanent copies of compressed attachments.
- Clean temporary files after success, failure, or cancellation.
- Avoid unnecessary CPU and memory consumption.

Do not introduce cloud services, remote APIs, subscriptions, or paid dependencies.

All image processing must happen locally on the Android device.

6. Backup integrity and attachment references

This is one of the most important parts of the implementation.

Existing work logs reference attachments through filenames stored in their attachment paths.

The backup system must guarantee that:

- Every referenced attachment is included in the backup.
- No attachment reference becomes invalid.
- Every attachment in the backup has a corresponding file.
- All work log records remain intact.
- Image optimization does not modify the original Room database.
- The restored application can open every restored attachment.

Prefer preserving original attachment filenames and extensions.

If a format conversion or filename change is necessary, update the attachment references in the serialized backup JSON consistently.

Never change the live database references simply to accommodate backup compression.

Maintain compatibility with older ZIP backups and their existing filenames.

Before declaring a backup successful, validate the ZIP contents and all attachment references.

If compression of one image fails, include its original file and continue safely.

Never silently omit a picture.

7. Backup compression report

Improve the existing backup experience with a simple, clear compression summary.

After a ZIP backup is created, display actual measured results:

- Original total image size.
- Final image size included in the backup.
- Total ZIP backup size.
- Number of images processed.
- Number of images optimized.
- Number of images retained unchanged.
- Space saved.
- Percentage of space saved.
- Any images that could not be optimized.

Example layout (illustrative figures only):

Original image data: 48.6 MB
Optimized image data: 12.4 MB
Space saved: 36.2 MB
Reduction: 74.5%
Images processed: 126

Calculate all figures from actual files. Never display sample or invented statistics.

Keep the existing visual style. Use simple typography, restrained colors, and clear information.

If practical, show backup progress during processing.

Support cancellation safely if the existing architecture permits it. Cancellation must clean temporary files and must not leave incomplete backups presented as successful.

8. User interface

Add a small compression setting to the existing backup interface.

Allow the user to select:

- Original
- Balanced
- Compact

Balanced should be selected by default.

Persist the user's selected profile using the application's existing settings mechanism, preferably DataStore if appropriate.

Do not introduce a large settings redesign.

Do not change existing navigation or unrelated screens.

Keep the interface simple and consistent with ITLOG's current appearance.

9. Restore behavior

The restore system must automatically restore optimized backup images without requiring additional user intervention.

A user should not need to know whether an image was compressed during backup.

Preserve the existing restore behavior, including:

- Attachment staging.
- Validation.
- Attachment promotion.
- Database transaction handling.
- Rollback on failure.
- Cleanup of temporary files.

Do not weaken existing security or ZIP validation protections.

The restored pictures must open normally in the application.

10. Testing requirements

Create or extend automated tests for the following scenarios:

1. Original profile preserves image bytes.
2. Balanced profile optimizes suitable photographs.
3. Compact profile produces appropriately smaller images when possible.
4. PNG transparency is preserved.
5. Image orientation is preserved.
6. Small images are not unnecessarily enlarged.
7. Compression output larger than the original is rejected.
8. Compression below the 5% savings threshold retains the original.
9. Unsupported images are included unchanged.
10. Corrupted images do not cause the entire backup to lose attachments.
11. All attachment references remain valid.
12. Optimized ZIP backups restore successfully.
13. Existing older ZIP backups still restore successfully.
14. Original attachment files remain unchanged after backup.
15. The Room database remains unchanged after backup.
16. Temporary files are cleaned after success and failure.
17. Cancellation does not leave an incomplete backup marked as successful.
18. Multiple attachments belonging to different work logs are restored correctly.

Add a realistic end-to-end backup/restore test with multiple images and work log references.

Where possible, verify image dimensions, file sizes, image decodability, and restored attachment availability.

11. Existing functionality must remain intact

Do not break or redesign:

- Work log creation and editing.
- Existing attachment importing.
- Existing attachment compression during import.
- Room database structure.
- Database migrations.
- Backup and restore functionality.
- PDF exports.
- Excel exports.
- DOCX exports.
- Reminders.
- Search and filtering.
- References and other existing records.
- Offline operation.

Do not modify the existing import-time image compression pipeline unless a genuine compatibility issue requires it.

Do not introduce unnecessary database migrations.

Do not remove existing files or dependencies unless you have verified that they are genuinely unused and unrelated to required functionality.

12. Documentation and engineering report

Update the README or appropriate technical documentation to explain:

- The three compression profiles.
- How backup-only compression works.
- Why original attachment files are not modified.
- How older backups remain compatible.
- How compression statistics are calculated.
- Any known limitations.

Produce a concise engineering report listing:

- Files changed.
- Files added or removed.
- Compression implementation details.
- Compatibility considerations.
- Tests created or updated.
- Test results.
- Build results.
- Any remaining limitations.

13. Final verification

After implementation:

1. Run the existing test suite.
2. Run all new tests.
3. Build the Android application.
4. Check for compilation errors and warnings introduced by the changes.
5. Verify that existing backup and restore code still works.
6. Review the final diff for unrelated changes.
7. Verify that no original attachments are modified by the compression process.

If possible, test the following real-world scenario:

- Create several work logs with different attached pictures.
- Create a Balanced ZIP backup.
- Create a Compact ZIP backup.
- Compare their actual sizes.
- Install a fresh copy of ITLOG.
- Restore each backup.
- Verify that all records, references, and pictures are present and accessible.

Do not claim a test passed unless it was actually executed successfully.

Final instruction

Implement this as one coherent feature, using the existing architecture and coding conventions.

Be careful with backup integrity. A smaller backup is not a success if even one record, reference, or picture is lost.

Priority order:

1. Data integrity.
2. Successful restoration.
3. Visual image quality.
4. Meaningful reduction in backup size.
5. Performance and simplicity.

Preserve the application that already works. Improve the backup engine without turning ITLOG into a different application.
