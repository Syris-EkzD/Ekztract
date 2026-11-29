// SPDX-FileCopyrightText: 2026 Syris-EkzD
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.syrisekzd.ekztract

import com.yausername.youtubedl_android.YoutubeDLException
import java.io.File

/** Ownership remains held until the worker has finished cleanup and posted its result. */
internal class SingleDownloadOwner<T : Any> {
    private var active: T? = null

    @Synchronized fun claim(task: T): Boolean {
        if (active != null) return false
        active = task
        return true
    }

    @Synchronized fun current(): T? = active

    @Synchronized fun release(task: T): Boolean {
        if (active !== task) return false
        active = null
        return true
    }
}

internal class RecentShareGuard {
    private var lastUrl: String? = null
    private var lastAt = 0L

    fun isReplay(url: String, now: Long): Boolean = lastUrl == url && now - lastAt in 0 until 60_000L

    fun record(url: String, now: Long) {
        lastUrl = url
        lastAt = now
    }
}

internal class TerminalDecision {
    enum class State { ACTIVE, CANCEL_REQUESTED, COMMITTING, SUCCESS, CANCELED, FAILED }
    private var state = State.ACTIVE

    @Synchronized fun requestCancel(): Boolean {
        if (state != State.ACTIVE) return false
        state = State.CANCEL_REQUESTED
        return true
    }

    @Synchronized fun isCancelRequested(): Boolean = state == State.CANCEL_REQUESTED

    @Synchronized fun commitSuccess(): Boolean {
        if (state != State.ACTIVE) return false
        state = State.SUCCESS
        return true
    }

    /** The commit boundary is before the resolver call, which must never block cancellation callers. */
    fun commitPublication(publish: () -> Boolean): Boolean {
        synchronized(this) {
            if (state != State.ACTIVE) return false
            state = State.COMMITTING
        }
        val succeeded = try { publish() } catch (error: Exception) {
            synchronized(this) { state = State.FAILED }
            throw error
        }
        synchronized(this) { state = if (succeeded) State.SUCCESS else State.FAILED }
        return succeeded
    }

    @Synchronized fun finishError(): State {
        state = when (state) {
            State.CANCEL_REQUESTED -> State.CANCELED
            State.ACTIVE -> State.FAILED
            else -> state
        }
        return state
    }
}

internal fun cleanupWork(directory: File?, delete: (File) -> Boolean = File::deleteRecursively): Boolean {
    if (directory == null) return true
    return try {
        !directory.exists() || (delete(directory) && !directory.exists())
    } catch (_: Exception) {
        false
    }
}

internal class DownloadProblem(
    val canceled: Boolean,
    val cleanupSucceeded: Boolean,
    cause: Exception,
    private val limitReason: String? = null,
    private val stage: DownloadStage? = null,
) : Exception(cause) {
    fun displayMessage(): String {
        val outcome = limitReason ?: if (canceled) "Canceled." else when (val reason = cause) {
            is IllegalArgumentException, is IllegalStateException -> reason.message ?: "Download failed."
            is YoutubeDLException -> {
                if (stage == DownloadStage.VIDEO_INSPECTION && reason.message?.lineSequence()?.any { line ->
                    line.trimStart().startsWith("ERROR:") &&
                        line.contains("No video could be found in this tweet", ignoreCase = true)
                } == true) {
                    "No accessible video found. This video may be restricted or unsupported. Try another public video."
                } else {
                    "${stage?.label ?: "Download"} failed. Check the link and network, then retry."
                }
            }
            else -> "${stage?.label ?: "Download"} failed. Check the link and network, then retry."
        }
        val cleanup = if (cleanupSucceeded) "No partial files remain." else "Temporary files could not be removed."
        return "$outcome $cleanup"
    }
}

internal enum class DownloadStage(val label: String) {
    LINK_CHECK("Link check"), EXTRACTOR_SETUP("Extractor setup"),
    VIDEO_INSPECTION("Video inspection"), MEDIA_TRANSFER("Media transfer"),
    VIDEO_VERIFICATION("Video verification"),
}
