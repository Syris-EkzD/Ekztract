// SPDX-FileCopyrightText: 2026 Syris-EkzD
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.syrisekzd.ekztract

import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import java.net.URL

internal object SafeVideoUrl {
    // Exact names only. A suffix match would admit attacker-controlled subdomains.
    private val providers = setOf(
        "facebook.com", "www.facebook.com", "m.facebook.com", "web.facebook.com",
        "mbasic.facebook.com", "fb.watch", "www.fb.watch",
        "instagram.com", "www.instagram.com", "m.instagram.com", "instagr.am",
        "tiktok.com", "www.tiktok.com", "m.tiktok.com", "vm.tiktok.com", "vt.tiktok.com",
        "x.com", "www.x.com", "twitter.com", "www.twitter.com", "mobile.twitter.com", "t.co",
    )

    fun requireProvider(uri: URI) {
        require(uri.host?.lowercase() in providers) { "This provider is unsupported." }
    }

    fun parse(value: String): URI {
        require(value.isNotBlank() && value == value.trim() && value.length <= 2048) {
            "Enter one HTTP(S) URL."
        }
        require(value.none { it.isWhitespace() || it.isISOControl() }) { "Enter one URL only." }
        val uri = try { URI(value) } catch (_: Exception) { throw IllegalArgumentException("Invalid URL.") }
        require(uri.scheme?.lowercase() in setOf("http", "https") && uri.isAbsolute) {
            "Only HTTP(S) links are supported."
        }
        require(uri.rawUserInfo == null && uri.rawFragment == null) { "Credentials and fragments are unsupported." }
        require(uri.port == -1 || uri.port == 80 || uri.port == 443) { "Custom ports are unsupported." }
        val host = uri.host?.lowercase() ?: throw IllegalArgumentException("Invalid host.")
        require(host.length <= 253 && host.contains('.') && host != "localhost" &&
            !host.endsWith(".local") && !host.endsWith(".internal") &&
            host.split('.').all { it.isNotEmpty() && it.length <= 63 &&
                it.first().isLetterOrDigit() && it.last().isLetterOrDigit() &&
                it.all { c -> c.isLetterOrDigit() || c == '-' } }) { "A public host is required." }
        requireProvider(uri)
        return uri
    }

    fun requirePublicHost(uri: URI) {
        val addresses = InetAddress.getAllByName(uri.host)
        require(addresses.isNotEmpty() && addresses.all { address ->
            !address.isAnyLocalAddress && !address.isLoopbackAddress &&
                !address.isLinkLocalAddress && !address.isSiteLocalAddress &&
                !address.isMulticastAddress && address.address.let { bytes ->
                    // IPv6 unique-local and IPv4 carrier-grade NAT are not site-local on every runtime.
                    !((bytes.size == 16 && (bytes[0].toInt() and 0xfe) == 0xfc) ||
                        (bytes.size == 4 && (bytes[0].toInt() and 0xff) == 100 &&
                            (bytes[1].toInt() and 0xc0) == 64))
                }
        }) { "The link resolves to a local or private address." }
    }

    /** Checks the initial redirect chain. Extractors may make further requests that this cannot inspect. */
    fun preflight(input: URI): URI {
        var current = input
        repeat(6) { hop ->
            requirePublicHost(current)
            val connection = (URL(current.toString()).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 10_000
                readTimeout = 10_000
                requestMethod = "GET"
                setRequestProperty("Range", "bytes=0-0")
            }
            try {
                val status = connection.responseCode
                if (status in 300..399) {
                    require(hop < 5) { "Too many redirects." }
                    val location = connection.getHeaderField("Location")
                        ?: throw IllegalArgumentException("Redirect has no destination.")
                    current = parse(current.resolve(location).toString())
                } else {
                    require(status in 200..299) { "The link returned HTTP $status." }
                    return current
                }
            } finally {
                connection.disconnect()
            }
        }
        error("Too many redirects.")
    }
}
