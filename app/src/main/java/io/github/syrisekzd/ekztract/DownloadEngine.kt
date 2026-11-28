// SPDX-FileCopyrightText: 2026 Syris-EkzD
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.syrisekzd.ekztract

import android.content.Context
import android.media.MediaMetadataRetriever
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.util.UUID
import android.os.StatFs
import android.os.SystemClock

internal class DownloadEngine(private val context: Context) {
    private val terminal = TerminalDecision()
    private val processId = UUID.randomUUID().toString()
    @Volatile private var work: File? = null
    @Volatile private var watching = false
    @Volatile private var limitReason: String? = null

    /** Returns false once success/failure has already won the terminal decision. */
    fun cancel(): Boolean {
        if (!terminal.requestCancel()) return false
        YoutubeDL.getInstance().destroyProcessById(processId)
        return true
    }

    fun checkActive() = check(!terminal.isCancelRequested()) { "Canceled." }
    fun isCanceled() = terminal.isCancelRequested()
    fun commitPublication(publish: () -> Boolean) = terminal.commitPublication(publish)

    /** Blocking call; invoke only on a worker thread. The session owns the returned cache file. */
    fun download(rawUrl: String, progress: (String, Int?) -> Unit): File {
        val started = SystemClock.elapsedRealtime()
        val watchdog = Thread {
            while (watching) {
                try {
                    val elapsed = SystemClock.elapsedRealtime() - started
                    val bytes = work?.walkTopDown()?.filter(File::isFile)?.sumOf(File::length) ?: 0L
                    limitReason = when {
                        elapsed > 20 * 60_000L -> "Download exceeded the 20-minute limit."
                        bytes > 100_000_000L -> "Download exceeded 100 MB."
                        StatFs(context.cacheDir.absolutePath).availableBytes < 64_000_000L -> "Not enough free storage to continue."
                        else -> limitReason
                    }
                    if (limitReason != null) cancel()
                } catch (_: Exception) {
                    limitReason = "Storage could not be monitored."
                    cancel()
                }
                if (terminal.isCancelRequested()) YoutubeDL.getInstance().destroyProcessById(processId)
                try { Thread.sleep(500) } catch (_: InterruptedException) { break }
            }
        }
        try {
            checkActive()
            check(StatFs(context.cacheDir.absolutePath).availableBytes >= 200_000_000L) {
                "At least 200 MB of free space is required."
            }
            watching = true
            watchdog.start()
            val input = SafeVideoUrl.parse(rawUrl)
            progress("Checking link…", null)
            val destination = SafeVideoUrl.preflight(input)
            checkActive()
            progress("Initializing extractor…", null)
            YoutubeDL.getInstance().init(context.applicationContext)
            checkActive()

            // -J emits one object for the input URL, including a collection envelope.
            // Flat extraction plus a two-entry limit prevents traversing a large playlist.
            progress("Checking video selection…", null)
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
            check(info.out.length <= 1_000_000) { "Video metadata is too large." }
            checkActive()
            VideoSelection.requireSingleVideo(info.out)
            checkActive()

            val root = File(context.cacheDir, "m1-downloads")
            check(root.exists() || root.mkdirs()) { "Cannot create temporary storage." }
            work = File(root, UUID.randomUUID().toString())
            check(work!!.mkdir()) { "Cannot create download directory." }
            val request = singleVideoRequest(destination.toString(), File(work, "video.%(ext)s"))
            checkActive()
            val response = YoutubeDL.getInstance().execute(request, processId) { percent, _, _ ->
                if (!terminal.isCancelRequested()) {
                    val value = percent.toInt().takeIf { percent.isFinite() && it in 0..100 }
                    progress(if (value == null) "Downloading…" else "Downloading $value%", value)
                }
            }
            checkActive()
            check(response.exitCode == 0) { "Extractor failed (exit ${response.exitCode})." }
            val output = work!!.listFiles()?.singleOrNull { it.isFile && !it.name.endsWith(".part") }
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
            val cleaned = cleanupWork(work)
            val canceled = terminal.finishError() == TerminalDecision.State.CANCELED
            throw DownloadProblem(canceled, cleaned, error, limitReason)
        } finally {
            watching = false
            watchdog.interrupt()
            if (watchdog.isAlive) try { watchdog.join(1500) } catch (_: InterruptedException) { }
        }
    }
}

/** Rechecks the one-video rule when yt-dlp processes the URL for real. */
internal fun singleVideoRequest(url: String, output: File): YoutubeDLRequest = YoutubeDLRequest(url)
    .addOption("--ignore-config")
    .addOption("--no-playlist")
    .addOption("--break-match-filters", "!playlist_id")
    .addOption("--max-filesize", "100M")
    .addOption("--limit-rate", "2M")
    .addOption("--socket-timeout", 20)
    .addOption("--retries", 1)
    .addOption("--fragment-retries", 1)
    .addOption("--no-cache-dir")
    .addOption("-f", "best[ext=mp4]/best")
    .addOption("-o", output.absolutePath)
