// SPDX-FileCopyrightText: 2026 Syris-EkzD
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.syrisekzd.ekztract

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.safeDrawingPadding

class MainActivity : ComponentActivity() {
    private val notificationState = mutableStateOf(true)
    private val requestNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        refreshNotifications()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        refreshNotifications()
        if (savedInstanceState == null) receiveShare(intent)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text("Ekztract", style = MaterialTheme.typography.headlineMedium)
                        Text("Share a supported video link to start downloading immediately.")
                        OutlinedTextField(
                            value = DownloadSession.input,
                            onValueChange = { DownloadSession.input = it },
                            label = { Text("Paste a video URL") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(
                            onClick = { DownloadSession.start(this@MainActivity, DownloadSession.input) },
                            enabled = !DownloadSession.busy,
                        ) { Text("Download pasted link") }
                        if (DownloadSession.busy) {
                            Button(onClick = { DownloadSession.cancel() }) { Text("Cancel download") }
                            DownloadSession.progress?.let { LinearProgressIndicator(progress = { it / 100f }, modifier = Modifier.fillMaxWidth()) }
                        }
                        Text(DownloadSession.status)
                        if (!notificationState.value) {
                            Text("Notifications are hidden. Keep this screen open to check status or cancel; Android still manages the background task.")
                            Button(onClick = { openNotificationSettings() }) { Text("Notification settings") }
                        }
                        DownloadSession.outputUri?.let { uri ->
                            Button(onClick = {
                                startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, contentResolver.getType(uri) ?: "video/*")
                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                            }) { Text("Open saved video") }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receiveShare(intent)
    }

    override fun onResume() {
        super.onResume()
        refreshNotifications()
    }

    private fun receiveShare(incoming: Intent?) {
        if (incoming?.action != Intent.ACTION_SEND) return
        // Consume before any asynchronous work, including a failed service start.
        setIntent(Intent(Intent.ACTION_MAIN))
        val url = try { ShareIntake.fromIntent(incoming) }
        catch (error: RuntimeException) {
            DownloadSession.showInputError(error.message ?: "Invalid share.")
            return
        }
        if (DownloadSession.start(this, url, fromShare = true)) finish()
    }

    private fun refreshNotifications() {
        val manager = getSystemService(NotificationManager::class.java)
        notificationState.value = manager.areNotificationsEnabled() &&
            (manager.getNotificationChannel("downloads")?.importance != NotificationManager.IMPORTANCE_NONE)
    }

    private fun openNotificationSettings() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
        }
    }
}
