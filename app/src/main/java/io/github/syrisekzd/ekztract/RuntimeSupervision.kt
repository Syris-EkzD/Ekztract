// SPDX-FileCopyrightText: 2026 Syris-EkzD
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.syrisekzd.ekztract

internal object RuntimeLimits {
    const val MAX_DURATION_MS = 20 * 60_000L
    const val MAX_BYTES = 100_000_000L
    const val RESERVE_BYTES = 64_000_000L
    const val INITIAL_BYTES = 200_000_000L
    const val HEARTBEAT_MS = 1_000L
    const val LEASE_MS = 10_000L
    const val POLL_MS = 500L

    fun exceeded(now: Long, deadline: Long, bytes: Long, free: Long): String? = when {
        now >= deadline -> "Download exceeded the 20-minute limit."
        bytes > MAX_BYTES -> "Download exceeded 100 MB."
        free < RESERVE_BYTES -> "Not enough free storage to continue."
        else -> null
    }
}

/** All timestamps use elapsedRealtime in both processes. Renewals carry the
 * client's send time, not arrival time, so a delayed queue cannot extend a lease.
 * Never renew an expired lease, nor move the absolute deadline. */
internal class WorkerLease(started: Long, val deadline: Long) {
    private var last = started

    @Synchronized fun renew(now: Long, sent: Long): Boolean {
        if (expired(now) || sent <= last || sent > now || now - sent >= RuntimeLimits.LEASE_MS) return false
        last = sent
        return true
    }

    @Synchronized fun expired(now: Long): Boolean =
        now >= deadline || now - last >= RuntimeLimits.LEASE_MS
}

/** This loop runs on its own JVM thread, not the Binder/Handler or Python thread.
 * Sampling is best-effort (not a hard byte cap). Any inability to supervise
 * fails closed. The production stop callback kills only the current process. */
internal fun superviseWorker(
    lease: WorkerLease,
    now: () -> Long,
    bytes: () -> Long,
    free: () -> Long,
    sleep: (Long) -> Unit,
    stop: () -> Unit,
) {
    try {
        while (true) {
            val time = now()
            if (lease.expired(time) || RuntimeLimits.exceeded(time, lease.deadline, bytes(), free()) != null) break
            sleep(RuntimeLimits.POLL_MS)
        }
    } catch (_: Exception) {
        // Interruption or inaccessible storage must not leave an unsupervised writer.
    } finally {
        stop()
    }
}

/** STOP/unbind are best-effort and must never prevent the death check or mask
 * the original recoverable failure. Death confirmation alone permits cleanup. */
internal fun finishRuntimeConnection(
    attempted: Boolean,
    stop: () -> Unit,
    unbind: () -> Unit,
    awaitDeath: () -> Boolean,
): Boolean {
    try {
        if (attempted) stop()
    } catch (_: Exception) {
        // Lease expiry remains effective if STOP failed.
    } finally {
        try { unbind() } catch (_: Exception) { }
    }
    if (!attempted) return true
    return try { awaitDeath() } catch (_: InterruptedException) {
        Thread.currentThread().interrupt()
        false
    } catch (_: Exception) { false }
}
