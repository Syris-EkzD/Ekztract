// SPDX-FileCopyrightText: 2026 Syris-EkzD
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.syrisekzd.ekztract

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.UUID

/** One process-wide task, claimed by a visible Activity and retained through recreation. */
internal object DownloadSession {
    internal data class Task(val id: String, val url: String, val engine: DownloadEngine, val fromShare: Boolean)
    private val owner = SingleDownloadOwner<Task>()
    private val main = Handler(Looper.getMainLooper())
    private val recentShare = RecentShareGuard()
    var input by mutableStateOf("")
    var status by mutableStateOf("Share a video or paste one supported link.")
        private set
    var busy by mutableStateOf(false)
        private set
    var outputUri by mutableStateOf<Uri?>(null)
        private set
    var progress by mutableStateOf<Int?>(null)
        private set

    fun showInputError(message: String) { status = message }

    fun start(context: Context, url: String, fromShare: Boolean = false): Boolean {
        try { SafeVideoUrl.parse(url) }
        catch (error: IllegalArgumentException) {
            status = error.message ?: "Invalid URL."
            return false
        }
        if (fromShare && recentShare.isReplay(url, SystemClock.elapsedRealtime())) {
            status = "This share was already handled."
            return false
        }
        val task = Task(UUID.randomUUID().toString(), url, DownloadEngine(context.applicationContext), fromShare)
        if (!owner.claim(task)) {
            status = "A download is already active."
            return false
        }
        busy = true
        progress = null
        outputUri = null
        status = "Starting…"
        return try {
            context.startForegroundService(Intent(context, DownloadService::class.java).putExtra(DownloadService.TASK_ID, task.id))
            true
        } catch (_: RuntimeException) {
            owner.release(task)
            busy = false
            status = "Background download could not start. Open Ekztract and retry."
            false
        }
    }

    fun current(id: String): Task? = owner.current()?.takeIf { it.id == id }
    fun cancel(id: String? = owner.current()?.id) {
        val task = id?.let(::current) ?: return
        if (task.engine.cancel()) status = "Canceling…"
    }

    fun report(task: Task, message: String, percent: Int? = null) {
        main.post {
            if (owner.current() === task) {
                status = message
                progress = percent
            }
        }
    }

    fun finish(task: Task, message: String, uri: Uri?) {
        val finishOnMain = {
            if (owner.release(task)) {
                busy = false
                progress = null
                status = message
                if (uri != null) {
                    outputUri = uri
                    if (task.fromShare) recentShare.record(task.url, SystemClock.elapsedRealtime())
                }
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) finishOnMain() else main.post(finishOnMain)
    }
}
