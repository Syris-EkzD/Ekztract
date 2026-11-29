// SPDX-FileCopyrightText: 2026 Syris-EkzD
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.syrisekzd.ekztract

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.SystemClock
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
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

    /** Keep the binding and client process alive, but withhold STOP/heartbeats.
     * The real worker must self-terminate even after returning its terminal result.
     * Invalid host avoids network; no production test-only command. */
    @Test fun abandonedLeaseKillsBoundWorkerAndAllowsSuccessor() {
        val id = UUID.randomUUID().toString()
        val root = File(context.cacheDir, "m1-downloads")
        check(root.isDirectory || root.mkdirs())
        val work = File(root, id)
        check(work.mkdir())
        val ready = CountDownLatch(1)
        val dead = CountDownLatch(1)
        val finished = CountDownLatch(1)
        val endpoint = AtomicReference<IBinder>()
        val reply = Messenger(Handler(Looper.getMainLooper()) { msg ->
            if (msg.what == RuntimeProtocol.RESULT && msg.data.getString(RuntimeProtocol.ID) == id) finished.countDown()
            true
        })
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, service: IBinder) {
                endpoint.set(service)
                service.linkToDeath({ dead.countDown() }, 0)
                ready.countDown()
            }
            override fun onServiceDisconnected(name: ComponentName) = Unit
        }
        var bound = false
        var attempted = false
        try {
            bound = context.bindService(Intent(context, RuntimeWorker::class.java), connection, Context.BIND_AUTO_CREATE)
            assertTrue(bound)
            assertTrue(ready.await(30, TimeUnit.SECONDS))
            val now = SystemClock.elapsedRealtime()
            attempted = true
            Messenger(endpoint.get()).send(Message.obtain(null, RuntimeProtocol.START).apply {
                data = Bundle().apply {
                    putString(RuntimeProtocol.ID, id)
                    putString(RuntimeProtocol.URL, "https://example.invalid/video")
                    putLong(RuntimeProtocol.SENT_AT, now)
                    putLong(RuntimeProtocol.DEADLINE, now + RuntimeLimits.MAX_DURATION_MS)
                }
                replyTo = reply
            })
            assertTrue("Invalid fixture should return before lease expiry", finished.await(5, TimeUnit.SECONDS))
            assertTrue("Worker must terminate without STOP or unbind",
                dead.await(RuntimeLimits.LEASE_MS + 3_000, TimeUnit.MILLISECONDS))
        } finally {
            if (bound) context.unbindService(connection)
            if (!attempted || dead.count == 0L) assertTrue(cleanupWork(work))
        }
        assertFalse(work.exists())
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
