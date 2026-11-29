// SPDX-FileCopyrightText: 2026 Syris-EkzD
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.syrisekzd.ekztract

import com.yausername.youtubedl_common.utils.ZipUtils
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Exercise the wrapper's existing archive APIs against the resolved Commons versions. */
class WrapperArchiveTest {
    @get:Rule val temporary = TemporaryFolder()

    private fun archive(name: String, entry: String, content: String): File {
        val file = temporary.newFile(name)
        ZipOutputStream(file.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry(entry))
            zip.write(content.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        return file
    }

    @Test fun extractsOrdinaryBundledFiles() {
        val zip = archive("runtime.zip", "usr/lib/test.txt", "runtime fixture")
        val fileTarget = temporary.newFolder("file")
        val streamTarget = temporary.newFolder("stream")
        ZipUtils.unzip(zip, fileTarget)
        zip.inputStream().use { ZipUtils.unzip(it, streamTarget) }
        listOf(fileTarget, streamTarget).forEach {
            assertEquals("runtime fixture", File(it, "usr/lib/test.txt").readText())
        }
    }

    @Test fun rejectsTraversalInArchive() {
        val zip = archive("bad.zip", "../escaped.txt", "must not escape")
        val fileTarget = temporary.newFolder("bad-file")
        val streamTarget = temporary.newFolder("bad-stream")
        assertThrows(IllegalAccessException::class.java) { ZipUtils.unzip(zip, fileTarget) }
        assertThrows(IllegalAccessException::class.java) {
            zip.inputStream().use { ZipUtils.unzip(it, streamTarget) }
        }
        assertFalse(File(temporary.root, "escaped.txt").exists())
    }
}
