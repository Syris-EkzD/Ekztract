// SPDX-FileCopyrightText: 2026 Syris-EkzD
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.syrisekzd.ekztract

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper

internal object VideoSelection {
    private val mapper = ObjectMapper()

    /** Accept only one resolved video JSON object; never select an entry from a collection. */
    fun requireSingleVideo(json: String) {
        try {
            mapper.factory.createParser(json).use { parser ->
                val item: JsonNode = mapper.readTree(parser)
                    ?: throw IllegalArgumentException("No video metadata was returned.")
                require(parser.nextToken() == null && item.isObject) { "Ambiguous video metadata." }
                val playlistId = item.path("playlist_id")
                val playlist = item.path("playlist")
                val type = item.get("_type")
                require((type == null || (type.isTextual && type.asText() == "video")) &&
                    !item.has("entries") && (playlistId.isMissingNode || playlistId.isNull) &&
                    (playlist.isMissingNode || playlist.isNull)) {
                    "Playlists and multi-video links are unsupported."
                }
                require(item.path("id").asText().isNotBlank() &&
                    (item.path("url").asText().isNotBlank() ||
                        (item.path("formats").isArray && item.path("formats").size() > 0))) {
                    "The link did not resolve to one video."
                }
            }
        } catch (error: IllegalArgumentException) {
            throw error
        } catch (_: Exception) {
            throw IllegalArgumentException("Video metadata could not be verified.")
        }
    }
}
