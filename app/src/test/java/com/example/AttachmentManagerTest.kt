package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.domain.AttachmentManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AttachmentManagerTest {

  private lateinit var context: Context

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    AttachmentManager.attachmentsDir(context).deleteRecursively()
    AttachmentManager.cleanupStaleTempFiles(context)
  }

  @After
  fun tearDown() {
    AttachmentManager.attachmentsDir(context).deleteRecursively()
    AttachmentManager.cleanupStaleTempFiles(context)
  }

  @Test
  fun safe_filename_validation_blocks_traversal_and_disallowed_extensions() {
    assertEquals("att_abc123.jpg", AttachmentManager.sanitizeAttachmentFileName(" att_abc123.jpg "))
    assertEquals("photo.webp", AttachmentManager.sanitizeAttachmentFileName("photo.webp"))
    assertNull(AttachmentManager.sanitizeAttachmentFileName("../secret.jpg"))
    assertNull(AttachmentManager.sanitizeAttachmentFileName("sub/photo.jpg"))
    assertNull(AttachmentManager.sanitizeAttachmentFileName(".hidden.jpg"))
    assertNull(AttachmentManager.sanitizeAttachmentFileName("script.sh"))
    assertNull(AttachmentManager.sanitizeAttachmentFileName("bad\u0000.jpg"))
    assertNull(AttachmentManager.resolveSafeFile(context, "../../etc/passwd.jpg"))
  }

  @Test
  fun copy_handles_missing_source_and_duplicate_filename_collisions() {
    val missing = File(context.cacheDir, "nonexistent.jpg")
    assertNull(AttachmentManager.copyFileIntoAttachments(context, missing, "photo.jpg"))

    val src1 = File(context.cacheDir, "src1.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
    val src2 = File(context.cacheDir, "src2.jpg").apply { writeBytes(byteArrayOf(4, 5, 6)) }

    val saved1 = AttachmentManager.copyFileIntoAttachments(context, src1, "photo.jpg", avoidOverwriteCollision = true)
    val saved2 = AttachmentManager.copyFileIntoAttachments(context, src2, "photo.jpg", avoidOverwriteCollision = true)

    assertEquals("photo.jpg", saved1)
    assertEquals("photo_1.jpg", saved2)
    assertTrue(AttachmentManager.isAttachmentReadable(context, "photo.jpg"))
    assertTrue(AttachmentManager.isAttachmentReadable(context, "photo_1.jpg"))
    assertEquals(listOf("missing.png"), AttachmentManager.findMissingAttachmentNames(context, listOf("photo.jpg", "missing.png")))
  }

  @Test
  fun orphan_cleanup_preserves_referenced_files_and_removes_unreferenced_or_stale_temp() {
    val dir = AttachmentManager.attachmentsDir(context)
    val referenced = File(dir, "att_keep.jpg").apply { writeBytes(byteArrayOf(1, 2)) }
    val orphan = File(dir, "att_orphan.jpg").apply { writeBytes(byteArrayOf(3, 4)) }
    val stalePart = File(dir, ".tmp_partial.part").apply { writeBytes(byteArrayOf(5)) }
    val staleStaging = File(context.cacheDir, "restore_staging").apply { mkdirs() }
    File(staleStaging, "leftover.jpg").writeBytes(byteArrayOf(9))

    val removed = AttachmentManager.cleanupOrphanedAttachments(context, setOf("att_keep.jpg"))
    assertEquals(2, removed) // orphan + stale .part file
    assertTrue(referenced.exists())
    assertFalse(orphan.exists())
    assertFalse(stalePart.exists())

    AttachmentManager.cleanupStaleTempFiles(context)
    assertFalse(staleStaging.exists())
    assertNotNull(AttachmentManager.resolveSafeFile(context, "att_keep.jpg"))
  }
}
