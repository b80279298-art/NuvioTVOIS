package com.nuvio.tv.core.player

import java.net.URI

/** Validation and display helpers for audio/subtitle tracks added from a URL. */
object ExternalTrackUrl {
    const val TRACK_TITLE_PREFIX = "URL"

    private const val TITLE_SEPARATOR = " · "

    fun isValid(raw: String): Boolean {
        val value = raw.trim()
        if (value.isEmpty()) return false
        val uri = runCatching { URI(value) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme != "http" && scheme != "https") return false
        return !uri.host.isNullOrBlank()
    }

    /** Short title shown in the track list; it never includes the query, which may hold tokens. */
    fun titleFor(raw: String): String {
        val uri = runCatching { URI(raw.trim()) }.getOrNull()
        val name = uri?.path
            ?.substringAfterLast('/')
            ?.takeIf { it.isNotBlank() }
            ?: uri?.host?.takeIf { it.isNotBlank() }
            ?: return TRACK_TITLE_PREFIX
        return TRACK_TITLE_PREFIX + TITLE_SEPARATOR + name
    }

    fun isExternalTrackTitle(title: String?): Boolean =
        title?.startsWith(TRACK_TITLE_PREFIX + TITLE_SEPARATOR) == true
}
