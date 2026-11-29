// SPDX-FileCopyrightText: 2026 Syris-EkzD
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.syrisekzd.ekztract

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.Process
import android.os.StatFs
import android.os.SystemClock
import android.os.RemoteException
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import java.io.File
import java.io.RandomAccessFile
import java.util.UUID

/** Same-UID process isolation, not a security sandbox. The lock fences orphan writers
 * from recovery in a restarted application process. Never unlink the lock file. */
internal object RuntimeFiles {
    fun <T> exclusive(context: Context, action: () -> T): T? =
        try {
            RandomAccessFile(File(context.filesDir, "extractor.lock"), "rw").use { file ->
                file.channel.tryLock()?.use { action() }
            }
        } catch (_: java.nio.channels.OverlappingFileLockException) { null }
        catch (_: java.io.IOException) { null }
}

internal object RuntimeProtocol {
    const val START = 1
    const val STOP = 2
    const val PROGRESS = 3
    const val RESULT = 4
    const val HEARTBEAT = 5
    const val DEADLINE = "deadline"
    const val SENT_AT = "sent_at"
    const val ID = "id"
    const val URL = "url"
    const val STAGE = "stage"
    const val PERCENT = "percent"
    const val CODE = "code"
}

/** Public methods are the fixed Chaquopy bridge; no shell or arbitrary command input. */
class RuntimeReporter internal constructor(private val emit: (String, Int) -> Unit) {
    fun report(stage: String, percent: Int) = emit(stage, percent)
    fun validateMetadata(json: String) = VideoSelection.requireSingleVideo(json)
}

class RuntimeWorker : Service() {
    private var active: String? = null
    private var owner: IBinder? = null
    private var lease: WorkerLease? = null
    private val endpoint = Messenger(Handler(Looper.getMainLooper(), ::handle))

    override fun onBind(intent: Intent?): IBinder = endpoint.binder

    private fun handle(message: Message): Boolean {
        val id = message.data.getString(RuntimeProtocol.ID) ?: return true
        val reply = message.replyTo ?: return true
        if (message.sendingUid != Process.myUid()) return true
        if (message.what == RuntimeProtocol.STOP) {
            if (id == active && reply.binder == owner) terminate()
            return true
        }
        if (message.what == RuntimeProtocol.HEARTBEAT) {
            if (id == active && reply.binder == owner) {
                lease?.renew(SystemClock.elapsedRealtime(), message.data.getLong(RuntimeProtocol.SENT_AT, -1))
            }
            return true
        }
        if (message.what != RuntimeProtocol.START) return true
        if (active != null) {
            send(reply, id, RuntimeProtocol.RESULT, DownloadStage.EXTRACTOR_SETUP.name, -1, "busy")
            return true
        }
        if (runCatching { UUID.fromString(id).toString() == id }.getOrDefault(false).not()) return true
        val url = message.data.getString(RuntimeProtocol.URL) ?: return true
        if (url.length > 2048) return true
        val now = SystemClock.elapsedRealtime()
        val sent = message.data.getLong(RuntimeProtocol.SENT_AT, -1)
        val deadline = message.data.getLong(RuntimeProtocol.DEADLINE, -1)
        if (sent < 0 || sent > now || now - sent >= RuntimeLimits.LEASE_MS ||
            deadline <= now || deadline - sent > RuntimeLimits.MAX_DURATION_MS) {
            send(reply, id, RuntimeProtocol.RESULT, DownloadStage.EXTRACTOR_SETUP.name, -1, "failed")
            return true
        }
        val taskLease = WorkerLease(sent, deadline)
        active = id
        owner = reply.binder
        lease = taskLease
        // If the foreground app dies, this worker must not continue writing.
        try { reply.binder.linkToDeath({ terminate() }, 0) }
        catch (_: RemoteException) { terminate(); return true }
        val root = File(cacheDir, "m1-downloads")
        val output = File(root, id)
        // Start before DNS, Python initialization, lock acquisition or transfer.
        // Continue supervision even after RESULT until this one-shot worker dies.
        try {
            Thread {
                superviseWorker(taskLease, SystemClock::elapsedRealtime,
                    {
                        val entries = output.listFiles() ?: error("Cannot monitor output.")
                        check(entries.none { it.isDirectory })
                        entries.sumOf { it.length() }
                    },
                    { StatFs(cacheDir.absolutePath).availableBytes },
                    { Thread.sleep(it) }, ::terminate)
            }.start()
        } catch (_: Exception) {
            terminate()
            return true
        }
        Thread {
            var stage = DownloadStage.EXTRACTOR_SETUP.name
            var code = "failed"
            try {
                code = RuntimeFiles.exclusive(this) {
                    check(output.isDirectory && output.canonicalFile.parentFile == root.canonicalFile)
                    val uri = SafeVideoUrl.parse(url)
                    SafeVideoUrl.requirePublicHost(uri)
                    if (!Python.isStarted()) Python.start(AndroidPlatform(applicationContext))
                    val reporter = RuntimeReporter { next, percent ->
                        if (next == DownloadStage.VIDEO_INSPECTION.name || next == DownloadStage.MEDIA_TRANSFER.name) {
                            stage = next
                            send(reply, id, RuntimeProtocol.PROGRESS, stage, percent, "")
                        }
                    }
                    val result = Python.getInstance().getModule("extractor_runtime")
                        .callAttr("run", uri.toString(), output.absolutePath, reporter).toString()
                    result.takeIf { it in setOf("ok", "unsupported", "no_video", "failed") } ?: "failed"
                } ?: "busy"
            } catch (_: Exception) {
                code = "failed"
            } catch (_: LinkageError) {
                code = "failed"
            }
            // No writer remains after the lock scope ends. Keep the lease watchdog
            // active until the client stops this one-shot process or the lease expires.
            send(reply, id, RuntimeProtocol.RESULT, stage, -1, code)
        }.start()
        return true
    }

    private fun send(reply: Messenger, id: String, type: Int, stage: String, percent: Int, code: String) {
        val message = Message.obtain(null, type).apply {
            data = Bundle().apply {
                putString(RuntimeProtocol.ID, id)
                putString(RuntimeProtocol.STAGE, stage)
                putInt(RuntimeProtocol.PERCENT, percent)
                putString(RuntimeProtocol.CODE, code)
            }
        }
        try { reply.send(message) } catch (_: RemoteException) { terminate() }
    }

    private fun terminate() = Process.killProcess(Process.myPid())

    override fun onDestroy() {
        super.onDestroy()
        terminate()
    }
}
