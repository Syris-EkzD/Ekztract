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

    @Test fun acceptsRepresentativeFormatsAndHttpHeaders() {
        VideoSelection.requireSingleVideo(
            """{"id":"one","_type":"video","formats":[{"url":"https://example.com/video.mp4","http_headers":{"User-Agent":"example"}}],"playlist":null}""",
        )
    }

    @Test fun rejectsExcessiveNestingBeforeTreeConstruction() {
        fun nested(arrays: Int) = """{"id":"one","url":"x","extra":""" +
            "[".repeat(arrays) + "0" + "]".repeat(arrays) + "}"
        // The root counts as one nesting level.
        VideoSelection.requireSingleVideo(nested(63))
        val objectNest = """{"id":"one","url":"x","extra":""" +
            """{"value":""".repeat(2_000) + "0" + "}".repeat(2_000) + "}"
        listOf(nested(64), nested(2_000), objectNest).forEach { json ->
            val error = assertThrows(IllegalArgumentException::class.java) {
                VideoSelection.requireSingleVideo(json)
            }
            assertEquals("Video metadata could not be verified.", error.message)
        }
    }

    @Test fun rejectsOversizedDocumentAndConstrainedTokens() {
        val prefix = """{"id":"one","url":"x","extra":"""
        val oversizedDocument = prefix + "\"" + "x".repeat(1_000_000) + "\"}"
        val oversizedNumber = prefix + "9".repeat(1_001) + "}"
        val oversizedName = """{"id":"one","url":"x","""" + "x".repeat(65_537) + """":0}"""
        val documentError = assertThrows(IllegalArgumentException::class.java) {
            VideoSelection.requireSingleVideo(oversizedDocument)
        }
        assertEquals("Video metadata is too large.", documentError.message)
        listOf(oversizedNumber, oversizedName).forEach { json ->
            assertThrows(IllegalArgumentException::class.java) {
                VideoSelection.requireSingleVideo(json)
            }
        }
    }

    @Test fun rejectsMalformedMetadata() {
        assertThrows(IllegalArgumentException::class.java) {
            VideoSelection.requireSingleVideo("""{"id":"one","url":"x","extra":[}""")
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
