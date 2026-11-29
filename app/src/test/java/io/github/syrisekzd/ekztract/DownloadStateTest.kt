// SPDX-FileCopyrightText: 2026 Syris-EkzD
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.syrisekzd.ekztract

import com.yausername.youtubedl_android.YoutubeDLException
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadStateTest {
    @Test fun recentShareIsNotStartedTwice() {
        val guard = RecentShareGuard()
        assertFalse(guard.isReplay("https://facebook.com/a", 1_000))
        guard.record("https://facebook.com/a", 1_000)
        assertTrue(guard.isReplay("https://facebook.com/a", 2_000))
        assertFalse(guard.isReplay("https://facebook.com/b", 2_000))
        assertFalse(guard.isReplay("https://facebook.com/a", 61_000))
    }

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

    @Test fun publicationCommitAndCancelAreExclusive() {
        val canceled = TerminalDecision()
        assertTrue(canceled.requestCancel())
        var published = false
        assertFalse(canceled.commitPublication { published = true; true })
        assertFalse(published)

        val committed = TerminalDecision()
        assertTrue(committed.commitPublication { published = true; true })
        assertTrue(published)
        assertFalse(committed.requestCancel())
    }

    @Test fun cancelDoesNotWaitForGalleryCommitIo() {
        val terminal = TerminalDecision()
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val worker = Thread {
            assertTrue(terminal.commitPublication {
                entered.countDown()
                release.await()
                true
            })
        }.apply { start() }
        try {
            assertTrue(entered.await(2, java.util.concurrent.TimeUnit.SECONDS))
            val started = System.nanoTime()
            assertFalse(terminal.requestCancel())
            assertTrue((System.nanoTime() - started) < 500_000_000L)
        } finally {
            release.countDown()
            worker.join(2_000)
        }
        assertFalse(worker.isAlive)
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

    @Test fun resourceLimitMessageIsDistinctFromUserCancellation() {
        val problem = DownloadProblem(true, true, IllegalStateException("Canceled."), "Download exceeded 100 MB.")
        assertTrue(problem.displayMessage().startsWith("Download exceeded 100 MB."))
    }

    @Test fun noVideoInspectionErrorHasActionableMessageAndTruthfulCleanup() {
        val error = YoutubeDLException(
            "WARNING: extractor notice\n" +
                "ERROR: [twitter] https://x.com/example/status/123?token=private: " +
                "No video could be found in this tweet\n"
        )
        val message = DownloadProblem(false, false, error, stage = DownloadStage.VIDEO_INSPECTION)
            .displayMessage()
        assertEquals(
            "No accessible video found. This video may be restricted or unsupported. " +
                "Try another public video. Temporary files could not be removed.",
            message,
        )
        assertFalse(message.contains("token=private"))
    }

    @Test fun noVideoMessageDoesNotHideOtherFailures() {
        val noVideo = YoutubeDLException("ERROR: [twitter] 123: No video could be found in this tweet")
        val network = YoutubeDLException("ERROR: [twitter] 123: Unable to download webpage: timed out")
        val unknown = YoutubeDLException("ERROR: [twitter] 123: Unexpected extractor failure")
        val cases = listOf(
            DownloadProblem(false, true, noVideo, stage = DownloadStage.MEDIA_TRANSFER) to "Media transfer failed.",
            DownloadProblem(false, true, network, stage = DownloadStage.VIDEO_INSPECTION) to "Video inspection failed.",
            DownloadProblem(false, true, unknown, stage = DownloadStage.VIDEO_INSPECTION) to "Video inspection failed.",
            DownloadProblem(false, true, Exception("No video could be found in this tweet"),
                stage = DownloadStage.VIDEO_INSPECTION) to "Video inspection failed.",
            DownloadProblem(false, true, YoutubeDLException("WARNING: No video could be found in this tweet"),
                stage = DownloadStage.VIDEO_INSPECTION) to "Video inspection failed.",
            DownloadProblem(true, true, noVideo, stage = DownloadStage.VIDEO_INSPECTION) to "Canceled.",
            DownloadProblem(true, true, noVideo, "Download exceeded 100 MB.",
                DownloadStage.VIDEO_INSPECTION) to "Download exceeded 100 MB.",
        )
        cases.forEach { (problem, prefix) ->
            assertTrue(problem.displayMessage(), problem.displayMessage().startsWith(prefix))
            assertFalse(problem.displayMessage().contains("123"))
        }
    }
}
