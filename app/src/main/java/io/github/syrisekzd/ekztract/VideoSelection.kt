// SPDX-FileCopyrightText: 2026 Syris-EkzD
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.syrisekzd.ekztract

import com.fasterxml.jackson.core.JsonFactory
import com.fasterxml.jackson.core.StreamReadConstraints
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper

internal object VideoSelection {
    // The extractor emits shallow metadata. Bound nesting before building a tree;
    // the document/string budget matches DownloadEngine's existing character limit.
    private const val MAX_METADATA_CHARS = 1_000_000
    private val mapper = ObjectMapper(
        JsonFactory().setStreamReadConstraints(
            StreamReadConstraints.builder()
                .maxNestingDepth(64)
                .maxDocumentLength(MAX_METADATA_CHARS.toLong())
                .maxStringLength(MAX_METADATA_CHARS)
                .maxNameLength(65_536)
                .maxNumberLength(1_000)
                .build(),
        ),
    )

    /** Accept only one resolved video JSON object; never select an entry from a collection. */
    fun requireSingleVideo(json: String) {
        require(json.length <= MAX_METADATA_CHARS) { "Video metadata is too large." }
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
