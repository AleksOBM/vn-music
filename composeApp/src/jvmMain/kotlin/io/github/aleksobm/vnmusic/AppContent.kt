/**
 * @fileName AppContent.kt
 */
package io.github.aleksobm.vnmusic

import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.unit.dp
import io.github.aleksobm.vnmusic.controls.PlayerControls
import io.github.aleksobm.vnmusic.playback.PlaybackMode
import io.github.aleksobm.vnmusic.tabs.PlaylistTabs
import io.github.aleksobm.vnmusic.tabs.TabMovementConfig
import io.github.aleksobm.vnmusic.tabs.PlaylistTab
import io.github.aleksobm.vnmusic.track.Track
import io.github.aleksobm.vnmusic.track.TrackList
import io.github.kdroidfilter.composemediaplayer.audio.AudioPlayerState

@Composable
internal fun AppContent(
    tabs: List<PlaylistTab>,
    activeTabIndex: Int,
    activeTab: PlaylistTab?,
    currentTrack: Track?,
    selectedTrack: Track?,
    seekDuration: Long,
    sliderPosition: Float,
    playerState: AudioPlayerState,
    volume: Float,
    playbackMode: PlaybackMode,
    playbackError: String?,
    tabMovementConfig: TabMovementConfig,
    tabsDropTarget: DragAndDropTarget,
    tracksDropTarget: DragAndDropTarget,
    onSeek: (Long) -> Unit,
    onPositionChange: (Float) -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onStop: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeatTrack: () -> Unit,
    onToggleRepeatPlaylist: () -> Unit,
    onTabSelected: (Int) -> Unit,
    onTabClosed: (Int) -> Unit,
    onTabRenamed: (Int, String) -> Unit,
    onTabMoved: (Int, Int) -> Unit,
    onTrackClick: (Track) -> Unit,
    onTrackRemove: (Track) -> Unit,
    onDismissPlaybackError: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PlayerControls(
            currentTrackName = currentTrack?.name,
            duration = seekDuration,
            position = sliderPosition,
            playerState = playerState,
            volume = volume,
            isRadio = currentTrack?.streamUrl != null,
            shuffleEnabled = playbackMode == PlaybackMode.SHUFFLE,
            repeatTrack = playbackMode == PlaybackMode.REPEAT_TRACK,
            repeatPlaylist = playbackMode == PlaybackMode.REPEAT_PLAYLIST,
            hasTracks = activeTab?.tracks?.isNotEmpty() == true,
            onSeek = onSeek,
            onPositionChange = onPositionChange,
            onPlayPause = onPlayPause,
            onNext = onNext,
            onPrevious = onPrevious,
            onStop = onStop,
            onVolumeChange = onVolumeChange,
            onToggleShuffle = onToggleShuffle,
            onToggleRepeatTrack = onToggleRepeatTrack,
            onToggleRepeatPlaylist = onToggleRepeatPlaylist
        )

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .dragAndDropTarget(
                    shouldStartDragAndDrop = { true },
                    target = tabsDropTarget
                ),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant,
            tonalElevation = 2.dp
        ) {
            if (tabs.isNotEmpty()) {
                PlaylistTabs(
                    tabs = tabs,
                    activeTabIndex = activeTabIndex,
                    onTabSelected = onTabSelected,
                    onTabClosed = onTabClosed,
                    onTabRenamed = onTabRenamed,
                    onTabMoved = onTabMoved,
                    tabMovementConfig = tabMovementConfig
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Drop folders or files here",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            playbackError?.let { message ->
                AlertDialog(
                    onDismissRequest = onDismissPlaybackError,
                    title = { Text("Playback error") },
                    text = { Text(message) },
                    confirmButton = {
                        TextButton(onClick = onDismissPlaybackError) {
                            Text("OK")
                        }
                    }
                )
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .dragAndDropTarget(
                    shouldStartDragAndDrop = { true },
                    target = tracksDropTarget
                ),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant,
            tonalElevation = 2.dp
        ) {
            TrackList(
                tracks = activeTab?.tracks ?: emptyList(),
                selectedTrack = selectedTrack,
                onTrackClick = onTrackClick,
                onTrackRemove = onTrackRemove
            )
        }
    }
}
