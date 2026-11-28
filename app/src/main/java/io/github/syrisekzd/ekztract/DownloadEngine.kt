// SPDX-FileCopyrightText: 2026 Syris-EkzD
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.syrisekzd.ekztract

import android.content.Context
import android.media.MediaMetadataRetriever
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.util.UUID

internal class DownloadEngine(private val context: Context) {
    @Volatile private var canceled = false
    val wasCanceled: Boolean get() = canceled
    private val processId = UUID.randomUUID().toString()

    fun cancel() {
        canceled = true
        YoutubeDL.getInstance().destroyProcessById(processId)
    }

    /** Blocking call; invoke only on a worker thread. The caller owns the returned cache file. */
    fun download(rawUrl: String, progress: (String) -> Unit): File {
        val input = SafeVideoUrl.parse(rawUrl)
        progress("Checking link…")
        val destination = SafeVideoUrl.preflight(input)
        check(!canceled) { "Canceled." }
        val root = File(context.cacheDir, "m1-downloads")
        check(root.exists() || root.mkdirs()) { "Cannot create temporary storage." }
        root.listFiles()?.forEach { it.deleteRecursively() }
        val work = File(root, UUID.randomUUID().toString())
        check(work.mkdir()) { "Cannot create download directory." }
        try {
            progress("Initializing extractor…")
            YoutubeDL.getInstance().init(context.applicationContext)
            check(!canceled) { "Canceled." }
            val request = YoutubeDLRequest(destination.toString())
                .addOption("--ignore-config")
                .addOption("--no-playlist")
                .addOption("--max-filesize", "100M")
                .addOption("--socket-timeout", 20)
                .addOption("--retries", 1)
                .addOption("--fragment-retries", 1)
                .addOption("--no-cache-dir")
                .addOption("-f", "best[ext=mp4]/best")
                .addOption("-o", File(work, "video.%(ext)s").absolutePath)
            val response = YoutubeDL.getInstance().execute(request, processId) { percent, _, _ ->
                if (!canceled) progress("Downloading ${percent.toInt().coerceIn(0, 100)}%")
            }
            check(!canceled) { "Canceled." }
            check(response.exitCode == 0) { "Extractor failed (exit ${response.exitCode})." }
            val output = work.listFiles()?.singleOrNull { it.isFile && !it.name.endsWith(".part") }
                ?: error("No single completed video was produced.")
            check(output.length() in 1..100_000_000) { "Video is empty or exceeds 100 MB." }
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(output.absolutePath)
                check(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes") {
                    "Output contains no playable video track."
                }
                check((retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0) > 0) {
                    "Video duration could not be verified."
                }
            } finally {
                retriever.release()
            }
            return output
        } catch (error: Exception) {
            work.deleteRecursively()
            throw error
        }
    }
}
