// SPDX-FileCopyrightText: 2026 Syris-EkzD
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.syrisekzd.ekztract

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

/** No network or real media. Only the test's own private UUID directories are touched. */
@RunWith(AndroidJUnit4::class)
class RuntimeWorkerTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun fixture(expectedCode: String) {
        val id = UUID.randomUUID().toString()
        val root = File(context.cacheDir, "m1-downloads")
        check(root.isDirectory || root.mkdirs())
        val work = File(root, id)
        check(work.mkdir())
        val client = RuntimeClient(context, id)
        try {
            val error = runCatching {
                client.run("https://example.invalid/video", {}, { _, _ -> })
            }.exceptionOrNull()
            assertTrue(error is RuntimeFailure)
            assertEquals(expectedCode, (error as RuntimeFailure).code)
            assertTrue("Worker death must be confirmed", client.safeToClean)
            assertTrue(work.listFiles()?.isEmpty() == true)
        } finally {
            if (client.safeToClean) assertTrue(cleanupWork(work))
        }
        assertFalse(work.exists())
    }

    @Test fun rejectsInvalidProviderAndRecoversForSuccessor() {
        fixture("failed")
        fixture("failed")
    }

    @Test fun workerCannotWriteWhileRecoveryLockHeld() {
        assertEquals(true, RuntimeFiles.exclusive(context) {
            fixture("busy")
            true
        })
        fixture("failed")
    }

    @Test fun cancellationBeforeBindingDoesNotStartWorker() {
        val client = RuntimeClient(context, UUID.randomUUID().toString())
        val canceled = IllegalStateException("Canceled.")
        val result = runCatching { client.run("https://example.invalid/video", { throw canceled }, { _, _ -> }) }
        assertEquals(canceled, result.exceptionOrNull())
        assertTrue(client.safeToClean)
    }
}
