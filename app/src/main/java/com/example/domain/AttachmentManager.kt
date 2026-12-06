package com.example.domain

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

object AttachmentManager {
  private const val ATTACHMENTS_DIR = "attachments"
  private const val MAX_EDGE_PX = 1280
  private const val JPEG_QUALITY = 80

  fun attachmentsDir(context: Context): File {
    return File(context.filesDir, ATTACHMENTS_DIR).apply { mkdirs() }
  }

  fun resolveFile(context: Context, fileName: String): File {
    val clean = File(fileName).name
    return File(attachmentsDir(context), clean)
  }

  fun compressAndSaveUri(context: Context, uri: Uri): String? {
    val decoded = decodeUriScaled(context, uri, MAX_EDGE_PX) ?: return null
    return runCatching {
      val scaled = scaleDownIfNeeded(decoded, MAX_EDGE_PX)
      val fileName = "att_${UUID.randomUUID().toString().take(12)}.jpg"
      val outFile = resolveFile(context, fileName)
      FileOutputStream(outFile).use { fos ->
        scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, fos)
        fos.flush()
      }
      if (scaled !== decoded) scaled.recycle()
      decoded.recycle()
      fileName
    }.getOrNull()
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
    if (!file.exists() || file.length() <= 0L) return null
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
    return paths.map { resolveFile(context, it) }.filter { it.exists() && it.length() > 0L }
  }

  fun copyFileIntoAttachments(context: Context, sourceFile: File, targetFileName: String): String? {
    return runCatching {
      val dest = resolveFile(context, targetFileName)
      sourceFile.inputStream().use { input ->
        FileOutputStream(dest).use { output ->
          input.copyTo(output)
        }
      }
      dest.name
    }.getOrNull()
  }

  fun deleteAttachmentIfExists(context: Context, fileName: String) {
    runCatching {
      val f = resolveFile(context, fileName)
      if (f.exists()) f.delete()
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
