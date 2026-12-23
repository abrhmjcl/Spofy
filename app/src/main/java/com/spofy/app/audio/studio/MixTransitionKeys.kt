package com.spofy.app.audio.studio

import com.spofy.app.data.db.PlaylistTransitionEntity

object MixTransitionKeys {
    const val ITEM_EDGE_SEPARATOR: String = "->"

    fun pairKey(outgoingItemId: String, incomingItemId: String): String =
        "${outgoingItemId}__${incomingItemId}"

    fun stageKey(playlistId: String, outgoingItemId: String, incomingItemId: String): String =
        "${playlistId}:${pairKey(outgoingItemId, incomingItemId)}"

    fun stageKey(edgeKey: MixEdgeKey): String =
        stageKey(edgeKey.playlistId, edgeKey.outgoingItemId, edgeKey.incomingItemId)

    fun itemEdgeKey(outgoingItemId: String, incomingItemId: String): String =
        "${outgoingItemId}${ITEM_EDGE_SEPARATOR}${incomingItemId}"

    fun legacyTrackEdgeKey(fromTrackId: String, toTrackId: String): String =
        "${fromTrackId}${ITEM_EDGE_SEPARATOR}${toTrackId}"

    fun edgeId(playlistId: String, outgoingItemId: String, incomingItemId: String): String =
        "${playlistId}:${itemEdgeKey(outgoingItemId, incomingItemId)}"

    fun edgeId(edgeKey: MixEdgeKey): String =
        edgeId(edgeKey.playlistId, edgeKey.outgoingItemId, edgeKey.incomingItemId)

    fun legacyEntityId(playlistId: String, fromTrackId: String, toTrackId: String): String =
        "${playlistId}|${fromTrackId}|${toTrackId}"

    fun extractItemEdgeKey(playlistId: String, entityId: String): String? {
        if (playlistId.isBlank()) return null
        val prefix = "${playlistId}:"
        if (!entityId.startsWith(prefix)) return null
        val remainder = entityId.removePrefix(prefix)
        if (remainder.contains('|')) return null
        val sepIdx = remainder.indexOf(ITEM_EDGE_SEPARATOR)
        if (sepIdx <= 0) return null
        if (remainder.indexOf(ITEM_EDGE_SEPARATOR, sepIdx + ITEM_EDGE_SEPARATOR.length) >= 0) return null
        val outId = remainder.substring(0, sepIdx)
        val inId = remainder.substring(sepIdx + ITEM_EDGE_SEPARATOR.length)
        return if (outId.isNotBlank() && inId.isNotBlank()) remainder else null
    }

    fun isItemScopedEdgeId(id: String, playlistId: String? = null): Boolean {
        if (playlistId != null) {
            return extractItemEdgeKey(playlistId, id) != null
        }
        if (id.contains('|')) return false
        val sepIdx = id.indexOf(ITEM_EDGE_SEPARATOR)
        if (sepIdx <= 0) return false
        if (id.indexOf(ITEM_EDGE_SEPARATOR, sepIdx + ITEM_EDGE_SEPARATOR.length) >= 0) return false
        val colonIdx = id.lastIndexOf(':', startIndex = sepIdx - 1)
        if (colonIdx <= 0) return false
        val plId = id.substring(0, colonIdx)
        val outId = id.substring(colonIdx + 1, sepIdx)
        val inId = id.substring(sepIdx + ITEM_EDGE_SEPARATOR.length)
        return plId.isNotBlank() && outId.isNotBlank() && inId.isNotBlank()
    }

    fun deckCacheKey(trackId: String, isDeckA: Boolean): String =
        if (isDeckA) "${trackId}_OUTRO" else "${trackId}_INTRO"

    fun lookupTransition(
        transitions: Map<String, PlaylistTransitionEntity>,
        playlistId: String,
        outgoingItemId: String?,
        incomingItemId: String?,
        fromTrackId: String,
        toTrackId: String
    ): PlaylistTransitionEntity? {
        if (outgoingItemId != null && incomingItemId != null) {
            transitions[edgeId(playlistId, outgoingItemId, incomingItemId)]?.let { return it }
            transitions[itemEdgeKey(outgoingItemId, incomingItemId)]?.let { return it }
        }
        return transitions[legacyTrackEdgeKey(fromTrackId, toTrackId)]
    }
}
