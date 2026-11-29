// SPDX-FileCopyrightText: 2026 Syris-EkzD
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.syrisekzd.ekztract

import android.content.Context
import android.media.MediaMetadataRetriever
import java.io.File
import java.util.UUID
import android.os.StatFs
import android.os.SystemClock

internal class DownloadEngine(private val context: Context) {
    private val terminal = TerminalDecision()
    private val processId = UUID.randomUUID().toString()
    private val runtime = RuntimeClient(context, processId)
    @Volatile private var work: File? = null
    @Volatile private var watching = false
    @Volatile private var limitReason: String? = null

    /** Returns false once success/failure has already won the terminal decision. */
    fun cancel(): Boolean {
        // RuntimeClient observes cancellation off the caller thread.
        return terminal.requestCancel()
    }

    fun checkActive() = check(!terminal.isCancelRequested()) { "Canceled." }
    fun isCanceled() = terminal.isCancelRequested()
    fun commitPublication(publish: () -> Boolean) = terminal.commitPublication(publish)

    /** Blocking call; invoke only on a worker thread. The session owns the returned cache file. */
    fun download(rawUrl: String, progress: (String, Int?) -> Unit): File {
        var stage = DownloadStage.LINK_CHECK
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
            stage = DownloadStage.EXTRACTOR_SETUP
            val root = File(context.cacheDir, "m1-downloads")
            check(root.exists() || root.mkdirs()) { "Cannot create temporary storage." }
            work = File(root, processId)
            check(work!!.mkdir()) { "Cannot create download directory." }
            runtime.run(destination.toString(), ::checkActive) { next, percent ->
                stage = next
                if (!terminal.isCancelRequested()) {
                    val message = when (next) {
                        DownloadStage.VIDEO_INSPECTION -> "Checking video selection…"
                        DownloadStage.MEDIA_TRANSFER -> if (percent == null) "Downloading…" else "Downloading $percent%"
                        else -> "Initializing extractor…"
                    }
                    progress(message, percent)
                }
            }
            check(runtime.safeToClean) { "Extractor worker termination could not be confirmed." }
            checkActive()
            val output = work!!.listFiles()?.singleOrNull { it.isFile && !it.name.endsWith(".part") }
                ?: error("No single completed video was produced.")
            stage = DownloadStage.VIDEO_VERIFICATION
            check(output.length() in 1..100_000_000) { "Video is empty or exceeds 100 MB." }
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(output.absolutePath)
                check(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes") {
                    "Output contains no playable video track."
                }
                check(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes") {
                    "Output contains no audio track."
                }
                check((retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0) > 0) {
                    "Video duration could not be verified."
                }
            } finally {
                retriever.release()
            }
            return output
        } catch (error: Exception) {
            val cleaned = runtime.safeToClean && cleanupWork(work)
            val canceled = terminal.finishError() == TerminalDecision.State.CANCELED
            throw DownloadProblem(canceled, cleaned, error, limitReason, stage)
        } finally {
            watching = false
            watchdog.interrupt()
            if (watchdog.isAlive) try { watchdog.join(1500) } catch (_: InterruptedException) { }
        }
    }
}

