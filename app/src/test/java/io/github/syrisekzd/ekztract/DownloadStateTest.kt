// SPDX-FileCopyrightText: 2026 Syris-EkzD
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.syrisekzd.ekztract

import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadStateTest {
    @Test fun ownershipSurvivesCompetingStartAndStaleRelease() {
        val owner = SingleDownloadOwner<Any>()
        val first = Any()
        val second = Any()
        assertTrue(owner.claim(first))
        assertFalse(owner.claim(second))
        assertFalse(owner.release(second))
        assertEquals(first, owner.current())
        assertTrue(owner.release(first))
        assertTrue(owner.claim(second))
    }

    @Test fun simultaneousClaimsHaveOneWinner() {
        val owner = SingleDownloadOwner<Any>()
        val ready = CountDownLatch(2)
        val go = CountDownLatch(1)
        val winners = AtomicInteger()
        val threads = List(2) {
            Thread {
                ready.countDown()
                go.await()
                if (owner.claim(Any())) winners.incrementAndGet()
            }.apply { start() }
        }
        ready.await()
        go.countDown()
        threads.forEach(Thread::join)
        assertEquals(1, winners.get())
    }

    @Test fun cancelBeforeStartOrCompletionExcludesSuccess() {
        val beforeStart = TerminalDecision()
        assertTrue(beforeStart.requestCancel())
        assertFalse(beforeStart.commitSuccess())
        assertEquals(TerminalDecision.State.CANCELED, beforeStart.finishError())

        val nearCompletion = TerminalDecision()
        assertTrue(nearCompletion.requestCancel())
        assertFalse(nearCompletion.commitSuccess())
        assertEquals(TerminalDecision.State.CANCELED, nearCompletion.finishError())
    }

    @Test fun successBeforeCancelExcludesCancellation() {
        val terminal = TerminalDecision()
        assertTrue(terminal.commitSuccess())
        assertFalse(terminal.requestCancel())
        assertEquals(TerminalDecision.State.SUCCESS, terminal.finishError())
    }

    @Test fun cleanupFailureIsReportedTruthfully() {
        val directory = Files.createTempDirectory("ekztract-cleanup").toFile()
        try {
            directory.resolve("video.part").writeText("partial")
            assertFalse(cleanupWork(directory) { false })
            assertTrue(directory.exists())
            val problem = DownloadProblem(true, false, IllegalStateException("Canceled."))
            assertTrue(problem.displayMessage().contains("could not be removed"))
            assertFalse(problem.displayMessage().contains("No partial files remain"))
            assertFalse(cleanupWork(directory) { throw IllegalStateException("delete failed") })
        } finally {
            directory.deleteRecursively()
        }
    }
}
