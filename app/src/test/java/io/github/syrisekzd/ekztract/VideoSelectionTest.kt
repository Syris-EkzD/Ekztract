// SPDX-FileCopyrightText: 2026 Syris-EkzD
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.syrisekzd.ekztract

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class VideoSelectionTest {
    @Test fun acceptsResolvedSingleVideo() {
        VideoSelection.requireSingleVideo("""{"id":"one","url":"https://example.com/video.mp4"}""")
    }

    @Test fun rejectsOneOrManyEntryCollections() {
        listOf(
            """{"_type":"playlist","entries":[{"id":"one"}]}""",
            """{"_type":"playlist","entries":[{"id":"one"},{"id":"two"}]}""",
            """{"_type":"multi_video","entries":[{"id":"one"},{"id":"two"}]}""",
            """{"id":"parent","entries":[{"id":"one"}]}""",
            """{"id":"one","url":"https://example.com/video.mp4","playlist_id":"list"}""",
        ).forEach { json ->
            assertThrows(IllegalArgumentException::class.java) { VideoSelection.requireSingleVideo(json) }
        }
    }

    @Test fun rejectsAmbiguousOrMissingMetadata() {
        listOf("{}", "[]", "", """{"id":"one","url":"x"}{"id":"two","url":"y"}""").forEach { json ->
            assertThrows(IllegalArgumentException::class.java) { VideoSelection.requireSingleVideo(json) }
        }
    }

    @Test fun realDownloadCommandRejectsPlaylistEntries() {
        val request = singleVideoRequest("https://example.com/video", File("video.%(ext)s"))
        assertEquals("!playlist_id", request.getOption("--break-match-filters"))
        assertTrue(request.hasOption("--no-playlist"))
        assertEquals("2M", request.getOption("--limit-rate"))
        assertFalse(request.hasOption("--max-downloads"))
    }
}
