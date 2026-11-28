// SPDX-FileCopyrightText: 2026 Syris-EkzD
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.syrisekzd.ekztract

import android.os.Bundle
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File

class MainActivity : ComponentActivity() {
    private var input by mutableStateOf("")
    private var status by mutableStateOf("Enter one authorized video URL.")
    private var busy by mutableStateOf(false)
    private var output by mutableStateOf<File?>(null)
    private var engine: DownloadEngine? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text("Ekztract M1 test", style = MaterialTheme.typography.headlineMedium)
                        OutlinedTextField(
                            value = input,
                            onValueChange = { input = it },
                            label = { Text("Video URL") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(onClick = ::startDownload, enabled = !busy) { Text("Download") }
                        if (busy) {
                            Button(onClick = {
                                status = "Canceling…"
                                engine?.cancel()
                            }) { Text("Cancel") }
                        }
                        Text(status)
                        output?.let { video ->
                            AndroidView(
                                factory = { context ->
                                    VideoView(context).apply {
                                        setVideoPath(video.absolutePath)
                                        setOnPreparedListener { player ->
                                            status = "Playing downloaded video."
                                            player.isLooping = false
                                            start()
                                        }
                                        setOnCompletionListener { status = "Playback completed." }
                                        setOnErrorListener { _, _, _ ->
                                            status = "The downloaded video could not be played."
                                            true
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().height(240.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    private fun startDownload() {
        val url = input
        try {
            SafeVideoUrl.parse(url)
        } catch (error: IllegalArgumentException) {
            status = error.message ?: "Invalid URL."
            return
        }
        output?.parentFile?.deleteRecursively()
        output = null
        val task = DownloadEngine(this)
        engine = task
        busy = true
        status = "Starting…"
        Thread {
            try {
                val file = task.download(url) { message ->
                    runOnUiThread { if (engine === task) status = message }
                }
                runOnUiThread {
                    if (engine === task) {
                        output = file
                        status = "Video verified. Preparing playback…"
                    }
                }
            } catch (error: Exception) {
                runOnUiThread {
                    if (engine === task) {
                        val step = status
                        status = if (task.wasCanceled) {
                            "Canceled. Temporary files removed."
                        } else when (error) {
                            is IllegalArgumentException, is IllegalStateException -> error.message ?: "Download failed."
                            else -> "Failed during $step (${error.javaClass.simpleName}). Check link and network."
                        }
                    }
                }
            } finally {
                runOnUiThread {
                    if (engine === task) {
                        busy = false
                        engine = null
                    }
                }
            }
        }.start()
    }

    override fun onDestroy() {
        engine?.cancel()
        engine = null
        super.onDestroy()
    }
}
