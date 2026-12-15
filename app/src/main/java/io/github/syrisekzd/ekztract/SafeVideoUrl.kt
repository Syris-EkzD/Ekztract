// SPDX-FileCopyrightText: 2026 Syris-EkzD
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.syrisekzd.ekztract

import java.net.HttpURLConnection
import java.net.Proxy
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
            "Enter one HTTPS URL."
        }
        require(value.none { it.isWhitespace() || it.isISOControl() }) { "Enter one URL only." }
        val uri = try { URI(value) } catch (_: Exception) { throw IllegalArgumentException("Invalid URL.") }
        require(uri.scheme?.lowercase() == "https" && uri.isAbsolute) {
            "Only HTTPS links are supported."
        }
        require(uri.rawUserInfo == null && uri.rawFragment == null) { "Credentials and fragments are unsupported." }
        require(uri.port == -1 || uri.port == 443) { "Custom ports are unsupported." }
        val host = uri.host?.lowercase() ?: throw IllegalArgumentException("Invalid host.")
        require(host.length <= 253 && host.contains('.') && host != "localhost" &&
            !host.endsWith(".local") && !host.endsWith(".internal") &&
            host.split('.').all { it.isNotEmpty() && it.length <= 63 &&
                it.first().isLetterOrDigit() && it.last().isLetterOrDigit() &&
                it.all { c -> c.isLetterOrDigit() || c == '-' } }) { "A public host is required." }
        requireProvider(uri)
        return uri
    }

    // DNS inspection is not address pinning: the connection may resolve again.
    internal fun isPublic(address: InetAddress): Boolean {
        val bytes = address.address.map { it.toInt() and 0xff }
        if (bytes.size == 16 && bytes.take(10).all { it == 0 } &&
            bytes[10] == 255 && bytes[11] == 255) {
            return isPublic(InetAddress.getByAddress(address.address.copyOfRange(12, 16)))
        }
        if (address.isAnyLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress ||
            address.isSiteLocalAddress || address.isMulticastAddress) return false
        if (bytes.size == 4) {
            val (a, b, c) = bytes
            return !(a == 0 || a == 10 || a == 127 || a >= 224 ||
                a == 100 && b in 64..127 || a == 169 && b == 254 ||
                a == 172 && b in 16..31 || a == 192 && b == 168 ||
                a == 192 && b == 0 && c in setOf(0, 2) ||
                a == 192 && b == 88 && c == 99 ||
                a == 198 && b in 18..19 || a == 198 && b == 51 && c == 100 ||
                a == 203 && b == 0 && c == 113)
        }
        // Restrict IPv6 to global unicast, excluding special-use/documentation ranges.
        return bytes.size == 16 && bytes[0] in 0x20..0x3f &&
            !(bytes[0] == 0x20 && bytes[1] == 0x01 && bytes[2] < 2 ||
              bytes[0] == 0x20 && bytes[1] == 0x01 && bytes[2] == 0x0d && bytes[3] == 0xb8 ||
              bytes[0] == 0x20 && bytes[1] == 0x02 ||
              bytes[0] == 0x3f && bytes[1] == 0xff)
    }

    fun requirePublicHost(uri: URI, resolve: (String) -> Array<InetAddress> = { InetAddress.getAllByName(it) }) {
        val addresses = resolve(uri.host)
        require(addresses.isNotEmpty() && addresses.all(::isPublic)) {
            "The link resolves to a local or private address."
        }
    }

    /** Checks the initial redirect chain. Extractors may make further requests that this cannot inspect. */
    fun preflight(
        input: URI,
        resolve: (String) -> Array<InetAddress> = { InetAddress.getAllByName(it) },
        open: (URI) -> HttpURLConnection = {
            URL(it.toString()).openConnection(Proxy.NO_PROXY) as HttpURLConnection
        },
    ): URI {
        var current = parse(input.toString())
        repeat(6) { hop ->
            requirePublicHost(current, resolve)
            val connection = open(current).apply {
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
