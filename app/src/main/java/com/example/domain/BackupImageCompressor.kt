package com.example.domain

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.os.Build
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.Locale
import java.util.UUID

enum class BackupCompressionProfile(
  val code: String,
  val maxDimensionPx: Int?,
  val qualityTarget: Int,
) {
  ORIGINAL("original", maxDimensionPx = null, qualityTarget = 100),
  BALANCED("balanced", maxDimensionPx = 1280, qualityTarget = 78),
  COMPACT("compact", maxDimensionPx = 1024, qualityTarget = 65),
  ;

  companion object {
    fun fromCode(code: String?): BackupCompressionProfile = when (code?.lowercase(Locale.ROOT)) {
      "original" -> ORIGINAL
      "compact" -> COMPACT
      else -> BALANCED
    }
  }
}

data class BackupCompressionReport(
  val profile: BackupCompressionProfile = BackupCompressionProfile.BALANCED,
  val originalImageBytes: Long = 0L,
  val finalImageBytes: Long = 0L,
  val totalBackupBytes: Long = 0L,
  val processedCount: Int = 0,
  val optimizedCount: Int = 0,
  val retainedUnchangedCount: Int = 0,
  val unoptimizedNames: List<String> = emptyList(),
  val missingOnDiskCount: Int = 0,
) {
  val unoptimizedCount: Int
    get() = unoptimizedNames.size

  val spaceSavedBytes: Long
    get() = (originalImageBytes - finalImageBytes).coerceAtLeast(0L)

  val reductionPercent: Double
    get() = if (originalImageBytes > 0L) {
      (spaceSavedBytes.toDouble() * 100.0) / originalImageBytes.toDouble()
    } else {
      0.0
    }
}

enum class DetectedImageFormat {
  JPEG,
  PNG,
  WEBP,
  UNSUPPORTED,
}

sealed interface CompressedImageOutcome {
  val sourceFile: File
  val outputFile: File
  val originalBytes: Long
  val finalBytes: Long
  val wasOptimized: Boolean
  val couldNotOptimize: Boolean

  data class UseOriginal(
    override val sourceFile: File,
    override val originalBytes: Long,
    override val couldNotOptimize: Boolean = false,
  ) : CompressedImageOutcome {
    override val outputFile: File get() = sourceFile
    override val finalBytes: Long get() = originalBytes
    override val wasOptimized: Boolean get() = false
  }

  data class UseTempCompressed(
    override val sourceFile: File,
    val tempFile: File,
    override val originalBytes: Long,
    override val finalBytes: Long,
  ) : CompressedImageOutcome {
    override val outputFile: File get() = tempFile
    override val wasOptimized: Boolean get() = true
    override val couldNotOptimize: Boolean get() = false
  }
}

internal object BackupImageCompressor {
  private const val MIN_SAVINGS_PERCENT = 5L

  fun processImageForBackup(
    sourceFile: File,
    tempDir: File,
    profile: BackupCompressionProfile,
  ): CompressedImageOutcome {
    val originalBytes = sourceFile.length().coerceAtLeast(0L)
    if (!sourceFile.exists() || !sourceFile.isFile || originalBytes <= 0L || !sourceFile.canRead()) {
      return CompressedImageOutcome.UseOriginal(
        sourceFile = sourceFile,
        originalBytes = originalBytes,
        couldNotOptimize = true,
      )
    }

    if (profile == BackupCompressionProfile.ORIGINAL) {
      return CompressedImageOutcome.UseOriginal(
        sourceFile = sourceFile,
        originalBytes = originalBytes,
        couldNotOptimize = false,
      )
    }

    val maxDimension = profile.maxDimensionPx
      ?: return CompressedImageOutcome.UseOriginal(sourceFile, originalBytes, false)

    val format = detectImageFormat(sourceFile)
    if (format == DetectedImageFormat.UNSUPPORTED) {
      return CompressedImageOutcome.UseOriginal(
        sourceFile = sourceFile,
        originalBytes = originalBytes,
        couldNotOptimize = true,
      )
    }

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    runCatching { BitmapFactory.decodeFile(sourceFile.absolutePath, bounds) }
    val rawW = bounds.outWidth
    val rawH = bounds.outHeight
    if (rawW <= 0 || rawH <= 0) {
      return CompressedImageOutcome.UseOriginal(
        sourceFile = sourceFile,
        originalBytes = originalBytes,
        couldNotOptimize = true,
      )
    }

    val orientation = readExifOrientation(sourceFile, format)
    val swapsDimensions = orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
      orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
      orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
      orientation == ExifInterface.ORIENTATION_TRANSVERSE
    val visualW = if (swapsDimensions) rawH else rawW
    val visualH = if (swapsDimensions) rawW else rawH
    val longestVisual = maxOf(visualW, visualH)

    // Never upscale; compute target dimensions clamped to maxDimension
    val needsResize = longestVisual > maxDimension
    val targetVisualW: Int
    val targetVisualH: Int
    if (needsResize) {
      val ratio = maxDimension.toFloat() / longestVisual.toFloat()
      targetVisualW = (visualW * ratio).toInt().coerceIn(1, visualW)
      targetVisualH = (visualH * ratio).toInt().coerceIn(1, visualH)
    } else {
      targetVisualW = visualW
      targetVisualH = visualH
    }

    var workingBitmap: Bitmap? = null
    var tempOut: File? = null
    return try {
      workingBitmap = decodeOrientedAndScaled(
        file = sourceFile,
        rawW = rawW,
        rawH = rawH,
        orientation = orientation,
        targetVisualW = targetVisualW,
        targetVisualH = targetVisualH,
        maxDimension = maxDimension,
      )
      val bitmap = workingBitmap ?: return CompressedImageOutcome.UseOriginal(
        sourceFile = sourceFile,
        originalBytes = originalBytes,
        couldNotOptimize = true,
      )

      tempDir.mkdirs()
      tempOut = File(tempDir, "cmp_${UUID.randomUUID()}.bin")

      val encoded = when (format) {
        DetectedImageFormat.JPEG -> {
          FileOutputStream(tempOut).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, profile.qualityTarget, fos)
          }
        }
        DetectedImageFormat.PNG -> {
          // Preserve transparency & crisp lossless edges for screenshots/diagrams
          FileOutputStream(tempOut).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
          }
        }
        DetectedImageFormat.WEBP -> {
          val hasAlpha = bitmap.config != Bitmap.Config.RGB_565 && bitmapUsesAlpha(bitmap)
          val compressFormat = selectWebpFormat(profile, hasAlpha)
          val quality = if (compressFormat == webpLosslessFormat()) 100 else profile.qualityTarget
          FileOutputStream(tempOut).use { fos ->
            bitmap.compress(compressFormat, quality, fos)
          }
        }
        DetectedImageFormat.UNSUPPORTED -> false
      }

      if (!encoded || !tempOut.exists()) {
        tempOut.delete()
        return CompressedImageOutcome.UseOriginal(
          sourceFile = sourceFile,
          originalBytes = originalBytes,
          couldNotOptimize = true,
        )
      }

      val candidateBytes = tempOut.length()
      if (isMeaningfullySmaller(originalBytes, candidateBytes)) {
        CompressedImageOutcome.UseTempCompressed(
          sourceFile = sourceFile,
          tempFile = tempOut,
          originalBytes = originalBytes,
          finalBytes = candidateBytes,
        )
      } else {
        tempOut.delete()
        CompressedImageOutcome.UseOriginal(
          sourceFile = sourceFile,
          originalBytes = originalBytes,
          couldNotOptimize = false,
        )
      }
    } catch (_: Throwable) {
      tempOut?.delete()
      CompressedImageOutcome.UseOriginal(
        sourceFile = sourceFile,
        originalBytes = originalBytes,
        couldNotOptimize = true,
      )
    } finally {
      workingBitmap?.recycle()
    }
  }

  internal fun isMeaningfullySmaller(originalBytes: Long, candidateBytes: Long): Boolean {
    if (originalBytes <= 0L || candidateBytes <= 0L) return false
    if (candidateBytes >= originalBytes) return false
    val saved = originalBytes - candidateBytes
    return (saved * 100L) >= (originalBytes * MIN_SAVINGS_PERCENT)
  }

  internal fun detectImageFormat(file: File): DetectedImageFormat {
    val header = ByteArray(12)
    val read = runCatching {
      RandomAccessFile(file, "r").use { raf ->
        raf.read(header)
      }
    }.getOrDefault(0)

    if (read >= 3 &&
      header[0] == 0xFF.toByte() &&
      header[1] == 0xD8.toByte() &&
      header[2] == 0xFF.toByte()
    ) {
      return DetectedImageFormat.JPEG
    }

    if (read >= 8 &&
      header[0] == 0x89.toByte() &&
      header[1] == 0x50.toByte() &&
      header[2] == 0x4E.toByte() &&
      header[3] == 0x47.toByte() &&
      header[4] == 0x0D.toByte() &&
      header[5] == 0x0A.toByte() &&
      header[6] == 0x1A.toByte() &&
      header[7] == 0x0A.toByte()
    ) {
      return DetectedImageFormat.PNG
    }

    if (read >= 12 &&
      header[0] == 'R'.code.toByte() &&
      header[1] == 'I'.code.toByte() &&
      header[2] == 'F'.code.toByte() &&
      header[3] == 'F'.code.toByte() &&
      header[8] == 'W'.code.toByte() &&
      header[9] == 'E'.code.toByte() &&
      header[10] == 'B'.code.toByte() &&
      header[11] == 'P'.code.toByte()
    ) {
      return DetectedImageFormat.WEBP
    }

    return DetectedImageFormat.UNSUPPORTED
  }

  private fun readExifOrientation(file: File, format: DetectedImageFormat): Int {
    if (format == DetectedImageFormat.PNG || format == DetectedImageFormat.UNSUPPORTED) {
      return ExifInterface.ORIENTATION_NORMAL
    }
    return runCatching {
      ExifInterface(file.absolutePath)
        .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
  }

  private fun decodeOrientedAndScaled(
    file: File,
    rawW: Int,
    rawH: Int,
    orientation: Int,
    targetVisualW: Int,
    targetVisualH: Int,
    maxDimension: Int,
  ): Bitmap? {
    // Prefer BitmapFactory + inSampleSize + explicit Exif orientation matrix so
    // JVM/Robolectric tests and real devices behave identically and cleanly.
    var sampleSize = 1
    val longestRaw = maxOf(rawW, rawH)
    while ((longestRaw / (sampleSize * 2)) >= maxDimension) {
      sampleSize *= 2
    }

    val decodeOpts = BitmapFactory.Options().apply {
      inSampleSize = sampleSize
      inPreferredConfig = Bitmap.Config.ARGB_8888
    }

    var decoded = runCatching { BitmapFactory.decodeFile(file.absolutePath, decodeOpts) }.getOrNull()
    if (decoded == null) {
      // Fallback to ImageDecoder for edge-case encodings
      decoded = runCatching {
        val source = ImageDecoder.createSource(file)
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
          decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
          val w = info.size.width
          val h = info.size.height
          val longest = maxOf(w, h)
          if (longest > maxDimension && w > 0 && h > 0) {
            val ratio = maxDimension.toFloat() / longest.toFloat()
            decoder.setTargetSize(
              (w * ratio).toInt().coerceAtLeast(1),
              (h * ratio).toInt().coerceAtLeast(1),
            )
          }
        }
      }.getOrNull() ?: return null
      // ImageDecoder already applies EXIF orientation automatically
      return ensureMaxDimensionsNoUpscale(decoded, targetVisualW, targetVisualH)
    }

    val oriented = applyExifTransform(decoded, orientation)
    if (oriented !== decoded) {
      decoded.recycle()
    }
    return ensureMaxDimensionsNoUpscale(oriented, targetVisualW, targetVisualH)
  }

  private fun ensureMaxDimensionsNoUpscale(
    bitmap: Bitmap,
    targetVisualW: Int,
    targetVisualH: Int,
  ): Bitmap {
    if (bitmap.width <= targetVisualW && bitmap.height <= targetVisualH) {
      return bitmap
    }
    val ratio = minOf(
      targetVisualW.toFloat() / bitmap.width.toFloat(),
      targetVisualH.toFloat() / bitmap.height.toFloat(),
    )
    if (ratio >= 1f) return bitmap
    val finalW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
    val finalH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
    if (finalW == bitmap.width && finalH == bitmap.height) return bitmap
    val scaled = Bitmap.createScaledBitmap(bitmap, finalW, finalH, true)
    if (scaled !== bitmap) bitmap.recycle()
    return scaled
  }

  private fun applyExifTransform(bitmap: Bitmap, orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
      ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
      ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
      ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
        matrix.setRotate(180f)
        matrix.postScale(-1f, 1f)
      }
      ExifInterface.ORIENTATION_TRANSPOSE -> {
        matrix.setRotate(90f)
        matrix.postScale(-1f, 1f)
      }
      ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
      ExifInterface.ORIENTATION_TRANSVERSE -> {
        matrix.setRotate(270f)
        matrix.postScale(-1f, 1f)
      }
      ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(270f)
      else -> return bitmap
    }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
  }

  private fun bitmapUsesAlpha(bitmap: Bitmap): Boolean {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return false
    val row = IntArray(w)
    val stepY = (h / 64).coerceAtLeast(1)
    var y = 0
    while (y < h) {
      bitmap.getPixels(row, 0, w, 0, y, w, 1)
      val stepX = (w / 64).coerceAtLeast(1)
      var x = 0
      while (x < w) {
        if ((row[x] ushr 24) < 255) return true
        x += stepX
      }
      y += stepY
    }
    return false
  }

  @Suppress("DEPRECATION")
  private fun webpLosslessFormat(): Bitmap.CompressFormat {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      Bitmap.CompressFormat.WEBP_LOSSLESS
    } else {
      Bitmap.CompressFormat.WEBP
    }
  }

  @Suppress("DEPRECATION")
  private fun selectWebpFormat(
    profile: BackupCompressionProfile,
    hasAlpha: Boolean,
  ): Bitmap.CompressFormat {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      if (hasAlpha && profile == BackupCompressionProfile.BALANCED) {
        Bitmap.CompressFormat.WEBP_LOSSLESS
      } else {
        Bitmap.CompressFormat.WEBP_LOSSY
      }
    } else {
      Bitmap.CompressFormat.WEBP
    }
  }

  fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.1f MB", mb)
  }

  fun tempCompressRoot(context: Context): File {
    return File(context.cacheDir, "backup_compress_temp")
  }

  fun cleanupTempFiles(context: Context) {
    runCatching { tempCompressRoot(context).deleteRecursively() }
    runCatching {
      context.cacheDir.listFiles()?.forEach { child ->
        val n = child.name
        if (n.startsWith("backup_zip_build_") && n.endsWith(".zip")) {
          child.delete()
        }
      }
    }
  }
}
