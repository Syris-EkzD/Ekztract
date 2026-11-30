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
import android.os.RemoteException
import android.os.SystemClock
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

internal class RuntimeFailure(val code: String) : Exception()

/** Blocking only on the foreground service's worker thread. UI cancellation merely
 * changes TerminalDecision; this client observes it and stops its own remote worker. */
internal class RuntimeClient(private val context: Context, private val id: String) {
    private data class Event(val stage: DownloadStage, val percent: Int, val code: String)
    private val endpoint = AtomicReference<IBinder?>()
    private val ready = CountDownLatch(1)
    private val dead = CountDownLatch(1)
    private val progress = AtomicReference<Event?>()
    private val result = AtomicReference<Event?>()
    @Volatile var safeToClean = true
        private set

    private val reply = Messenger(Handler(Looper.getMainLooper()) { message ->
        if (message.data.getString(RuntimeProtocol.ID) == id) {
            val stage = runCatching { DownloadStage.valueOf(message.data.getString(RuntimeProtocol.STAGE) ?: "") }.getOrNull()
            if (stage != null) {
                val event = Event(stage, message.data.getInt(RuntimeProtocol.PERCENT, -1),
                    message.data.getString(RuntimeProtocol.CODE) ?: "failed")
                when (message.what) {
                    RuntimeProtocol.PROGRESS -> progress.set(event)
                    RuntimeProtocol.RESULT -> result.compareAndSet(null, event)
                }
            }
        }
        true
    })
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            if (endpoint.compareAndSet(null, service)) {
                try { service.linkToDeath({ dead.countDown() }, 0) }
                catch (_: RemoteException) { dead.countDown() }
                ready.countDown()
            }
        }
        override fun onServiceDisconnected(name: ComponentName) = Unit
        override fun onNullBinding(name: ComponentName) { ready.countDown() }
        override fun onBindingDied(name: ComponentName) { ready.countDown() }
    }

    fun run(url: String, checkActive: () -> Unit, report: (DownloadStage, Int?) -> Unit,
            absoluteDeadline: Long = SystemClock.elapsedRealtime() + RuntimeLimits.MAX_DURATION_MS) {
        var bound = false
        var attempted = false
        try {
            checkActive()
            bound = context.bindService(Intent(context, RuntimeWorker::class.java), connection, Context.BIND_AUTO_CREATE)
            check(bound) { "Extractor worker could not start." }
            val deadline = SystemClock.elapsedRealtime() + 30_000
            while (!ready.await(100, TimeUnit.MILLISECONDS)) {
                checkActive()
                check(SystemClock.elapsedRealtime() < deadline) { "Extractor worker did not connect." }
            }
            checkActive()
            val worker = endpoint.get() ?: error("Extractor worker unavailable.")
            check(dead.count != 0L && worker.isBinderAlive) { "Extractor worker stopped." }
            // From this point, even a failed send cannot justify deleting work
            // until the binder has died or later recovery acquires the writer lock.
            safeToClean = false
            attempted = true
            send(worker, RuntimeProtocol.START, url, absoluteDeadline)
            var nextHeartbeat = SystemClock.elapsedRealtime() + RuntimeLimits.HEARTBEAT_MS
            while (true) {
                checkActive()
                val now = SystemClock.elapsedRealtime()
                check(now < absoluteDeadline) { "Download exceeded the 20-minute limit." }
                if (now >= nextHeartbeat) {
                    send(worker, RuntimeProtocol.HEARTBEAT)
                    nextHeartbeat = now + RuntimeLimits.HEARTBEAT_MS
                }
                progress.getAndSet(null)?.let { report(it.stage, it.percent.takeIf { p -> p in 0..100 }) }
                result.get()?.let {
                    report(it.stage, null)
                    if (it.code != "ok") throw RuntimeFailure(it.code)
                    return
                }
                check(dead.count != 0L) { "Extractor worker stopped unexpectedly." }
                Thread.sleep(100)
            }
        } finally {
            safeToClean = finishRuntimeConnection(attempted,
                { endpoint.get()?.let { send(it, RuntimeProtocol.STOP) } },
                { if (bound) context.unbindService(connection) },
                { dead.await(RuntimeLimits.LEASE_MS + 2 * RuntimeLimits.POLL_MS, TimeUnit.MILLISECONDS) })
        }
    }

    private fun send(worker: IBinder, command: Int, url: String? = null, deadline: Long? = null) {
        Messenger(worker).send(Message.obtain(null, command).apply {
            data = Bundle().apply {
                putString(RuntimeProtocol.ID, id)
                if (url != null) putString(RuntimeProtocol.URL, url)
                if (deadline != null) putLong(RuntimeProtocol.DEADLINE, deadline)
                putLong(RuntimeProtocol.SENT_AT, SystemClock.elapsedRealtime())
            }
            replyTo = reply
        })
    }
}
