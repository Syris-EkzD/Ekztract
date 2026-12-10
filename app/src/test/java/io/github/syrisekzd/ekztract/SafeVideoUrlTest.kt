// SPDX-FileCopyrightText: 2026 Syris-EkzD
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.syrisekzd.ekztract

import java.net.InetAddress
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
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
            "http://facebook.com/a", "https://facebook.com:80/a", "http://facebook.com:443/a",
            "file:///etc/passwd", "https://user:pass@example.com/", "https://localhost/a",
            "https://127.0.0.1/a#part", "https://example.local/a", "https://example.com:8080/a",
            "https://example.com@127.0.0.1/a", "https://facebook.com.evil.example/watch",
            "https://evil.example/facebook.com/watch", "https://example.com/watch",
        ).forEach { value -> assertThrows(IllegalArgumentException::class.java) { SafeVideoUrl.parse(value) } }
    }

    @Test fun rejectsPrivateDnsResults() {
        val uri = SafeVideoUrl.parse("https://facebook.com/video")
        val public = InetAddress.getByName("8.8.8.8")
        for (value in listOf("127.0.0.1", "10.0.0.1", "100.64.0.1", "192.0.2.1",
            "169.254.1.1", "::ffff:127.0.0.1", "fc00::1", "2001:db8::1", "ff02::1",
            "192.88.99.1", "::ffff:192.88.99.1", "192.0.0.9", "192.0.0.10",
            "2001:1::1", "2002::1", "3fff:ffff::1")) {
            assertThrows(IllegalArgumentException::class.java) {
                SafeVideoUrl.requirePublicHost(uri) { arrayOf(public, InetAddress.getByName(value)) }
            }
        }
        SafeVideoUrl.requirePublicHost(uri) { arrayOf(public, InetAddress.getByName("2606:4700::1111")) }
    }

    @Test fun preflightRejectsDowngradeBeforeOpeningIt() {
        val opened = mutableListOf<URI>()
        val input = SafeVideoUrl.parse("https://facebook.com/a")
        val public = InetAddress.getByName("8.8.8.8")
        fun connection(uri: URI, location: String?): HttpURLConnection =
            object : HttpURLConnection(URL(uri.toString())) {
                override fun connect() {}
                override fun disconnect() {}
                override fun usingProxy() = false
                override fun getResponseCode() = if (location == null) 200 else 302
                override fun getHeaderField(name: String?) = if (name == "Location") location else null
            }
        assertThrows(IllegalArgumentException::class.java) {
            SafeVideoUrl.preflight(input, { arrayOf(public) }) {
                opened.add(it)
                connection(it, "http://facebook.com/b")
            }
        }
        assertEquals(listOf(input), opened)
        opened.clear()
        val result = SafeVideoUrl.preflight(input, { arrayOf(public) }) {
            opened.add(it)
            connection(it, if (it == input) "/b" else null)
        }
        assertEquals(URI("https://facebook.com/b"), result)
        assertEquals(2, opened.size)
    }
}
