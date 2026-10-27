package com.goenc.healthsheetsync.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CameraPhotoCleanupTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    @Test fun removesOnlyOldUnretainedCameraPhotos() {
        val dir = temporaryFolder.newFolder("camera")
        val old = File(dir, "capture_old.jpg").apply { writeText("test"); setLastModified(System.currentTimeMillis() - 8L * 24 * 60 * 60 * 1000) }
        val retained = File(dir, "capture_retained.jpg").apply { writeText("test"); setLastModified(System.currentTimeMillis() - 8L * 24 * 60 * 60 * 1000) }
        val recent = File(dir, "capture_recent.jpg").apply { writeText("test") }
        val unrelated = File(dir, "other.jpg").apply { writeText("test"); setLastModified(System.currentTimeMillis() - 8L * 24 * 60 * 60 * 1000) }
        cleanupOldCameraPhotos(dir, retained.absolutePath)
        assertFalse(old.exists())
        assertTrue(retained.exists())
        assertTrue(recent.exists())
        assertTrue(unrelated.exists())
    }
}
