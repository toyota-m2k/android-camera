package io.github.toyota32k.secureCamera

import io.github.toyota32k.secureCamera.utils.FileUtil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FileUtilTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var src: File
    private lateinit var dst: File
    private lateinit var backupDir: File

    @Before
    fun setup() {
        src = folder.newFile("src").apply { writeText("new") }
        dst = File(folder.newFolder("files"), "dst").apply { writeText("original") }
        backupDir = folder.newFolder("cache")
    }

    private fun backups() = backupDir.listFiles()!!.toList()

    @Test
    fun overwrite() {
        assertTrue(FileUtil.safeOverwrite(src, dst, backupDir))
        assertEquals("new", dst.readText())
        assertFalse(src.exists())
        assertTrue(backups().isEmpty())
    }

    @Test
    fun createNew() {
        dst.delete()
        assertTrue(FileUtil.safeOverwrite(src, dst, backupDir))
        assertEquals("new", dst.readText())
    }

    @Test
    fun noSource() {
        src.delete()
        assertFalse(FileUtil.safeOverwrite(src, dst, backupDir))
        assertEquals("original", dst.readText())
    }

    @Test
    fun emptySource() {
        src.writeText("")
        assertFalse(FileUtil.safeOverwrite(src, dst, backupDir))
        assertEquals("original", dst.readText())
    }

    @Test
    fun cannotCreateNew() {
        dst.delete()
        assertFalse(FileUtil.safeOverwrite(src, dst, backupDir) { _, _ -> false })
        assertTrue(src.exists())
    }

    @Test
    fun cannotBackup() {
        assertFalse(FileUtil.safeOverwrite(src, dst, backupDir) { _, _ -> false })
        assertEquals("original", dst.readText())
        assertEquals("new", src.readText())
    }

    @Test
    fun cannotReplace_restored() {
        assertFalse(FileUtil.safeOverwrite(src, dst, backupDir) { from, to -> from != src && from.renameTo(to) })
        assertEquals("original", dst.readText())
        assertTrue(backups().isEmpty())
    }

    @Test
    fun cannotRestore_backupIsLeft() {
        assertFalse(FileUtil.safeOverwrite(src, dst, backupDir) { from, to -> from == dst && from.renameTo(to) })
        assertEquals("original", backups().single().readText())
    }
}
