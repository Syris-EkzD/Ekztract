// SPDX-FileCopyrightText: 2026 Syris-EkzD
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.syrisekzd.ekztract

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SafeVideoUrlTest {
    @Test fun acceptsSinglePublicHttpsUrl() {
        assertEquals("www.facebook.com", SafeVideoUrl.parse("https://www.facebook.com/watch?v=1").host)
    }

    @Test fun rejectsAmbiguousOrUnsafeInput() {
        listOf(
            "", " https://example.com", "https://example.com\nhttps://example.org",
            "file:///etc/passwd", "https://user:pass@example.com/", "https://localhost/a",
            "https://127.0.0.1/a#part", "https://example.local/a", "https://example.com:8080/a",
            "https://example.com@127.0.0.1/a", "https://facebook.com.evil.example/watch",
            "https://evil.example/facebook.com/watch", "https://example.com/watch",
        ).forEach { value -> assertThrows(IllegalArgumentException::class.java) { SafeVideoUrl.parse(value) } }
    }

    @Test fun rejectsPrivateDnsResults() {
        assertThrows(IllegalArgumentException::class.java) {
            SafeVideoUrl.requirePublicHost(SafeVideoUrl.parse("http://127.0.0.1/video.mp4"))
        }
    }
}
