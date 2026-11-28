// SPDX-FileCopyrightText: 2026 Syris-EkzD
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.syrisekzd.ekztract

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

/** Process-wide owner for the temporary M1 screen; survives Activity recreation. */
internal object DownloadSession {
    private val owner = SingleDownloadOwner<DownloadEngine>()
    private val main = Handler(Looper.getMainLooper())
    var input by mutableStateOf("")
    var status by mutableStateOf("Enter one authorized video URL.")
        private set
    var busy by mutableStateOf(false)
        private set
    var output by mutableStateOf<File?>(null)
        private set

    fun start(context: Context): Boolean {
        val url = input
        try {
            SafeVideoUrl.parse(url)
        } catch (error: IllegalArgumentException) {
            status = error.message ?: "Invalid URL."
            return false
        }
        val engine = DownloadEngine(context.applicationContext)
        if (!owner.claim(engine)) {
            status = "A download is already active."
            return false
        }
        if (!cleanupWork(output?.parentFile)) {
            owner.release(engine)
            status = "Previous temporary video could not be removed."
            return false
        }
        output = null
        busy = true
        status = "Starting…"
        Thread {
            val result = try {
                Result.success(engine.download(url) { message ->
                    main.post { if (owner.current() === engine) status = message }
                })
            } catch (error: Exception) {
                Result.failure(error)
            }
            // All engine work and cleanup has ended before ownership is released.
            main.post {
                if (owner.current() === engine) {
                    result.fold(
                        onSuccess = { file ->
                            output = file
                            status = "Video verified. Preparing playback…"
                        },
                        onFailure = { error ->
                            status = (error as? DownloadProblem)?.displayMessage()
                                ?: "Download failed. Check the link and network, then retry."
                        },
                    )
                    owner.release(engine)
                    busy = false
                }
            }
        }.start()
        return true
    }

    fun cancel() {
        val engine = owner.current() ?: return
        if (engine.cancel()) status = "Canceling…"
    }

    fun playbackStarted(file: File) {
        if (!busy && output == file) status = "Playing downloaded video."
    }

    fun playbackCompleted(file: File) {
        if (!busy && output == file) status = "Playback completed."
    }

    fun playbackFailed(file: File) {
        if (!busy && output == file) status = "The downloaded video could not be played."
    }
}
