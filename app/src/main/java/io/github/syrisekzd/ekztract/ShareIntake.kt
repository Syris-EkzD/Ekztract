// SPDX-FileCopyrightText: 2026 Syris-EkzD
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.syrisekzd.ekztract

import android.content.Intent

internal object ShareIntake {
    private val candidate = Regex("(?i)https?://[^\\s<>]+")

    fun fromIntent(intent: Intent): String {
        val clip = intent.clipData
        require(intent.action == Intent.ACTION_SEND && intent.type == "text/plain" &&
            intent.data == null &&
            (clip == null || (clip.itemCount == 1 && clip.getItemAt(0).uri == null && clip.getItemAt(0).intent == null)) &&
            !intent.hasExtra(Intent.EXTRA_STREAM) && !intent.hasExtra(Intent.EXTRA_HTML_TEXT)) {
            "Only a plain-text link can be shared."
        }
        val text = try { intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString() }
        catch (_: RuntimeException) { null }
        return extract(text)
    }

    fun extract(text: String?): String {
        require(text != null && text.length in 1..8192 && text.none { it.isISOControl() && it != '\n' }) {
            "Share one plain-text video link."
        }
        val links = candidate.findAll(text).map { it.value.trimEnd('.', ',', ';', '!', '?', ')', ']', '}', '\"', '\'') }.toList()
        require(links.size == 1) { "Share exactly one video link." }
        val link = links.single()
        require(Regex("(?i)https?://").findAll(link).count() == 1) { "Share exactly one video link." }
        SafeVideoUrl.parse(link)
        // Reject a second scheme or URL-like token hidden in the surrounding caption.
        val surrounding = text.replaceFirst(candidate, " ")
        require(!Regex("(?i)(?:[a-z][a-z0-9+.-]*://|www\\.)").containsMatchIn(surrounding)) {
            "Share exactly one video link."
        }
        return link
    }
}
