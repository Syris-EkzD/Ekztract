// SPDX-FileCopyrightText: 2026 Syris-EkzD
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.syrisekzd.ekztract

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ShareIntakeTest {
    @Test fun extractsCaptionedSingleLink() {
        assertEquals("https://www.facebook.com/watch?v=123", ShareIntake.extract("See this video: https://www.facebook.com/watch?v=123"))
        assertEquals("https://vm.tiktok.com/abcd", ShareIntake.extract("https://vm.tiktok.com/abcd."))
    }

    @Test fun rejectsAmbiguousAndUnsupportedText() {
        listOf(
            "http://facebook.com/a", "https://facebook.com/a http://x.com/b",
            "http://facebook.com/a https://x.com/b", "https://facebook.com/a,http://x.com/b",
            "No link", "https://facebook.com/a https://x.com/b",
            "https://facebook.com/a,https://x.com/b", "https://facebook.com/a file://local",
            "https://evil.example/video", "https://facebook.com.evil.example/video",
            "https://facebook.com/a\u0000", "a".repeat(8193),
        ).forEach { text ->
            assertThrows(IllegalArgumentException::class.java) { ShareIntake.extract(text) }
        }
    }
}
