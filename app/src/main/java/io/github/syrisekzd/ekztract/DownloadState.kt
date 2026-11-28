// SPDX-FileCopyrightText: 2026 Syris-EkzD
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.syrisekzd.ekztract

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
    enum class State { ACTIVE, CANCEL_REQUESTED, SUCCESS, CANCELED, FAILED }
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

    /** Serialize the irreversible MediaStore visibility change with cancellation. */
    @Synchronized fun commitPublication(publish: () -> Boolean): Boolean {
        if (state != State.ACTIVE) return false
        if (!publish()) return false
        state = State.SUCCESS
        return true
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
) : Exception(cause) {
    fun displayMessage(): String {
        val outcome = limitReason ?: if (canceled) "Canceled." else when (val reason = cause) {
            is IllegalArgumentException, is IllegalStateException -> reason.message ?: "Download failed."
            else -> "Download failed. Check the link and network, then retry."
        }
        val cleanup = if (cleanupSucceeded) "No partial files remain." else "Temporary files could not be removed."
        return "$outcome $cleanup"
    }
}
