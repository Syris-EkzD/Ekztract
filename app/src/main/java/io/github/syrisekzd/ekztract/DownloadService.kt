// SPDX-FileCopyrightText: 2026 Syris-EkzD
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.syrisekzd.ekztract

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.IBinder
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.io.File

class DownloadService : Service() {
    companion object {
        const val TASK_ID = "task_id"
        private const val CHANNEL = "downloads"
        private const val NOTIFICATION_ID = 21
    }

    private lateinit var notifications: NotificationManager
    private var task: DownloadSession.Task? = null
    private var lastUpdate = 0L
    private val main = Handler(Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        notifications = getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(NotificationChannel(CHANNEL, "Video downloads", NotificationManager.IMPORTANCE_LOW))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val claimed = intent?.getStringExtra(TASK_ID)?.let(DownloadSession::current)
        if (claimed == null || task != null) {
            if (task == null) stopSelf(startId)
            return START_NOT_STICKY
        }
        task = claimed
        try {
            startForeground(NOTIFICATION_ID, notification(claimed, "Starting…", null), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } catch (_: RuntimeException) {
            task = null
            stopSelf(startId)
            DownloadSession.finish(claimed, "Background download could not start.", null)
            return START_NOT_STICKY
        }
        try {
            Thread {
                var file: File? = null
                var saved: Uri? = null
                var message: String
                try {
                    check(recoverOldWork()) { "Old temporary files could not be removed." }
                    check(MediaPublisher(this).recover()) { "Old pending gallery files could not be removed." }
                    file = claimed.engine.download(claimed.url) { state, percent ->
                        DownloadSession.report(claimed, state, percent)
                        update(claimed, state, percent)
                    }
                    saved = MediaPublisher(this).publish(file, claimed.engine) { state ->
                        DownloadSession.report(claimed, state)
                        update(claimed, state, null)
                    }
                    message = "Saved to Movies/Ekztract."
                } catch (error: Exception) {
                    message = when (error) {
                        is DownloadProblem -> error.displayMessage()
                        is PublicationProblem -> {
                            val suffix = if (error.cleanupSucceeded) "No gallery partial remains." else "Pending gallery file could not be removed."
                            "${if (error.canceled) "Canceled." else "Save failed."} $suffix"
                        }
                        else -> error.message?.takeIf { error is IllegalStateException || error is IllegalArgumentException }
                            ?: "Download failed. Check the link and available space."
                    }
                }
                val cleaned = cleanupWork(file?.parentFile)
                if (!cleaned) message += " Temporary files could not be removed."
                val resultMessage = message
                val resultUri = saved
                main.post {
                    if (task === claimed) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        if (resultUri != null) completeNotification(resultUri) else failedNotification(resultMessage)
                        task = null
                        stopSelf(startId)
                        DownloadSession.finish(claimed, resultMessage, resultUri)
                    }
                }
            }.start()
        } catch (_: RuntimeException) {
            DownloadSession.cancel(claimed.id)
            stopForeground(STOP_FOREGROUND_REMOVE)
            task = null
            stopSelf(startId)
            DownloadSession.finish(claimed, "Download worker could not start.", null)
        }
        return START_NOT_STICKY
    }

    private fun recoverOldWork(): Boolean = RuntimeFiles.exclusive(this) {
        val root = File(cacheDir, "m1-downloads")
        val entries = root.listFiles() ?: return@exclusive !root.exists()
        entries.size <= 100 && entries.all { it.isDirectory && cleanupWork(it) }
    } ?: false

    private fun cancelIntent(task: DownloadSession.Task): PendingIntent {
        val intent = Intent(this, CancelDownloadReceiver::class.java)
            .setData(Uri.parse("ekztract://cancel/${task.id}"))
            .putExtra(TASK_ID, task.id)
        return PendingIntent.getBroadcast(this, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun notification(task: DownloadSession.Task, state: String, percent: Int?): Notification {
        val builder = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Ekztract download")
            .setContentText(state)
            .setOngoing(true)
            .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            .addAction(Notification.Action.Builder(null, "Cancel", cancelIntent(task)).build())
        if (percent == null) builder.setProgress(0, 0, true) else builder.setProgress(100, percent, false)
        return builder.build()
    }

    private fun update(task: DownloadSession.Task, state: String, percent: Int?) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastUpdate < 500) return
        lastUpdate = now
        try { notifications.notify(NOTIFICATION_ID, notification(task, state, percent)) }
        catch (_: SecurityException) { /* Foreground service remains in the system task manager. */ }
    }

    private fun completeNotification(uri: Uri) {
        val open = Intent(Intent.ACTION_VIEW).setDataAndType(uri, contentResolver.getType(uri) ?: "video/*")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val pending = PendingIntent.getActivity(this, 1, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        try {
            notifications.notify(NOTIFICATION_ID, Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("Video saved")
                .setContentText("Open in Gallery")
                .setAutoCancel(true)
                .setContentIntent(pending)
                .build())
        } catch (_: SecurityException) { }
    }

    private fun failedNotification(message: String) {
        try {
            notifications.notify(NOTIFICATION_ID, Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setContentTitle("Ekztract download stopped")
                .setContentText(message)
                .setAutoCancel(true)
                .build())
        } catch (_: SecurityException) { }
    }

    override fun onDestroy() {
        task?.let { DownloadSession.cancel(it.id) }
        super.onDestroy()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        task?.let {
            DownloadSession.cancel(it.id)
            DownloadSession.report(it, "Android stopped the background download.")
        }
        stopSelf(startId)
    }
}

/** Explicit, non-exported receiver; task ID must match the active task. */
class CancelDownloadReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        intent.getStringExtra(DownloadService.TASK_ID)?.let(DownloadSession::cancel)
    }
}
