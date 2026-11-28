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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

class MainActivity : ComponentActivity() {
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
                            value = DownloadSession.input,
                            onValueChange = { DownloadSession.input = it },
                            label = { Text("Video URL") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(
                            onClick = { DownloadSession.start(this@MainActivity) },
                            enabled = !DownloadSession.busy,
                        ) { Text("Download") }
                        if (DownloadSession.busy) {
                            Button(onClick = DownloadSession::cancel) { Text("Cancel") }
                        }
                        Text(DownloadSession.status)
                        DownloadSession.output?.let { video ->
                            AndroidView(
                                factory = { context ->
                                    VideoView(context).apply {
                                        setVideoPath(video.absolutePath)
                                        setOnPreparedListener { player ->
                                            DownloadSession.playbackStarted(video)
                                            player.isLooping = false
                                            start()
                                        }
                                        setOnCompletionListener { DownloadSession.playbackCompleted(video) }
                                        setOnErrorListener { _, _, _ ->
                                            DownloadSession.playbackFailed(video)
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
}
