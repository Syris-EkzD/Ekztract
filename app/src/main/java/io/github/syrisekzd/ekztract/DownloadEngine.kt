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
    private val terminal = TerminalDecision()
    private val processId = UUID.randomUUID().toString()
    @Volatile private var worker: Thread? = null

    /** Returns false once success/failure has already won the terminal decision. */
    fun cancel(): Boolean {
        if (!terminal.requestCancel()) return false
        YoutubeDL.getInstance().destroyProcessById(processId)
        worker?.interrupt() // Also covers cancellation before the wrapper registers its process ID.
        return true
    }

    private fun checkActive() = check(!terminal.isCancelRequested()) { "Canceled." }

    /** Blocking call; invoke only on a worker thread. The session owns the returned cache file. */
    fun download(rawUrl: String, progress: (String) -> Unit): File {
        worker = Thread.currentThread()
        var work: File? = null
        try {
            checkActive()
            val input = SafeVideoUrl.parse(rawUrl)
            progress("Checking link…")
            val destination = SafeVideoUrl.preflight(input)
            checkActive()
            progress("Initializing extractor…")
            YoutubeDL.getInstance().init(context.applicationContext)
            checkActive()

            // -J emits one object for the input URL, including a collection envelope.
            // Flat extraction plus a two-entry limit prevents traversing a large playlist.
            progress("Checking video selection…")
            val metadata = YoutubeDLRequest(destination.toString())
                .addOption("--ignore-config")
                .addOption("--no-playlist")
                .addOption("--dump-single-json")
                .addOption("--flat-playlist")
                .addOption("--playlist-end", 2)
                .addOption("--simulate")
                .addOption("--socket-timeout", 20)
                .addOption("--retries", 1)
                .addOption("--no-cache-dir")
            val info = YoutubeDL.getInstance().execute(metadata, processId)
            check(info.exitCode == 0) { "Extractor could not inspect the link." }
            checkActive()
            VideoSelection.requireSingleVideo(info.out)
            checkActive()

            val root = File(context.cacheDir, "m1-downloads")
            check(root.exists() || root.mkdirs()) { "Cannot create temporary storage." }
            work = File(root, UUID.randomUUID().toString())
            check(work.mkdir()) { "Cannot create download directory." }
            val request = singleVideoRequest(destination.toString(), File(work, "video.%(ext)s"))
            checkActive()
            val response = YoutubeDL.getInstance().execute(request, processId) { percent, _, _ ->
                if (!terminal.isCancelRequested()) progress("Downloading ${percent.toInt().coerceIn(0, 100)}%")
            }
            checkActive()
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
            check(terminal.commitSuccess()) { "Canceled." }
            return output
        } catch (error: Exception) {
            val cleaned = cleanupWork(work)
            val canceled = terminal.finishError() == TerminalDecision.State.CANCELED
            throw DownloadProblem(canceled, cleaned, error)
        } finally {
            worker = null
        }
    }
}

/** Rechecks the one-video rule when yt-dlp processes the URL for real. */
internal fun singleVideoRequest(url: String, output: File): YoutubeDLRequest = YoutubeDLRequest(url)
    .addOption("--ignore-config")
    .addOption("--no-playlist")
    .addOption("--break-match-filters", "!playlist_id")
    .addOption("--max-filesize", "100M")
    .addOption("--socket-timeout", 20)
    .addOption("--retries", 1)
    .addOption("--fragment-retries", 1)
    .addOption("--no-cache-dir")
    .addOption("-f", "best[ext=mp4]/best")
    .addOption("-o", output.absolutePath)
