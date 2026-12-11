package com.example.domain

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.example.model.Colleague
import com.example.model.DepartmentItem
import com.example.model.IssueType
import com.example.model.LogSource
import com.example.model.QuickTemplate
import com.example.model.RoleItem
import com.example.model.WorkLog
import com.example.model.WorkStatus
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.CancellationException
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class BackupLimits(
  val maxBackupFileBytes: Long = 150L * 1024L * 1024L,
  val maxUncompressedArchiveBytes: Long = 250L * 1024L * 1024L,
  val maxSingleAttachmentBytes: Long = 25L * 1024L * 1024L,
  val maxArchiveEntries: Int = 2_000,
  val maxBackupJsonBytes: Long = 25L * 1024L * 1024L,
)

data class BackupValidationSummary(
  val isZipArchive: Boolean = false,
  val skippedRecords: Int = 0,
  val skippedReasons: List<String> = emptyList(),
  val missingAttachments: List<String> = emptyList(),
  val warnings: List<String> = emptyList(),
) {
  val hasIssues: Boolean
    get() = skippedRecords > 0 || missingAttachments.isNotEmpty() || warnings.isNotEmpty()
}

data class BackupSettingsPayload(
  val languageCode: String? = null,
  val savedFolderUri: String? = null,
  val savedFolderLabel: String? = null,
  val githubUsername: String? = null,
  val backupCompressionProfile: String? = null,
)

data class BackupPayload(
  val schemaVersion: Int,
  val exportedAtEpochMs: Long,
  val workLogs: List<WorkLog>,
  val people: List<Colleague>,
  val departments: List<DepartmentItem>,
  val roles: List<RoleItem>,
  val templates: List<QuickTemplate> = emptyList(),
  val settings: BackupSettingsPayload? = null,
  val stagedAttachments: Map<String, File> = emptyMap(),
  val validation: BackupValidationSummary = BackupValidationSummary(),
)

object BackupManager {
  const val CURRENT_SCHEMA_VERSION = 3
  private const val STAGING_DIR_NAME = "restore_staging"
  private const val COPY_BUFFER_SIZE = 16 * 1024

  fun suggestBackupFileName(date: LocalDate = LocalDate.now(), asZip: Boolean = false): String {
    val ext = if (asZip) "zip" else "json"
    return "PhifaLog_Backup_${date.format(DateTimeFormatter.ISO_LOCAL_DATE)}.$ext"
  }

  fun stagingDir(context: Context): File {
    return File(context.cacheDir, STAGING_DIR_NAME)
  }

  fun cleanupStaging(context: Context) {
    runCatching { stagingDir(context).deleteRecursively() }
    AttachmentManager.cleanupStaleTempFiles(context)
    BackupImageCompressor.cleanupTempFiles(context)
  }

  fun exportToUri(context: Context, uri: Uri, payload: BackupPayload) {
    val json = serialize(payload)
    context.contentResolver.openOutputStream(uri)?.use { os ->
      os.write(json.toByteArray(Charsets.UTF_8))
      os.flush()
    } ?: error("Unable to open backup destination.")
  }

  fun exportZipToUri(
    context: Context,
    uri: Uri,
    payload: BackupPayload,
    profile: BackupCompressionProfile = BackupCompressionProfile.BALANCED,
    onProgress: (processed: Int, total: Int, currentFileName: String) -> Unit = { _, _, _ -> },
    isCancelled: () -> Boolean = { false },
  ): BackupCompressionReport {
    val builtFile = File(context.cacheDir, "backup_zip_build_${UUID.randomUUID()}.zip")
    return try {
      val report = buildValidatedZipFile(
        context = context,
        destZipFile = builtFile,
        payload = payload,
        profile = profile,
        onProgress = onProgress,
        isCancelled = isCancelled,
      )
      checkNotCancelled(isCancelled)
      context.contentResolver.openOutputStream(uri)?.use { os ->
        builtFile.inputStream().use { input ->
          val buffer = ByteArray(COPY_BUFFER_SIZE)
          while (true) {
            checkNotCancelled(isCancelled)
            val read = input.read(buffer)
            if (read < 0) break
            os.write(buffer, 0, read)
          }
          os.flush()
        }
      } ?: error("Unable to open ZIP backup destination.")
      report.copy(totalBackupBytes = builtFile.length())
    } catch (t: Throwable) {
      if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
        runCatching { File(uri.path!!).delete() }
      } else {
        runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
      }
      throw t
    } finally {
      runCatching { builtFile.delete() }
      BackupImageCompressor.cleanupTempFiles(context)
    }
  }

  fun exportToCacheFile(context: Context, fileName: String, payload: BackupPayload): File {
    val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
    val safeName = File(fileName).name.ifBlank { suggestBackupFileName(asZip = false) }
    val file = File(exportDir, safeName)
    val json = serialize(payload)
    FileOutputStream(file).use { fos ->
      fos.write(json.toByteArray(Charsets.UTF_8))
      fos.flush()
    }
    return file
  }

  fun exportZipToCacheFile(
    context: Context,
    fileName: String,
    payload: BackupPayload,
    profile: BackupCompressionProfile = BackupCompressionProfile.BALANCED,
    onProgress: (processed: Int, total: Int, currentFileName: String) -> Unit = { _, _, _ -> },
    isCancelled: () -> Boolean = { false },
  ): Pair<File, BackupCompressionReport> {
    val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
    val safeName = File(fileName).name.ifBlank { suggestBackupFileName(asZip = true) }
    val finalFile = File(exportDir, safeName)
    val builtFile = File(context.cacheDir, "backup_zip_build_${UUID.randomUUID()}.zip")
    return try {
      val report = buildValidatedZipFile(
        context = context,
        destZipFile = builtFile,
        payload = payload,
        profile = profile,
        onProgress = onProgress,
        isCancelled = isCancelled,
      )
      checkNotCancelled(isCancelled)
      if (finalFile.exists()) finalFile.delete()
      if (!builtFile.renameTo(finalFile)) {
        builtFile.copyTo(finalFile, overwrite = true)
        builtFile.delete()
      }
      finalFile to report.copy(totalBackupBytes = finalFile.length())
    } catch (t: Throwable) {
      runCatching { if (finalFile.exists()) finalFile.delete() }
      throw t
    } finally {
      runCatching { builtFile.delete() }
      BackupImageCompressor.cleanupTempFiles(context)
    }
  }

  private fun buildValidatedZipFile(
    context: Context,
    destZipFile: File,
    payload: BackupPayload,
    profile: BackupCompressionProfile,
    onProgress: (processed: Int, total: Int, currentFileName: String) -> Unit,
    isCancelled: () -> Boolean,
  ): BackupCompressionReport {
    val referencedAttachments = payload.workLogs.flatMap { it.attachmentPaths }.distinct()
    val attachmentFiles = AttachmentManager.listExistingAttachmentFiles(context, referencedAttachments)
    val existingNames = attachmentFiles.map { it.name }.toSet()
    val missingCount = referencedAttachments.count { it !in existingNames }

    val reportWithoutTotal = FileOutputStream(destZipFile).use { fos ->
      writeZipBackup(
        context = context,
        outputStream = fos,
        payload = payload,
        profile = profile,
        onProgress = onProgress,
        isCancelled = isCancelled,
      )
    }
    checkNotCancelled(isCancelled)
    validateBuiltZipArchive(destZipFile, existingNames)
    return reportWithoutTotal.copy(
      totalBackupBytes = destZipFile.length(),
      missingOnDiskCount = missingCount,
    )
  }

  internal fun writeZipBackup(
    context: Context,
    outputStream: OutputStream,
    payload: BackupPayload,
    profile: BackupCompressionProfile = BackupCompressionProfile.BALANCED,
    onProgress: (processed: Int, total: Int, currentFileName: String) -> Unit = { _, _, _ -> },
    isCancelled: () -> Boolean = { false },
  ): BackupCompressionReport {
    val json = serialize(payload)
    val referencedAttachments = payload.workLogs.flatMap { it.attachmentPaths }.distinct()
    val attachmentFiles = AttachmentManager.listExistingAttachmentFiles(context, referencedAttachments)
    val existingNames = attachmentFiles.map { it.name }.toSet()
    val missingOnDiskCount = referencedAttachments.count { it !in existingNames }
    val tempCompressDir = File(BackupImageCompressor.tempCompressRoot(context), UUID.randomUUID().toString())

    var originalImageBytes = 0L
    var finalImageBytes = 0L
    var optimizedCount = 0
    var retainedUnchangedCount = 0
    val unoptimizedNames = mutableListOf<String>()

    try {
      ZipOutputStream(outputStream).use { zos ->
        checkNotCancelled(isCancelled)
        zos.putNextEntry(ZipEntry("backup.json"))
        zos.write(json.toByteArray(Charsets.UTF_8))
        zos.closeEntry()

        val total = attachmentFiles.size
        attachmentFiles.forEachIndexed { index, file ->
          checkNotCancelled(isCancelled)
          onProgress(index, total, file.name)

          val outcome = BackupImageCompressor.processImageForBackup(
            sourceFile = file,
            tempDir = tempCompressDir,
            profile = profile,
          )
          checkNotCancelled(isCancelled)

          try {
            originalImageBytes += outcome.originalBytes
            finalImageBytes += outcome.finalBytes
            if (outcome.wasOptimized) {
              optimizedCount++
            } else {
              retainedUnchangedCount++
              if (outcome.couldNotOptimize) {
                unoptimizedNames.add(file.name)
              }
            }

            zos.putNextEntry(ZipEntry("attachments/${file.name}"))
            outcome.outputFile.inputStream().use { input ->
              val buffer = ByteArray(COPY_BUFFER_SIZE)
              while (true) {
                checkNotCancelled(isCancelled)
                val read = input.read(buffer)
                if (read < 0) break
                zos.write(buffer, 0, read)
              }
            }
            zos.closeEntry()
          } finally {
            if (outcome is CompressedImageOutcome.UseTempCompressed) {
              runCatching { outcome.tempFile.delete() }
            }
          }
        }
        onProgress(total, total, "")
      }
    } finally {
      runCatching { tempCompressDir.deleteRecursively() }
    }

    return BackupCompressionReport(
      profile = profile,
      originalImageBytes = originalImageBytes,
      finalImageBytes = finalImageBytes,
      totalBackupBytes = 0L,
      processedCount = attachmentFiles.size,
      optimizedCount = optimizedCount,
      retainedUnchangedCount = retainedUnchangedCount,
      unoptimizedNames = unoptimizedNames,
      missingOnDiskCount = missingOnDiskCount,
    )
  }

  private fun validateBuiltZipArchive(zipFile: File, expectedAttachments: Set<String>) {
    if (!zipFile.exists() || zipFile.length() <= 0L) {
      error("Generated ZIP backup file is missing or empty.")
    }
    var hasBackupJson = false
    val archivedAttachments = hashSetOf<String>()
    ZipInputStream(BufferedInputStream(FileInputStream(zipFile))).use { zis ->
      val buf = ByteArray(4096)
      while (true) {
        val entry = zis.nextEntry ?: break
        if (entry.isDirectory) {
          zis.closeEntry()
          continue
        }
        var size = 0L
        while (true) {
          val r = zis.read(buf)
          if (r < 0) break
          size += r
        }
        zis.closeEntry()
        if (entry.name == "backup.json") {
          if (size <= 0L) error("Generated ZIP contains an empty backup.json.")
          hasBackupJson = true
        } else if (entry.name.startsWith("attachments/")) {
          val attName = entry.name.removePrefix("attachments/")
          if (size <= 0L) error("Generated ZIP contains an empty attachment: $attName")
          archivedAttachments.add(attName)
        }
      }
    }
    if (!hasBackupJson) {
      error("Generated ZIP backup is missing backup.json.")
    }
    val missingInZip = expectedAttachments - archivedAttachments
    if (missingInZip.isNotEmpty()) {
      error("Generated ZIP backup is missing attachment(s): ${missingInZip.joinToString(", ")}")
    }
  }

  private fun checkNotCancelled(isCancelled: () -> Boolean) {
    if (isCancelled() || Thread.currentThread().isInterrupted) {
      throw CancellationException("Backup cancelled by user")
    }
  }

  fun parseFromUri(
    context: Context,
    uri: Uri,
    limits: BackupLimits = BackupLimits(),
  ): BackupPayload {
    val reportedSize = queryUriSizeBytes(context, uri)
    if (reportedSize != null && reportedSize > limits.maxBackupFileBytes) {
      error(
        "Backup file exceeds maximum allowed size (${formatMb(limits.maxBackupFileBytes)})."
      )
    }
    return context.contentResolver.openInputStream(uri)?.use { stream ->
      parseFromStream(context, stream, limits)
    } ?: error("Unable to read selected backup file.")
  }

  internal fun parseFromStream(
    context: Context,
    inputStream: InputStream,
    limits: BackupLimits = BackupLimits(),
  ): BackupPayload {
    val limitedStream = BoundedInputStream(
      delegate = BufferedInputStream(inputStream),
      maxBytes = limits.maxBackupFileBytes,
      limitErrorMessage = "Backup file exceeds maximum allowed size (${formatMb(limits.maxBackupFileBytes)}).",
    )
    val buffered = BufferedInputStream(limitedStream)
    buffered.mark(8)
    val header = ByteArray(4)
    val headerRead = readUpTo(buffered, header)
    buffered.reset()

    if (headerRead == 0) {
      error("Selected backup file is empty.")
    }

    val isZip = headerRead >= 2 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()
    return if (isZip) {
      parseZipStream(context, buffered, limits)
    } else {
      val jsonText = readBoundedUtf8(
        stream = buffered,
        maxBytes = limits.maxBackupJsonBytes,
        limitErrorMessage = "JSON backup exceeds maximum allowed size (${formatMb(limits.maxBackupJsonBytes)}).",
      )
      val parsed = parseJsonText(jsonText)
      val missingOnDevice = AttachmentManager.findMissingAttachmentNames(
        context = context,
        paths = parsed.workLogs.flatMap { it.attachmentPaths },
      )
      val warnings = parsed.validation.warnings.toMutableList()
      if (missingOnDevice.isNotEmpty()) {
        warnings.add(
          "${missingOnDevice.size} referenced photo attachment(s) are not bundled in a .json backup and were not found on this device."
        )
      }
      parsed.copy(
        validation = parsed.validation.copy(
          isZipArchive = false,
          missingAttachments = missingOnDevice,
          warnings = warnings.distinct().take(20),
        )
      )
    }
  }

  internal fun parseZipStream(
    context: Context,
    inputStream: InputStream,
    limits: BackupLimits = BackupLimits(),
  ): BackupPayload {
    val stagingRoot = stagingDir(context).apply {
      deleteRecursively()
      mkdirs()
    }
    val canonicalStaging = stagingRoot.canonicalFile
    var backupJsonText: String? = null
    val stagedFiles = linkedMapOf<String, File>()
    var entryCount = 0
    var totalUncompressedBytes = 0L

    try {
      ZipInputStream(inputStream).use { zis ->
        while (true) {
          val entry = zis.nextEntry ?: break
          entryCount++
          if (entryCount > limits.maxArchiveEntries) {
            error("ZIP backup exceeds maximum allowed entry count (${limits.maxArchiveEntries}).")
          }

          val rawName = entry.name.orEmpty()
          val normalized = rawName.replace('\\', '/')
          if (normalized.isBlank() || '\u0000' in normalized || ':' in normalized) {
            error("Invalid entry name in ZIP backup: '$rawName'")
          }
          if (normalized.startsWith("/")) {
            error("Unexpected absolute path in ZIP backup: '$normalized'")
          }
          val trimmedSegments = normalized.trimEnd('/').split('/')
          if (trimmedSegments.any { it.isEmpty() || it == "." || it == ".." }) {
            error("Unsafe path segment detected in ZIP backup: '$normalized'")
          }

          if (entry.isDirectory) {
            val dirNorm = normalized.trimEnd('/')
            if (dirNorm != "attachments") {
              error("Unexpected directory inside ZIP backup: '$normalized'")
            }
            zis.closeEntry()
            continue
          }

          when {
            normalized == "backup.json" -> {
              if (backupJsonText != null) {
                error("ZIP backup contains duplicate backup.json entries.")
              }
              val baos = ByteArrayOutputStream()
              val written = copyBounded(
                input = zis,
                output = baos,
                maxEntryBytes = limits.maxBackupJsonBytes,
                currentTotalBytes = totalUncompressedBytes,
                maxTotalBytes = limits.maxUncompressedArchiveBytes,
                entryLabel = "backup.json",
              )
              totalUncompressedBytes += written
              backupJsonText = baos.toString(Charsets.UTF_8.name())
            }
            normalized.startsWith("attachments/") -> {
              val relativeName = normalized.removePrefix("attachments/")
              if ('/' in relativeName) {
                error("Unexpected nested path inside attachments/: '$normalized'")
              }
              val safeFileName = AttachmentManager.sanitizeAttachmentFileName(relativeName)
                ?: error("Unsupported or unsafe attachment file in ZIP backup: '$relativeName'")
              if (stagedFiles.containsKey(safeFileName)) {
                error("Duplicate attachment filename in ZIP backup: '$safeFileName'")
              }
              val outFile = File(canonicalStaging, safeFileName).canonicalFile
              if (outFile.parentFile != canonicalStaging || outFile == canonicalStaging) {
                error("Attachment path escapes staging directory: '$safeFileName'")
              }
              val written = FileOutputStream(outFile).use { fos ->
                val bytes = copyBounded(
                  input = zis,
                  output = fos,
                  maxEntryBytes = limits.maxSingleAttachmentBytes,
                  currentTotalBytes = totalUncompressedBytes,
                  maxTotalBytes = limits.maxUncompressedArchiveBytes,
                  entryLabel = safeFileName,
                )
                fos.flush()
                bytes
              }
              if (written <= 0L) {
                error("Attachment '$safeFileName' in ZIP backup is empty.")
              }
              stagedFiles[safeFileName] = outFile
            }
            else -> {
              error("Unexpected file inside ZIP backup: '$normalized'")
            }
          }
          zis.closeEntry()
        }
      }

      if (entryCount == 0) {
        error("Selected ZIP backup archive is empty.")
      }
      val json = backupJsonText
        ?: error("ZIP backup is missing required backup.json data.")

      val parsed = parseJsonText(json)
      val referenced = parsed.workLogs.flatMap { it.attachmentPaths }.distinct()
      val missingInArchive = referenced.filter { it !in stagedFiles }
      val unreferencedInArchive = stagedFiles.keys.filter { it !in referenced }

      val combinedWarnings = parsed.validation.warnings.toMutableList()
      if (missingInArchive.isNotEmpty()) {
        combinedWarnings.add(
          "${missingInArchive.size} referenced photo attachment(s) missing from ZIP archive: ${missingInArchive.take(3).joinToString(", ")}"
        )
      }
      if (unreferencedInArchive.isNotEmpty()) {
        combinedWarnings.add(
          "${unreferencedInArchive.size} staged archive image(s) are not referenced by any log."
        )
      }

      return parsed.copy(
        stagedAttachments = stagedFiles,
        validation = parsed.validation.copy(
          isZipArchive = true,
          missingAttachments = missingInArchive,
          warnings = combinedWarnings.distinct().take(20),
        ),
      )
    } catch (t: Throwable) {
      stagingRoot.deleteRecursively()
      throw t
    }
  }

  fun parseJsonText(rawText: String): BackupPayload {
    val trimmed = rawText.trim()
    if (trimmed.isEmpty()) {
      error("Selected backup file is empty.")
    }
    if (!trimmed.startsWith("{")) {
      error("Selected file is not a valid Phifa Log JSON backup.")
    }

    val root = runCatching { JSONObject(trimmed) }.getOrNull()
      ?: error("Selected backup contains invalid or corrupted JSON.")

    val warnings = mutableListOf<String>()
    val skippedReasons = mutableListOf<String>()
    var skippedRecords = 0

    val version = if (root.has("schemaVersion")) {
      if (root.isNull("schemaVersion")) {
        error("Backup schemaVersion must not be null.")
      }
      val rawVersion = root.opt("schemaVersion")
      if (rawVersion !is Number) {
        error("Invalid backup schemaVersion: expected an integer.")
      }
      val asDouble = rawVersion.toDouble()
      val asInt = rawVersion.toInt()
      if (asDouble != asInt.toDouble()) {
        error("Invalid backup schemaVersion '$rawVersion': expected an integer.")
      }
      if (asInt < 1) {
        error("Invalid backup schema version: $asInt.")
      }
      if (asInt > CURRENT_SCHEMA_VERSION) {
        error(
          "Unsupported backup schema version $asInt (supported: 1..$CURRENT_SCHEMA_VERSION). Please update the app before restoring."
        )
      }
      asInt
    } else {
      val hasRecognizedKey = listOf(
        "app",
        "workLogs",
        "people",
        "departments",
        "roles",
        "templates",
        "settings",
      ).any { root.has(it) }
      if (!hasRecognizedKey) {
        error("Selected JSON file does not match the Phifa Log backup format.")
      }
      warnings.add("Missing schemaVersion header; interpreted using schema v1 compatibility.")
      1
    }

    val exportedAt = if (root.has("exportedAtEpochMs") && !root.isNull("exportedAtEpochMs")) {
      val num = (root.opt("exportedAtEpochMs") as? Number)?.toLong()
      if (num == null || num <= 0L) {
        warnings.add("Invalid exportedAtEpochMs timestamp; defaulted to current time.")
        System.currentTimeMillis()
      } else {
        num
      }
    } else {
      System.currentTimeMillis()
    }

    val logsArr = requireOptionalArray(root, "workLogs")
    val seenLogIds = HashSet<String>()
    val logs = buildList {
      for (i in 0 until logsArr.length()) {
        val obj = logsArr.optJSONObject(i)
        if (obj == null) {
          skippedRecords++
          skippedReasons.add("workLogs[$i]: entry is not a JSON object")
          continue
        }

        val raw = obj.optStringOrNull("rawText").orEmpty().trim()
        val summary = obj.optStringOrNull("summary").orEmpty().trim().ifEmpty { raw }
        if (summary.isEmpty()) {
          skippedRecords++
          skippedReasons.add("workLogs[$i]: missing summary and rawText")
          continue
        }

        val rawId = obj.optStringOrNull("id").orEmpty().trim()
        val id = if (rawId.isNotEmpty()) {
          if (!seenLogIds.add(rawId)) {
            skippedRecords++
            skippedReasons.add("workLogs[$i]: duplicate ID '$rawId'")
            continue
          }
          rawId
        } else {
          val generated = UUID.randomUUID().toString()
          seenLogIds.add(generated)
          warnings.add("workLogs[$i]: missing ID was assigned a new UUID.")
          generated
        }

        val rawDateKey = obj.optStringOrNull("dateKey").orEmpty().trim()
        val parsedDate = runCatching {
          require(rawDateKey.length == 10)
          LocalDate.parse(rawDateKey)
        }.getOrNull()
        if (parsedDate == null) {
          skippedRecords++
          skippedReasons.add("workLogs[$i]: invalid date '$rawDateKey' (expected YYYY-MM-DD)")
          continue
        }
        val validDateKey = parsedDate.format(DateTimeFormatter.ISO_LOCAL_DATE)

        val rawMonthKey = obj.optStringOrNull("monthKey").orEmpty().trim()
        val derivedMonth = validDateKey.substring(0, 7)
        val validMonthKey = if (rawMonthKey.isEmpty()) {
          derivedMonth
        } else {
          val validYm = runCatching { YearMonth.parse(rawMonthKey) }.getOrNull()
          if (validYm == null) {
            warnings.add("workLogs[$i]: invalid monthKey '$rawMonthKey', normalized to '$derivedMonth'.")
            derivedMonth
          } else {
            rawMonthKey
          }
        }

        val rawEffortMin = obj.optNonNegativeLong("effortMinutes")
        val rawEffortSec = if (obj.has("effortSeconds") && !obj.isNull("effortSeconds")) {
          val n = obj.opt("effortSeconds") as? Number
          if (n == null || n.toLong() < 0L) {
            warnings.add("workLogs[$i]: invalid effortSeconds normalized.")
          }
          n?.toLong()?.coerceIn(0L, 86400L)
        } else null
        val effectiveEffortSec = (rawEffortSec ?: ((rawEffortMin ?: 0L) * 60L)).coerceIn(0L, 86400L)

        val rawIssueType = obj.optStringOrNull("issueType")
        val resolvedIssueType = if (rawIssueType.isNullOrBlank()) {
          IssueType.ROUTINE
        } else {
          IssueType.entries.firstOrNull { it.name.equals(rawIssueType.trim(), ignoreCase = true) }
            ?: IssueType.ROUTINE.also {
              warnings.add("workLogs[$i]: unknown issueType '$rawIssueType' defaulted to ROUTINE.")
            }
        }

        val rawStatus = obj.optStringOrNull("status")
        val resolvedStatus = if (rawStatus.isNullOrBlank()) {
          WorkStatus.DONE
        } else {
          WorkStatus.entries.firstOrNull { it.name.equals(rawStatus.trim(), ignoreCase = true) }
            ?: WorkStatus.DONE.also {
              warnings.add("workLogs[$i]: unknown status '$rawStatus' defaulted to DONE.")
            }
        }

        val rawSource = obj.optStringOrNull("source")
        val resolvedSource = if (rawSource.isNullOrBlank()) {
          LogSource.IMPORT
        } else {
          LogSource.entries.firstOrNull { it.name.equals(rawSource.trim(), ignoreCase = true) }
            ?: LogSource.IMPORT
        }

        val triggerEpoch = if (obj.has("reminderTriggerAtEpochMs") && !obj.isNull("reminderTriggerAtEpochMs")) {
          (obj.opt("reminderTriggerAtEpochMs") as? Number)?.toLong()?.takeIf { it > 0L }
        } else null

        val rawAttachments = jsonArrayToList(obj.optJSONArray("attachmentPaths"))
        val safeAttachments = mutableListOf<String>()
        rawAttachments.forEach { path ->
          val clean = AttachmentManager.sanitizeAttachmentFileName(path)
          if (clean == null) {
            warnings.add("workLogs[$i]: ignored invalid attachment path '$path'.")
          } else {
            safeAttachments.add(clean)
          }
        }

        val createdAt = obj.optNonNegativeLong("createdAtEpochMs")?.takeIf { it > 0L } ?: exportedAt
        val updatedAt = obj.optNonNegativeLong("updatedAtEpochMs")?.takeIf { it > 0L } ?: createdAt

        add(
          WorkLog(
            id = id,
            rawText = raw.ifEmpty { summary },
            summary = summary,
            dateKey = validDateKey,
            monthKey = validMonthKey,
            department = obj.optStringOrNull("department")?.trim()?.ifEmpty { "GENERAL" } ?: "GENERAL",
            issueType = resolvedIssueType.name,
            peopleTags = jsonArrayToList(obj.optJSONArray("peopleTags")),
            customTags = jsonArrayToList(obj.optJSONArray("customTags")),
            status = resolvedStatus.name,
            effortMinutes = effectiveEffortSec / 60L,
            effortSeconds = effectiveEffortSec,
            reminderRequested = obj.optBoolean("reminderRequested", false),
            reminderText = obj.optStringOrNull("reminderText")?.trim()?.takeIf { it.isNotEmpty() },
            reminderAddedToCalendar = obj.optBoolean("reminderAddedToCalendar", false),
            reminderTriggerAtEpochMs = triggerEpoch,
            attachmentPaths = safeAttachments.distinct().take(6),
            source = resolvedSource.name,
            createdAtEpochMs = createdAt,
            updatedAtEpochMs = updatedAt,
          )
        )
      }
    }

    val peopleArr = requireOptionalArray(root, "people")
    val seenPeopleIds = HashSet<String>()
    val people = buildList {
      for (i in 0 until peopleArr.length()) {
        val obj = peopleArr.optJSONObject(i)
        if (obj == null) {
          skippedRecords++
          skippedReasons.add("people[$i]: entry is not a JSON object")
          continue
        }
        val name = obj.optStringOrNull("name").orEmpty().trim()
        if (name.isEmpty()) {
          skippedRecords++
          skippedReasons.add("people[$i]: missing person name")
          continue
        }
        val rawId = obj.optStringOrNull("id").orEmpty().trim()
        val id = if (rawId.isNotEmpty()) {
          if (!seenPeopleIds.add(rawId)) {
            skippedRecords++
            skippedReasons.add("people[$i]: duplicate ID '$rawId'")
            continue
          }
          rawId
        } else {
          UUID.randomUUID().toString().also { seenPeopleIds.add(it) }
        }
        val roles = jsonArrayToList(obj.optJSONArray("roles"))
          .ifEmpty { listOfNotNull(obj.optStringOrNull("role")?.trim()?.takeIf { it.isNotEmpty() }) }
          .ifEmpty { listOf("Staff") }
        val createdAt = obj.optNonNegativeLong("createdAtEpochMs")?.takeIf { it > 0L } ?: exportedAt
        val updatedAt = obj.optNonNegativeLong("updatedAtEpochMs")?.takeIf { it > 0L } ?: createdAt
        add(
          Colleague(
            id = id,
            name = name,
            mentionKey = obj.optStringOrNull("mentionKey").orEmpty().trim().ifEmpty { name.uppercase() },
            role = roles.joinToString(", "),
            roles = roles,
            department = obj.optStringOrNull("department")?.trim()?.ifEmpty { "GENERAL" } ?: "GENERAL",
            notes = obj.optStringOrNull("notes")?.trim()?.takeIf { it.isNotEmpty() },
            createdAtEpochMs = createdAt,
            updatedAtEpochMs = updatedAt,
          )
        )
      }
    }

    val deptsArr = requireOptionalArray(root, "departments")
    val seenDeptIds = HashSet<String>()
    val departments = buildList {
      for (i in 0 until deptsArr.length()) {
        val obj = deptsArr.optJSONObject(i)
        if (obj == null) {
          skippedRecords++
          skippedReasons.add("departments[$i]: entry is not a JSON object")
          continue
        }
        val name = obj.optStringOrNull("name").orEmpty().trim()
        if (name.isEmpty()) {
          skippedRecords++
          skippedReasons.add("departments[$i]: missing department name")
          continue
        }
        val rawId = obj.optStringOrNull("id").orEmpty().trim()
        val id = if (rawId.isNotEmpty()) {
          if (!seenDeptIds.add(rawId)) {
            skippedRecords++
            skippedReasons.add("departments[$i]: duplicate ID '$rawId'")
            continue
          }
          rawId
        } else {
          UUID.randomUUID().toString().also { seenDeptIds.add(it) }
        }
        val createdAt = obj.optNonNegativeLong("createdAtEpochMs")?.takeIf { it > 0L } ?: exportedAt
        val updatedAt = obj.optNonNegativeLong("updatedAtEpochMs")?.takeIf { it > 0L } ?: createdAt
        add(
          DepartmentItem(
            id = id,
            name = name.uppercase(),
            description = obj.optStringOrNull("description")?.trim()?.takeIf { it.isNotEmpty() },
            createdAtEpochMs = createdAt,
            updatedAtEpochMs = updatedAt,
          )
        )
      }
    }

    val rolesArr = requireOptionalArray(root, "roles")
    val seenRoleIds = HashSet<String>()
    val roles = buildList {
      for (i in 0 until rolesArr.length()) {
        val obj = rolesArr.optJSONObject(i)
        if (obj == null) {
          skippedRecords++
          skippedReasons.add("roles[$i]: entry is not a JSON object")
          continue
        }
        val name = obj.optStringOrNull("name").orEmpty().trim()
        if (name.isEmpty()) {
          skippedRecords++
          skippedReasons.add("roles[$i]: missing role name")
          continue
        }
        val rawId = obj.optStringOrNull("id").orEmpty().trim()
        val id = if (rawId.isNotEmpty()) {
          if (!seenRoleIds.add(rawId)) {
            skippedRecords++
            skippedReasons.add("roles[$i]: duplicate ID '$rawId'")
            continue
          }
          rawId
        } else {
          UUID.randomUUID().toString().also { seenRoleIds.add(it) }
        }
        val createdAt = obj.optNonNegativeLong("createdAtEpochMs")?.takeIf { it > 0L } ?: exportedAt
        val updatedAt = obj.optNonNegativeLong("updatedAtEpochMs")?.takeIf { it > 0L } ?: createdAt
        add(
          RoleItem(
            id = id,
            name = name,
            description = obj.optStringOrNull("description")?.trim()?.takeIf { it.isNotEmpty() },
            createdAtEpochMs = createdAt,
            updatedAtEpochMs = updatedAt,
          )
        )
      }
    }

    val templatesArr = requireOptionalArray(root, "templates")
    val seenTplIds = HashSet<String>()
    val templates = buildList {
      for (i in 0 until templatesArr.length()) {
        val obj = templatesArr.optJSONObject(i)
        if (obj == null) {
          skippedRecords++
          skippedReasons.add("templates[$i]: entry is not a JSON object")
          continue
        }
        val title = obj.optStringOrNull("title").orEmpty().trim()
        val promptText = obj.optStringOrNull("promptText").orEmpty().trim()
        if (title.isEmpty() || promptText.isEmpty()) {
          skippedRecords++
          skippedReasons.add("templates[$i]: missing title or promptText")
          continue
        }
        val rawId = obj.optStringOrNull("id").orEmpty().trim()
        val id = if (rawId.isNotEmpty()) {
          if (!seenTplIds.add(rawId)) {
            skippedRecords++
            skippedReasons.add("templates[$i]: duplicate ID '$rawId'")
            continue
          }
          rawId
        } else {
          UUID.randomUUID().toString().also { seenTplIds.add(it) }
        }
        val createdAt = obj.optNonNegativeLong("createdAtEpochMs")?.takeIf { it > 0L } ?: exportedAt
        val updatedAt = obj.optNonNegativeLong("updatedAtEpochMs")?.takeIf { it > 0L } ?: createdAt
        add(
          QuickTemplate(
            id = id,
            title = title,
            promptText = promptText,
            defaultEffortSeconds = (obj.optNonNegativeLong("defaultEffortSeconds") ?: 0L).coerceIn(0L, 86400L),
            createdAtEpochMs = createdAt,
            updatedAtEpochMs = updatedAt,
          )
        )
      }
    }

    val settingsObj = if (root.has("settings") && !root.isNull("settings")) {
      root.optJSONObject("settings") ?: error("Invalid 'settings' section: expected a JSON object.")
    } else null

    val parsedSettings = settingsObj?.let { obj ->
      BackupSettingsPayload(
        languageCode = obj.optStringOrNull("languageCode")?.trim()?.takeIf { it.isNotEmpty() },
        savedFolderUri = obj.optStringOrNull("savedFolderUri")?.trim()?.takeIf { it.isNotEmpty() },
        savedFolderLabel = obj.optStringOrNull("savedFolderLabel")?.trim()?.takeIf { it.isNotEmpty() },
        githubUsername = obj.optStringOrNull("githubUsername")?.trim()?.takeIf { it.isNotEmpty() },
        backupCompressionProfile = obj.optStringOrNull("backupCompressionProfile")?.trim()?.takeIf { it.isNotEmpty() },
      )
    }

    return BackupPayload(
      schemaVersion = version,
      exportedAtEpochMs = exportedAt,
      workLogs = logs,
      people = people,
      departments = departments,
      roles = roles,
      templates = templates,
      settings = parsedSettings,
      validation = BackupValidationSummary(
        isZipArchive = false,
        skippedRecords = skippedRecords,
        skippedReasons = skippedReasons.take(20),
        missingAttachments = emptyList(),
        warnings = warnings.distinct().take(20),
      ),
    )
  }

  internal fun serialize(payload: BackupPayload): String {
    val root = JSONObject().apply {
      put("app", "PhifaLog")
      put("schemaVersion", CURRENT_SCHEMA_VERSION)
      put("exportedAtEpochMs", payload.exportedAtEpochMs)
      if (payload.settings != null) {
        put(
          "settings",
          JSONObject().apply {
            put("languageCode", payload.settings.languageCode ?: JSONObject.NULL)
            put("savedFolderUri", payload.settings.savedFolderUri ?: JSONObject.NULL)
            put("savedFolderLabel", payload.settings.savedFolderLabel ?: JSONObject.NULL)
            put("githubUsername", payload.settings.githubUsername ?: JSONObject.NULL)
            put("backupCompressionProfile", payload.settings.backupCompressionProfile ?: JSONObject.NULL)
          },
        )
      }
      put(
        "workLogs",
        JSONArray().apply {
          payload.workLogs.forEach { log ->
            put(
              JSONObject().apply {
                put("id", log.id)
                put("rawText", log.rawText)
                put("summary", log.summary)
                put("dateKey", log.dateKey)
                put("monthKey", log.monthKey)
                put("department", log.department)
                put("issueType", log.issueType)
                put("peopleTags", JSONArray(log.peopleTags))
                put("customTags", JSONArray(log.customTags))
                put("status", log.status)
                put("effortMinutes", log.effortMinutes)
                put("effortSeconds", log.effectiveEffortSeconds)
                put("reminderRequested", log.reminderRequested)
                put("reminderText", log.reminderText ?: JSONObject.NULL)
                put("reminderAddedToCalendar", log.reminderAddedToCalendar)
                put("reminderTriggerAtEpochMs", log.reminderTriggerAtEpochMs ?: JSONObject.NULL)
                put("attachmentPaths", JSONArray(log.attachmentPaths))
                put("source", log.source)
                put("createdAtEpochMs", log.createdAtEpochMs)
                put("updatedAtEpochMs", log.updatedAtEpochMs)
              }
            )
          }
        },
      )
      put(
        "templates",
        JSONArray().apply {
          payload.templates.forEach { tpl ->
            put(
              JSONObject().apply {
                put("id", tpl.id)
                put("title", tpl.title)
                put("promptText", tpl.promptText)
                put("defaultEffortSeconds", tpl.defaultEffortSeconds)
                put("createdAtEpochMs", tpl.createdAtEpochMs)
                put("updatedAtEpochMs", tpl.updatedAtEpochMs)
              }
            )
          }
        },
      )
      put(
        "people",
        JSONArray().apply {
          payload.people.forEach { person ->
            put(
              JSONObject().apply {
                put("id", person.id)
                put("name", person.name)
                put("mentionKey", person.mentionKey)
                put("role", person.role)
                put("roles", JSONArray(person.effectiveRoles))
                put("department", person.department)
                put("notes", person.notes ?: JSONObject.NULL)
                put("createdAtEpochMs", person.createdAtEpochMs)
                put("updatedAtEpochMs", person.updatedAtEpochMs)
              }
            )
          }
        },
      )
      put(
        "departments",
        JSONArray().apply {
          payload.departments.forEach { dept ->
            put(
              JSONObject().apply {
                put("id", dept.id)
                put("name", dept.name)
                put("description", dept.description ?: JSONObject.NULL)
                put("createdAtEpochMs", dept.createdAtEpochMs)
                put("updatedAtEpochMs", dept.updatedAtEpochMs)
              }
            )
          }
        },
      )
      put(
        "roles",
        JSONArray().apply {
          payload.roles.forEach { role ->
            put(
              JSONObject().apply {
                put("id", role.id)
                put("name", role.name)
                put("description", role.description ?: JSONObject.NULL)
                put("createdAtEpochMs", role.createdAtEpochMs)
                put("updatedAtEpochMs", role.updatedAtEpochMs)
              }
            )
          }
        },
      )
    }
    return root.toString(2)
  }

  private fun requireOptionalArray(root: JSONObject, key: String): JSONArray {
    if (!root.has(key) || root.isNull(key)) return JSONArray()
    return root.optJSONArray(key) ?: error("Invalid '$key' section: expected a JSON array.")
  }

  private fun JSONObject.optStringOrNull(key: String): String? {
    if (!has(key) || isNull(key)) return null
    return optString(key)
  }

  private fun JSONObject.optNonNegativeLong(key: String): Long? {
    if (!has(key) || isNull(key)) return null
    val num = opt(key) as? Number ?: return null
    return num.toLong().coerceAtLeast(0L)
  }

  private fun jsonArrayToList(arr: JSONArray?): List<String> {
    if (arr == null) return emptyList()
    return buildList {
      for (i in 0 until arr.length()) {
        if (arr.isNull(i)) continue
        val value = arr.optString(i).trim()
        if (value.isNotEmpty()) add(value)
      }
    }
  }

  private fun queryUriSizeBytes(context: Context, uri: Uri): Long? {
    return runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
        ?.use { cursor ->
          if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (idx >= 0 && !cursor.isNull(idx)) {
              return@use cursor.getLong(idx).takeIf { it >= 0L }
            }
          }
          null
        }
    }.getOrNull()
  }

  private fun readUpTo(stream: InputStream, target: ByteArray): Int {
    var total = 0
    while (total < target.size) {
      val r = stream.read(target, total, target.size - total)
      if (r < 0) break
      total += r
    }
    return total
  }

  private fun readBoundedUtf8(stream: InputStream, maxBytes: Long, limitErrorMessage: String): String {
    val baos = ByteArrayOutputStream()
    val buffer = ByteArray(COPY_BUFFER_SIZE)
    var total = 0L
    while (true) {
      val read = stream.read(buffer)
      if (read < 0) break
      total += read
      if (total > maxBytes) {
        error(limitErrorMessage)
      }
      baos.write(buffer, 0, read)
    }
    return baos.toString(Charsets.UTF_8.name())
  }

  private fun copyBounded(
    input: InputStream,
    output: OutputStream,
    maxEntryBytes: Long,
    currentTotalBytes: Long,
    maxTotalBytes: Long,
    entryLabel: String,
  ): Long {
    val buffer = ByteArray(COPY_BUFFER_SIZE)
    var entryTotal = 0L
    while (true) {
      val read = input.read(buffer)
      if (read < 0) break
      entryTotal += read
      if (entryTotal > maxEntryBytes) {
        error("Entry '$entryLabel' exceeds maximum allowed uncompressed size (${formatMb(maxEntryBytes)}).")
      }
      if (currentTotalBytes + entryTotal > maxTotalBytes) {
        error("Uncompressed ZIP archive exceeds maximum allowed size (${formatMb(maxTotalBytes)}).")
      }
      output.write(buffer, 0, read)
    }
    return entryTotal
  }

  private fun formatMb(bytes: Long): String {
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return if (mb >= 1.0) "${mb.toInt()} MB" else "${bytes / 1024L} KB"
  }

  private class BoundedInputStream(
    delegate: InputStream,
    private val maxBytes: Long,
    private val limitErrorMessage: String,
  ) : FilterInputStream(delegate) {
    private var bytesRead = 0L
    private var markedBytesRead = 0L

    override fun read(): Int {
      val b = super.read()
      if (b >= 0) advance(1L)
      return b
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
      val count = super.read(b, off, len)
      if (count > 0) advance(count.toLong())
      return count
    }

    override fun mark(readlimit: Int) {
      super.mark(readlimit)
      markedBytesRead = bytesRead
    }

    override fun reset() {
      super.reset()
      bytesRead = markedBytesRead
    }

    private fun advance(delta: Long) {
      bytesRead += delta
      if (bytesRead > maxBytes) {
        throw IOException(limitErrorMessage)
      }
    }
  }
}

object SaveLocationHelper {

  fun takeFolderPermissionAndLabel(context: Context, treeUri: Uri): String {
    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    runCatching {
      context.contentResolver.takePersistableUriPermission(treeUri, flags)
    }
    return readableFolderLabel(treeUri)
  }

  fun readableFolderLabel(treeUri: Uri): String {
    return runCatching {
      val docId = DocumentsContract.getTreeDocumentId(treeUri)
      val clean = docId.substringAfter(':', docId).trim('/')
      if (clean.isEmpty()) "Internal Storage" else clean
    }.getOrElse {
      treeUri.lastPathSegment?.substringAfter(':', it.toString()) ?: "Custom Folder"
    }
  }

  fun createDocumentInTree(
    context: Context,
    treeUriString: String,
    mimeType: String,
    fileName: String,
  ): Uri? {
    return runCatching {
      val treeUri = Uri.parse(treeUriString)
      val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(
        treeUri,
        DocumentsContract.getTreeDocumentId(treeUri),
      )
      DocumentsContract.createDocument(context.contentResolver, parentDocUri, mimeType, fileName)
    }.getOrNull()
  }

  fun resolveDisplayName(context: Context, uri: Uri, fallback: String): String {
    return runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
          if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) return@use cursor.getString(idx)
          }
          null
        } ?: fallback
    }.getOrDefault(fallback)
  }
}
