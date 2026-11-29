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

import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType

class MainActivity : ComponentActivity() {
    private val notificationState = mutableStateOf(true)
    private val requestNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        refreshNotifications()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        refreshNotifications()
        if (savedInstanceState == null) receiveShare(intent)
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) EkztractDark else EkztractLight) {
                Surface(Modifier.fillMaxSize()) {
                    DownloadScreen(
                        notificationsVisible = notificationState.value,
                        onDownload = { DownloadSession.start(this@MainActivity, DownloadSession.input) },
                        onNotificationSettings = ::openNotificationSettings,
                        onOpenSaved = {
                            DownloadSession.outputUri?.let { uri ->
                                startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, contentResolver.getType(uri) ?: "video/*")
                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                            }
                        },
                    )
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

private val EkztractLight = lightColorScheme(
    primary = Color(0xFFA00050),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD9E8),
    onPrimaryContainer = Color(0xFF420020),
    background = Color(0xFFFFF8FA),
    onBackground = Color(0xFF21191D),
    surface = Color(0xFFFFF8FA),
    onSurface = Color(0xFF21191D),
    surfaceVariant = Color(0xFFF1DFE5),
    onSurfaceVariant = Color(0xFF51434A),
    surfaceContainerLow = Color(0xFFF9EFF3),
    outline = Color(0xFF84737C),
)

private val EkztractDark = darkColorScheme(
    primary = Color(0xFFFF9CCD),
    onPrimary = Color(0xFF53002A),
    primaryContainer = Color(0xFF79003D),
    onPrimaryContainer = Color(0xFFFFD9E8),
    background = Color(0xFF121012),
    onBackground = Color(0xFFF3E4EB),
    surface = Color(0xFF121012),
    onSurface = Color(0xFFF3E4EB),
    surfaceVariant = Color(0xFF3C3037),
    onSurfaceVariant = Color(0xFFE1CDD6),
    surfaceContainerLow = Color(0xFF211B20),
    outline = Color(0xFFA895A0),
)

@Composable
private fun DownloadScreen(
    notificationsVisible: Boolean,
    onDownload: () -> Unit,
    onNotificationSettings: () -> Unit,
    onOpenSaved: () -> Unit,
) {
    val focus = LocalFocusManager.current
    val busy = DownloadSession.busy
    Box(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth()
                .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_launcher),
                    contentDescription = null,
                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Ekztract",
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        "Save videos to your device",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Download a video",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    "Share a video directly to Ekztract to start automatically, or paste its link below.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = DownloadSession.input,
                    onValueChange = { DownloadSession.input = it },
                    label = { Text("Video URL") },
                    placeholder = { Text("https://…") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = if (DownloadSession.input.isNotEmpty()) {
                        {
                            TextButton(
                                onClick = { DownloadSession.input = "" },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text("Clear") }
                        }
                    } else null,
                )
                Button(
                    onClick = {
                        focus.clearFocus()
                        onDownload()
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                ) { Text("Download video") }
                Text(
                    "Link targets: Facebook, Instagram, TikTok and X. Use an accessible video you have permission to save.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        if (busy) "Download in progress" else "Download status",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        DownloadSession.status,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    if (busy) {
                        val percent = DownloadSession.progress
                        if (percent == null) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        } else {
                            LinearProgressIndicator(
                                progress = { percent.coerceIn(0, 100) / 100f },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                "${percent.coerceIn(0, 100)}%",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                        OutlinedButton(
                            onClick = { DownloadSession.cancel() },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) { Text("Cancel download") }
                    }
                    // A previous output may coexist with a later input error.
                    // Do not classify the current status as success from its URI.
                    if (DownloadSession.outputUri != null) {
                        Button(
                            onClick = onOpenSaved,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) { Text("Open last saved video") }
                    }
                }
            }

            if (!notificationsVisible) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Notifications are hidden", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Keep this screen open to check status or cancel; Android still manages the background task.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        OutlinedButton(
                            onClick = onNotificationSettings,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) { Text("Notification settings") }
                    }
                }
            }
        }
    }
}
