package com.nuvio.tv.ui.screens.player

import android.widget.Toast
import androidx.annotation.StringRes
import com.nuvio.tv.R
import com.nuvio.tv.core.player.ExternalTrackUrl
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val EXTERNAL_TRACK_APPEAR_ATTEMPTS = 8
private const val EXTERNAL_TRACK_APPEAR_DELAY_MS = 250L
private const val EXTERNAL_TRACK_REMOVE_SETTLE_MS = 250L

internal fun PlayerRuntimeController.addExternalAudioUrl(rawUrl: String) {
    if (!isUsingMpvEngine() || externalTrackRequestInFlight) return
    val view = mpvView ?: return
    val url = rawUrl.trim()
    if (!ExternalTrackUrl.isValid(url)) {
        showExternalTrackMessage(R.string.player_external_track_invalid_url)
        return
    }
    val previousIds = externalAudioTrackIds()
    externalTrackRequestInFlight = true
    scope.launch {
        try {
            if (!view.addExternalAudio(url, ExternalTrackUrl.titleFor(url))) {
                showExternalTrackMessage(R.string.player_external_track_add_failed)
                return@launch
            }
            val added = awaitExternalTrack(previousIds) { snapshot -> snapshot.audioTracks }
            if (added == null) {
                showExternalTrackMessage(R.string.player_external_track_add_failed)
            } else {
                view.selectAudioTrackById(added.id)
            }
            updateMpvAvailableTracks()
        } finally {
            externalTrackRequestInFlight = false
        }
    }
}

internal fun PlayerRuntimeController.addExternalSubtitleUrl(rawUrl: String) {
    if (!isUsingMpvEngine() || externalTrackRequestInFlight) return
    val view = mpvView ?: return
    val url = rawUrl.trim()
    if (!ExternalTrackUrl.isValid(url)) {
        showExternalTrackMessage(R.string.player_external_track_invalid_url)
        return
    }
    val previousIds = externalSubtitleTrackIds()
    externalTrackRequestInFlight = true
    scope.launch {
        try {
            if (!view.addAndSelectExternalSubtitle(url, title = ExternalTrackUrl.titleFor(url))) {
                showExternalTrackMessage(R.string.player_external_track_add_failed)
                return@launch
            }
            val added = awaitExternalTrack(previousIds) { snapshot -> snapshot.subtitleTracks }
            if (added == null) {
                showExternalTrackMessage(R.string.player_external_track_add_failed)
            } else {
                view.selectSubtitleTrackById(added.id)
            }
            updateMpvAvailableTracks()
        } finally {
            externalTrackRequestInFlight = false
        }
    }
}

internal fun PlayerRuntimeController.removeExternalAudioTrack(trackId: String) {
    if (!isUsingMpvEngine()) return
    val id = trackId.toIntOrNull() ?: return
    val track = _uiState.value.audioTracks.firstOrNull { it.trackId == trackId }
    if (track?.isExternal != true) return
    val view = mpvView ?: return
    scope.launch {
        val removed = view.removeAudioTrack(id)
        delay(EXTERNAL_TRACK_REMOVE_SETTLE_MS)
        updateMpvAvailableTracks()
        if (!removed) showExternalTrackMessage(R.string.player_external_track_remove_failed)
    }
}

internal fun PlayerRuntimeController.removeExternalSubtitleTrack(trackId: String) {
    if (!isUsingMpvEngine()) return
    val id = trackId.toIntOrNull() ?: return
    if (_uiState.value.externalSubtitleTracks.none { it.trackId == trackId }) return
    val view = mpvView ?: return
    scope.launch {
        val removed = view.removeSubtitleTrack(id)
        delay(EXTERNAL_TRACK_REMOVE_SETTLE_MS)
        updateMpvAvailableTracks()
        if (!removed) showExternalTrackMessage(R.string.player_external_track_remove_failed)
    }
}

/**
 * Selects an external subtitle by its index in the menu list (internal tracks first, then the
 * URL-added ones). Returns false when the index points at an internal track, so the caller keeps
 * the existing selection path.
 */
internal fun PlayerRuntimeController.selectExternalSubtitleByMenuIndex(index: Int): Boolean {
    val state = _uiState.value
    val menuTracks = state.serverSubtitleTracks.ifEmpty { state.subtitleTracks } +
        state.externalSubtitleTracks
    val track = menuTracks.getOrNull(index) ?: return false
    if (!track.isExternal) return false
    selectExternalSubtitleByUser(track)
    return true
}

private fun PlayerRuntimeController.selectExternalSubtitleByUser(track: TrackInfo) {
    autoSubtitleSelected = true
    pendingAddonSubtitleLanguage = null
    pendingAddonSubtitleTrackId = null
    pendingAudioSelectionAfterSubtitleRefresh = null
    resetSubtitleAutoSyncState()
    invalidateAutomaticSubtitleSyncUserIntent()
    val trackId = track.trackId?.toIntOrNull() ?: return
    val shouldKeepPlaying = !userPausedManually && !_uiState.value.playbackEnded
    if (mpvView?.selectSubtitleTrackById(trackId) == true) {
        keepMpvPlayingIfNeeded(shouldKeepPlaying)
    }
    _uiState.update { it.copy(selectedAddonSubtitle = null, selectedSubtitleTrackIndex = -1) }
    updateMpvAvailableTracks()
}

private fun PlayerRuntimeController.externalAudioTrackIds(): Set<Int> =
    _uiState.value.audioTracks
        .filter { it.isExternal }
        .mapNotNull { it.trackId?.toIntOrNull() }
        .toSet()

private fun PlayerRuntimeController.externalSubtitleTrackIds(): Set<Int> =
    _uiState.value.externalSubtitleTracks
        .mapNotNull { it.trackId?.toIntOrNull() }
        .toSet()

private suspend fun PlayerRuntimeController.awaitExternalTrack(
    previousIds: Set<Int>,
    tracksOf: (MpvTrackSnapshot) -> List<MpvTrack>
): MpvTrack? {
    repeat(EXTERNAL_TRACK_APPEAR_ATTEMPTS) {
        delay(EXTERNAL_TRACK_APPEAR_DELAY_MS)
        val view = mpvView ?: return null
        val matches = tracksOf(view.readTrackSnapshot())
            .filter { track -> track.isExternal && ExternalTrackUrl.isExternalTrackTitle(track.name) }
        (matches.firstOrNull { it.id !in previousIds } ?: matches.lastOrNull())?.let { return it }
    }
    return null
}

private fun PlayerRuntimeController.showExternalTrackMessage(@StringRes messageRes: Int) {
    Toast.makeText(context, context.getString(messageRes), Toast.LENGTH_SHORT).show()
}
