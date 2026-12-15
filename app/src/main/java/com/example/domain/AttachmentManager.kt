package com.example.domain

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import java.util.UUID

data class AttachmentBatchImportResult(
  val importedFileNames: List<String>,
  val attemptedCount: Int,
  val failedCount: Int,
  val skippedOverLimitCount: Int,
)

object AttachmentManager {
  private const val TAG = "AttachmentManager"
  private const val ATTACHMENTS_DIR = "attachments"
  private const val CAMERA_TEMP_DIR = "camera_temp"
  const val MAX_ATTACHMENTS_PER_LOG = 6
  const val MAX_MULTI_PICK_COUNT = 3
  private const val MAX_EDGE_PX = 1280
  private const val JPEG_QUALITY = 80
  private const val MAX_FILENAME_LENGTH = 120
  private const val BUFFER_SIZE = 16 * 1024

  val ALLOWED_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")
  private val SAFE_FILENAME_REGEX = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,115}$")

  fun attachmentsDir(context: Context): File {
    return File(context.filesDir, ATTACHMENTS_DIR).apply { mkdirs() }
  }

  /**
   * Validates and normalizes an attachment filename. Returns null if the name is empty,
   * contains directory traversal / path separators, or uses a disallowed extension.
   */
  fun sanitizeAttachmentFileName(rawName: String?): String? {
    if (rawName.isNullOrBlank()) return null
    val trimmed = rawName.trim()
    if ('/' in trimmed || '\\' in trimmed || '\u0000' in trimmed || ".." in trimmed) {
      return null
    }
    if (trimmed.length > MAX_FILENAME_LENGTH || !SAFE_FILENAME_REGEX.matches(trimmed)) {
      return null
    }
    val ext = trimmed.substringAfterLast('.', "").lowercase(Locale.ROOT)
    if (ext !in ALLOWED_EXTENSIONS) {
      return null
    }
    return trimmed
  }

  fun isSafeAttachmentFileName(rawName: String?): Boolean = sanitizeAttachmentFileName(rawName) != null

  /**
   * Resolves an attachment filename safely inside [attachmentsDir], verifying canonical
   * path containment. Returns null if [fileName] is unsafe or escapes the directory.
   */
  fun resolveSafeFile(context: Context, fileName: String): File? {
    val clean = sanitizeAttachmentFileName(fileName) ?: return null
    val baseDir = runCatching { attachmentsDir(context).canonicalFile }.getOrNull() ?: return null
    val candidate = runCatching { File(baseDir, clean).canonicalFile }.getOrNull() ?: return null
    if (candidate.parentFile != baseDir || candidate == baseDir) {
      return null
    }
    return candidate
  }

  /**
   * Preserved helper for callers expecting a File; unsafe names map to a non-existent
   * sentinel inside [attachmentsDir] rather than allowing path escape.
   */
  fun resolveFile(context: Context, fileName: String): File {
    return resolveSafeFile(context, fileName)
      ?: File(attachmentsDir(context), "_invalid_${UUID.randomUUID()}")
  }

  fun isAttachmentReadable(context: Context, fileName: String): Boolean {
    val file = resolveSafeFile(context, fileName) ?: return false
    return file.exists() && file.isFile && file.length() > 0L && file.canRead()
  }

  fun sanitizeAttachmentList(paths: List<String>): List<String> {
    return paths
      .mapNotNull { sanitizeAttachmentFileName(it) }
      .distinct()
      .take(MAX_ATTACHMENTS_PER_LOG)
  }

  fun cameraTempDir(context: Context): File {
    return File(context.cacheDir, CAMERA_TEMP_DIR).apply { mkdirs() }
  }

  fun createCameraTempFile(context: Context): File {
    val name = "cam_${UUID.randomUUID().toString().replace("-", "").take(12)}.jpg"
    return File(cameraTempDir(context), name)
  }

  fun createCameraCaptureUri(context: Context, tempFile: File): Uri {
    return FileProvider.getUriForFile(
      context,
      "${context.packageName}.fileprovider",
      tempFile,
    )
  }

  /**
   * Imports a captured camera temp file through [compressAndSaveUri] and always deletes [tempFile].
   */
  fun compressAndSaveCameraFile(context: Context, tempFile: File?): String? {
    if (tempFile == null) return null
    return try {
      if (!tempFile.exists() || !tempFile.isFile || tempFile.length() <= 0L) {
        null
      } else {
        compressAndSaveUri(context, Uri.fromFile(tempFile))
      }
    } finally {
      runCatching { if (tempFile.exists()) tempFile.delete() }
    }
  }

  /**
   * Processes selected URIs sequentially one-by-one to prevent memory spikes, continuing
   * past individual failed/corrupt images while strictly enforcing [remainingCapacity].
   */
  fun compressAndSaveUrisSequentially(
    context: Context,
    uris: List<Uri>,
    remainingCapacity: Int,
    onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> },
  ): AttachmentBatchImportResult {
    val safeCapacity = remainingCapacity.coerceIn(0, MAX_ATTACHMENTS_PER_LOG)
    if (uris.isEmpty() || safeCapacity == 0) {
      return AttachmentBatchImportResult(
        importedFileNames = emptyList(),
        attemptedCount = 0,
        failedCount = 0,
        skippedOverLimitCount = uris.size,
      )
    }

    val toProcess = uris.take(safeCapacity)
    val skipped = (uris.size - toProcess.size).coerceAtLeast(0)
    val total = toProcess.size
    val imported = mutableListOf<String>()
    var failed = 0

    toProcess.forEachIndexed { index, uri ->
      onProgress(index, total)
      val savedName = compressAndSaveUri(context, uri)
      if (!savedName.isNullOrBlank()) {
        imported.add(savedName)
      } else {
        failed++
      }
    }
    onProgress(total, total)

    return AttachmentBatchImportResult(
      importedFileNames = imported,
      attemptedCount = total,
      failedCount = failed,
      skippedOverLimitCount = skipped,
    )
  }

  fun compressAndSaveUri(context: Context, uri: Uri): String? {
    val decoded = decodeUriScaled(context, uri, MAX_EDGE_PX) ?: return null
    var scaled: Bitmap? = null
    return try {
      scaled = scaleDownIfNeeded(decoded, MAX_EDGE_PX)
      val fileName = "att_${UUID.randomUUID().toString().replace("-", "").take(12)}.jpg"
      val outFile = resolveSafeFile(context, fileName)
        ?: throw IOException("Failed to resolve destination attachment path")
      val tempFile = File(attachmentsDir(context), ".tmp_${UUID.randomUUID()}.part")
      try {
        FileOutputStream(tempFile).use { fos ->
          if (!scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, fos)) {
            throw IOException("Bitmap compression failed")
          }
          fos.flush()
          runCatching { fos.fd.sync() }
        }
        if (tempFile.length() <= 0L) {
          throw IOException("Compressed image was empty")
        }
        if (!tempFile.renameTo(outFile)) {
          tempFile.copyTo(outFile, overwrite = true)
          tempFile.delete()
        }
        fileName
      } catch (t: Throwable) {
        tempFile.delete()
        throw t
      }
    } catch (e: Exception) {
      Log.e(TAG, "Failed to save compressed attachment", e)
      null
    } finally {
      if (scaled != null && scaled !== decoded) scaled.recycle()
      decoded.recycle()
    }
  }

  private fun decodeUriScaled(context: Context, uri: Uri, maxEdgePx: Int): Bitmap? {
    val imageDecoderResult = runCatching {
      val source = ImageDecoder.createSource(context.contentResolver, uri)
      ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val w = info.size.width
        val h = info.size.height
        val longest = maxOf(w, h)
        if (longest > maxEdgePx && w > 0 && h > 0) {
          val ratio = maxEdgePx.toFloat() / longest.toFloat()
          decoder.setTargetSize(
            (w * ratio).toInt().coerceAtLeast(1),
            (h * ratio).toInt().coerceAtLeast(1),
          )
        }
      }
    }.getOrNull()
    if (imageDecoderResult != null) return imageDecoderResult

    return runCatching {
      val orientation = context.contentResolver.openInputStream(uri)?.use { stream ->
        runCatching {
          ExifInterface(stream)
            .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
      } ?: ExifInterface.ORIENTATION_NORMAL

      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, bounds)
      }
      if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

      var sampleSize = 1
      val longest = maxOf(bounds.outWidth, bounds.outHeight)
      while ((longest / sampleSize) > maxEdgePx * 2) {
        sampleSize *= 2
      }
      val decodeOpts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
      }
      val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, decodeOpts)
      } ?: return null
      val rotated = applyExifRotation(rawBitmap, orientation)
      if (rotated !== rawBitmap) rawBitmap.recycle()
      rotated
    }.getOrNull()
  }

  fun decodeScaledBitmap(file: File, maxEdgePx: Int = 600): Bitmap? {
    if (!file.exists() || !file.isFile || file.length() <= 0L) return null
    val imageDecoderResult = runCatching {
      val source = ImageDecoder.createSource(file)
      ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val w = info.size.width
        val h = info.size.height
        val longest = maxOf(w, h)
        if (longest > maxEdgePx && w > 0 && h > 0) {
          val ratio = maxEdgePx.toFloat() / longest.toFloat()
          decoder.setTargetSize(
            (w * ratio).toInt().coerceAtLeast(1),
            (h * ratio).toInt().coerceAtLeast(1),
          )
        }
      }
    }.getOrNull()
    if (imageDecoderResult != null) return imageDecoderResult

    return runCatching {
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeFile(file.absolutePath, bounds)
      if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
      var sample = 1
      val longest = maxOf(bounds.outWidth, bounds.outHeight)
      while ((longest / sample) > maxEdgePx * 2) {
        sample *= 2
      }
      val opts = BitmapFactory.Options().apply { inSampleSize = sample }
      BitmapFactory.decodeFile(file.absolutePath, opts)
    }.getOrNull()
  }

  fun listExistingAttachmentFiles(context: Context, paths: List<String>): List<File> {
    return paths
      .mapNotNull { resolveSafeFile(context, it) }
      .filter { it.exists() && it.isFile && it.length() > 0L && it.canRead() }
  }

  fun findMissingAttachmentNames(context: Context, paths: List<String>): List<String> {
    return paths.distinct().filter { name ->
      !isAttachmentReadable(context, name)
    }
  }

  /**
   * Generates a unique target filename inside [attachmentsDir] if [desiredFileName] already exists.
   */
  fun resolveUniqueTargetFileName(
    context: Context,
    desiredFileName: String,
    reservedNames: Set<String> = emptySet(),
  ): String? {
    val clean = sanitizeAttachmentFileName(desiredFileName) ?: return null
    val dotIdx = clean.lastIndexOf('.')
    val stem = if (dotIdx > 0) clean.substring(0, dotIdx) else clean
    val ext = if (dotIdx > 0) clean.substring(dotIdx) else ".jpg"

    if (clean !in reservedNames && resolveSafeFile(context, clean)?.exists() != true) {
      return clean
    }

    var suffix = 1
    while (suffix <= 9999) {
      val candidateStem = stem.take(MAX_FILENAME_LENGTH - ext.length - 8)
      val candidate = "${candidateStem}_$suffix$ext"
      if (candidate !in reservedNames && resolveSafeFile(context, candidate)?.exists() != true) {
        return candidate
      }
      suffix++
    }
    val fallback = "att_${UUID.randomUUID().toString().replace("-", "").take(12)}$ext"
    return sanitizeAttachmentFileName(fallback)
  }

  fun copyFileIntoAttachments(
    context: Context,
    sourceFile: File,
    targetFileName: String,
    avoidOverwriteCollision: Boolean = false,
  ): String? {
    if (!sourceFile.exists() || !sourceFile.isFile || sourceFile.length() <= 0L || !sourceFile.canRead()) {
      return null
    }
    val effectiveName = if (avoidOverwriteCollision) {
      resolveUniqueTargetFileName(context, targetFileName) ?: return null
    } else {
      sanitizeAttachmentFileName(targetFileName) ?: return null
    }
    val dest = resolveSafeFile(context, effectiveName) ?: return null
    val tempFile = File(attachmentsDir(context), ".tmp_${UUID.randomUUID()}.part")
    return try {
      sourceFile.inputStream().use { input ->
        FileOutputStream(tempFile).use { output ->
          val buffer = ByteArray(BUFFER_SIZE)
          var total = 0L
          while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            output.write(buffer, 0, read)
            total += read
          }
          if (total <= 0L) throw IOException("Source attachment is empty")
          output.flush()
          runCatching { output.fd.sync() }
        }
      }
      if (dest.exists() && !dest.delete()) {
        throw IOException("Could not replace existing attachment ${dest.name}")
      }
      if (!tempFile.renameTo(dest)) {
        tempFile.copyTo(dest, overwrite = true)
        tempFile.delete()
      }
      dest.name
    } catch (e: Exception) {
      tempFile.delete()
      Log.e(TAG, "Failed to copy attachment into internal storage", e)
      null
    }
  }

  class PromotionSession(
    val renamedMapping: Map<String, String>,
    private val rollbackDir: File,
    private val newlyCreatedFiles: List<File>,
    private val backedUpOriginals: List<Pair<File, File>>,
  ) {
    fun commit() {
      runCatching { rollbackDir.deleteRecursively() }
    }

    fun rollback() {
      newlyCreatedFiles.forEach { created ->
        runCatching { if (created.exists()) created.delete() }
      }
      backedUpOriginals.forEach { (backupFile, originalDest) ->
        runCatching {
          if (backupFile.exists()) {
            originalDest.parentFile?.mkdirs()
            backupFile.copyTo(originalDest, overwrite = true)
          }
        }
      }
      runCatching { rollbackDir.deleteRecursively() }
    }
  }

  /**
   * Verifies staged attachments are readable and copies them into permanent storage while
   * keeping rollback backups of any overwritten files until [PromotionSession.commit] is called.
   * Throws [IOException] (and automatically rolls back partial copies) on any failure.
   */
  fun promoteStagedAttachments(
    context: Context,
    stagedAttachments: Map<String, File>,
    avoidOverwriteCollision: Boolean,
  ): PromotionSession {
    val baseDir = attachmentsDir(context)
    val rollbackDir = File(context.cacheDir, "restore_rollback_${UUID.randomUUID()}").apply { mkdirs() }
    val renamedMapping = mutableMapOf<String, String>()
    val newlyCreated = mutableListOf<File>()
    val backedUpOriginals = mutableListOf<Pair<File, File>>()
    val reserved = mutableSetOf<String>()

    try {
      for ((rawName, stagedFile) in stagedAttachments) {
        val safeOriginal = sanitizeAttachmentFileName(rawName)
          ?: throw IOException("Unsafe attachment filename in backup: $rawName")
        if (!stagedFile.exists() || !stagedFile.isFile || stagedFile.length() <= 0L || !stagedFile.canRead()) {
          throw IOException("Required staged attachment is missing or unreadable: $safeOriginal")
        }

        val targetName = if (avoidOverwriteCollision) {
          resolveUniqueTargetFileName(context, safeOriginal, reserved)
            ?: throw IOException("Unable to allocate safe filename for $safeOriginal")
        } else {
          safeOriginal
        }
        reserved.add(targetName)
        if (targetName != safeOriginal) {
          renamedMapping[safeOriginal] = targetName
        }

        val dest = resolveSafeFile(context, targetName)
          ?: throw IOException("Resolved path escapes attachment directory: $targetName")

        val existedBefore = dest.exists()
        if (existedBefore) {
          val backupFile = File(rollbackDir, "${UUID.randomUUID()}_${dest.name}")
          dest.copyTo(backupFile, overwrite = true)
          backedUpOriginals.add(backupFile to dest)
        }

        val tempFile = File(baseDir, ".tmp_${UUID.randomUUID()}.part")
        try {
          stagedFile.inputStream().use { input ->
            FileOutputStream(tempFile).use { output ->
              val buffer = ByteArray(BUFFER_SIZE)
              var copied = 0L
              while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                output.write(buffer, 0, read)
                copied += read
              }
              if (copied <= 0L) throw IOException("Staged attachment was empty: $safeOriginal")
              output.flush()
              runCatching { output.fd.sync() }
            }
          }
          if (dest.exists() && !dest.delete()) {
            throw IOException("Failed to replace destination attachment: ${dest.name}")
          }
          if (!tempFile.renameTo(dest)) {
            tempFile.copyTo(dest, overwrite = true)
            tempFile.delete()
          }
          if (!dest.exists() || dest.length() <= 0L) {
            throw IOException("Attachment verification failed after copy: ${dest.name}")
          }
          if (!existedBefore) {
            newlyCreated.add(dest)
          }
        } catch (t: Throwable) {
          tempFile.delete()
          throw t
        }
      }

      return PromotionSession(
        renamedMapping = renamedMapping,
        rollbackDir = rollbackDir,
        newlyCreatedFiles = newlyCreated,
        backedUpOriginals = backedUpOriginals,
      )
    } catch (t: Throwable) {
      PromotionSession(
        renamedMapping = renamedMapping,
        rollbackDir = rollbackDir,
        newlyCreatedFiles = newlyCreated,
        backedUpOriginals = backedUpOriginals,
      ).rollback()
      throw if (t is IOException) t else IOException("Attachment restore failed: ${t.message}", t)
    }
  }

  fun deleteAttachmentIfExists(context: Context, fileName: String) {
    runCatching {
      val f = resolveSafeFile(context, fileName) ?: return@runCatching
      if (f.exists() && f.isFile) f.delete()
    }
  }

  /**
   * Safely deletes files inside [attachmentsDir] that are NOT present in [referencedFileNames].
   * Always checks canonical containment and never removes any file referenced by an active log.
   */
  fun cleanupOrphanedAttachments(context: Context, referencedFileNames: Set<String>): Int {
    val baseDir = runCatching { attachmentsDir(context).canonicalFile }.getOrNull() ?: return 0
    val safeReferenced = referencedFileNames.mapNotNull { sanitizeAttachmentFileName(it) }.toSet()
    val files = baseDir.listFiles() ?: return 0
    var removed = 0
    for (file in files) {
      val canonical = runCatching { file.canonicalFile }.getOrNull() ?: continue
      if (canonical.parentFile != baseDir || !canonical.isFile) continue
      val name = canonical.name
      if (name.startsWith(".tmp_") && name.endsWith(".part")) {
        if (canonical.delete()) removed++
        continue
      }
      if (name !in safeReferenced) {
        if (canonical.delete()) removed++
      }
    }
    return removed
  }

  /**
   * Removes leftover temporary staging, rollback, and partial-write artifacts on startup or cancellation.
   */
  fun cleanupStaleTempFiles(context: Context) {
    runCatching {
      context.cacheDir.listFiles()?.forEach { child ->
        val name = child.name
        if (name == "restore_staging" ||
          name.startsWith("restore_staging_") ||
          name.startsWith("restore_rollback_")
        ) {
          child.deleteRecursively()
        }
      }
    }
    runCatching {
      attachmentsDir(context).listFiles()?.forEach { child ->
        if (child.isFile && child.name.startsWith(".tmp_") && child.name.endsWith(".part")) {
          child.delete()
        }
      }
    }
    runCatching {
      File(context.cacheDir, CAMERA_TEMP_DIR).takeIf { it.exists() }?.deleteRecursively()
    }
  }

  private fun applyExifRotation(bitmap: Bitmap, orientation: Int): Bitmap {
    val angle = when (orientation) {
      ExifInterface.ORIENTATION_ROTATE_90 -> 90f
      ExifInterface.ORIENTATION_ROTATE_180 -> 180f
      ExifInterface.ORIENTATION_ROTATE_270 -> 270f
      else -> return bitmap
    }
    val matrix = Matrix().apply { postRotate(angle) }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
  }

  private fun scaleDownIfNeeded(bitmap: Bitmap, maxEdge: Int): Bitmap {
    val longest = maxOf(bitmap.width, bitmap.height)
    if (longest <= maxEdge) return bitmap
    val ratio = maxEdge.toFloat() / longest.toFloat()
    val w = (bitmap.width * ratio).toInt().coerceAtLeast(1)
    val h = (bitmap.height * ratio).toInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(bitmap, w, h, true)
  }
}
