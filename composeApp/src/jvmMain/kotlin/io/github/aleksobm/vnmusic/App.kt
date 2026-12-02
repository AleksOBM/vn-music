/**
 * @fileName App.kt
 */
package io.github.aleksobm.vnmusic

import androidx.compose.runtime.*
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import io.github.aleksobm.vnmusic.media.DroppedMedia
import io.github.aleksobm.vnmusic.media.extractDroppedMedia
import io.github.aleksobm.vnmusic.playback.PlaybackMode
import io.github.aleksobm.vnmusic.tabs.*
import io.github.aleksobm.vnmusic.track.Track
import io.github.aleksobm.vnmusic.track.audioExtensions
import io.github.aleksobm.vnmusic.track.loadTracksFromFolder
import io.github.kdroidfilter.composemediaplayer.audio.AudioPlayerState
import io.github.kdroidfilter.composemediaplayer.audio.ErrorListener
import io.github.kdroidfilter.composemediaplayer.audio.rememberAudioPlayerLiveState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun App(tabMovementConfig: TabMovementConfig) {
    val audioState = rememberAudioPlayerLiveState()

    var tabs by remember { mutableStateOf<List<PlaylistTab>>(emptyList()) }
    var activeTabIndex by remember { mutableStateOf(-1) }

    LaunchedEffect(Unit) {
        val loadedTabs = loadTabs()
        if (loadedTabs.isNotEmpty()) {
            tabs = loadedTabs
            activeTabIndex = 0
        }
    }

    LaunchedEffect(tabs) {
        saveTabs(tabs)
    }

    var volume by remember { mutableStateOf(1f) }
    var currentTrack by remember { mutableStateOf<Track?>(null) }
    var selectedTrack by remember { mutableStateOf<Track?>(null) }
    var sliderPosition by remember { mutableStateOf(0f) }
    var playbackMode by remember { mutableStateOf(PlaybackMode.REPEAT_PLAYLIST) }
    var manuallyStopped by remember { mutableStateOf(false) }
    var awaitingTrackRestart by remember { mutableStateOf(false) }
    var isSeeking by remember { mutableStateOf(false) }
    var seekDuration by remember { mutableStateOf(0L) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    val seekScope = rememberCoroutineScope()
    val playerState = audioState.state
    val isSeekingState = rememberUpdatedState(isSeeking)
    val awaitingTrackRestartState = rememberUpdatedState(awaitingTrackRestart)
    val isRadioTrackState = rememberUpdatedState(currentTrack?.streamUrl != null)

    val activeTab = tabs.getOrNull(activeTabIndex)

    DisposableEffect(audioState.player) {
        audioState.player.setOnErrorListener(object : ErrorListener {
            override fun onError(message: String?) {
                playbackError = if (isRadioTrackState.value) {
                    "Unable to play this radio stream. Please check that the link is correct and the stream is available."
                } else {
                    "Unable to play this audio file. Please check that the file is accessible and not corrupted."
                }
            }
        })
        onDispose {}
    }

    fun playTrack(track: Track) {
        val isSameTrack = currentTrack?.path == track.path
        currentTrack = track
        selectedTrack = track
        sliderPosition = 0f
        if (!isSameTrack) {
            seekDuration = 0L
        }
        awaitingTrackRestart = true
        isSeeking = false
        manuallyStopped = false
        runCatching {
            audioState.player.play(track.path)
        }.onFailure {
            playbackError = if (track.streamUrl != null) {
                "Unable to play this radio stream. Please check that the link is correct and the stream is available."
            } else {
                "Unable to play this audio file. Please check that the file is accessible and not corrupted."
            }
        }
    }

    fun seekTrack(ms: Long) {
        val track = currentTrack ?: return
        val duration = if (seekDuration > 0) seekDuration else audioState.duration
        val target = ms.coerceIn(0L, if (duration > 0) duration else ms)
        val wasPaused = audioState.player.currentPlayerState() == AudioPlayerState.PAUSED

        sliderPosition = target.toFloat()
        isSeeking = true

        seekScope.launch {
            if (track.path.substringAfterLast('.', "").lowercase() == "flac") {
                audioState.player.stop()
                audioState.player.play(track.path)
                var attempts = 0
                while (attempts < 30) {
                    val state = audioState.player.currentPlayerState()
                    val durationReady = audioState.player.currentDuration()?.let { it > 0 } == true
                    if ((state == AudioPlayerState.PLAYING || state == AudioPlayerState.PAUSED) &&
                        durationReady
                    ) {
                        break
                    }
                    delay(100.milliseconds)
                    attempts++
                }
                audioState.player.seekTo(target)
                delay(80.milliseconds)
                audioState.player.seekTo(target)
                if (wasPaused) {
                    audioState.player.pause()
                } else {
                    audioState.player.play()
                }
            } else {
                audioState.player.seekTo(target)
                delay(80.milliseconds)
                audioState.player.seekTo(target)
            }
            sliderPosition = target.toFloat()
            delay(120.milliseconds)
            isSeeking = false
        }
    }

    fun playNext() {
        if (playbackMode == PlaybackMode.REPEAT_TRACK) {
            currentTrack?.let(::playTrack)
            return
        }
        val tracks = activeTab?.tracks ?: return
        if (playbackMode == PlaybackMode.SHUFFLE) {
            val candidates = tracks.filter { it.path != currentTrack?.path }.ifEmpty { tracks }
            candidates.randomOrNull()?.let(::playTrack)
            return
        }
        val currentIndex = tracks.indexOfFirst { it.path == currentTrack?.path }
        if (currentIndex != -1 && currentIndex < tracks.size - 1) {
            playTrack(tracks[currentIndex + 1])
        }
    }

    fun playPrevious() {
        if (playbackMode == PlaybackMode.REPEAT_TRACK) {
            currentTrack?.let(::playTrack)
            return
        }
        val tracks = activeTab?.tracks ?: return
        val currentIndex = tracks.indexOfFirst { it.path == currentTrack?.path }
        if (currentIndex > 0) {
            playTrack(tracks[currentIndex - 1])
        }
    }

    LaunchedEffect(currentTrack?.path, activeTab?.id, playbackMode, manuallyStopped) {
        var playbackStarted = false
        var endHandled = false
        while (true) {
            val state = audioState.player.currentPlayerState()
            val position = audioState.player.currentPosition() ?: 0L
            val duration = audioState.player.currentDuration() ?: 0L

            if (duration > 0) {
                seekDuration = duration
            }
            if (state == AudioPlayerState.PLAYING) {
                playbackStarted = true
                if (awaitingTrackRestartState.value && position <= 1_000L) {
                    sliderPosition = position.toFloat()
                    awaitingTrackRestart = false
                } else if (!awaitingTrackRestartState.value && !isSeekingState.value) {
                    sliderPosition = position.toFloat()
                }
                if (duration > 0 && position < duration - 1_000) {
                    endHandled = false
                }
            } else if (state == AudioPlayerState.PAUSED &&
                !awaitingTrackRestartState.value && !isSeekingState.value
            ) {
                sliderPosition = position.toFloat()
            }

            val reachedEnd = duration > 0 && position >= duration - 150
            val playbackFinished = state == AudioPlayerState.IDLE && playbackStarted
            if (!manuallyStopped && playbackStarted && !endHandled &&
                (reachedEnd || playbackFinished)
            ) {
                endHandled = true
                val tracks = activeTab?.tracks.orEmpty()
                val currentIndex = tracks.indexOfFirst { it.path == currentTrack?.path }
                val nextTrack = when {
                    playbackMode == PlaybackMode.REPEAT_TRACK -> currentTrack
                    playbackMode == PlaybackMode.SHUFFLE ->
                        tracks.filter { it.path != currentTrack?.path }.ifEmpty { tracks }.randomOrNull()

                    currentIndex >= 0 && currentIndex < tracks.lastIndex -> tracks[currentIndex + 1]
                    playbackMode == PlaybackMode.REPEAT_PLAYLIST -> tracks.firstOrNull()
                    else -> null
                }
                if (nextTrack != null) {
                    playbackStarted = false
                    if (playbackMode == PlaybackMode.REPEAT_TRACK) {
                        sliderPosition = 0f
                        awaitingTrackRestart = true
                    }
                    playTrack(nextTrack)
                }
            }
            delay(100.milliseconds)
        }
    }

    fun nextPlaylistNumber(): Int = tabs
        .mapNotNull { tab ->
            Regex("""New playlist (\d+)""")
                .matchEntire(tab.title)
                ?.groupValues
                ?.get(1)
                ?.toIntOrNull()
        }
        .maxOrNull()
        ?.plus(1)
        ?: 1

    fun addTabFromFile(file: File, addToStart: Boolean = false) {
        val newTab = if (file.isDirectory) {
            PlaylistTab.fromFolder(file)
        } else {
            val playlistNumber = nextPlaylistNumber()

            PlaylistTab.fromFile(file)?.copy(
                title = "New playlist $playlistNumber"
            )
        }
        if (newTab != null) {
            tabs = if (addToStart) listOf(newTab) + tabs else tabs + newTab
            activeTabIndex = if (addToStart) 0 else tabs.size - 1
        }
    }

    fun addMediaAsPlaylist(files: List<File>, urls: List<String>) {
        val locations = files
            .filter { it.isFile && it.extension.lowercase() in audioExtensions }
            .map { it.absolutePath } + urls
        val newTab = PlaylistTab.fromLocations(
            locations = locations,
            title = "New playlist ${nextPlaylistNumber()}"
        )
        if (newTab != null) {
            tabs = listOf(newTab) + tabs
            activeTabIndex = 0
        }
    }

    fun addMediaToActivePlaylist(files: List<File>, urls: List<String>): Boolean {
        val tab = tabs.getOrNull(activeTabIndex) ?: return false
        val droppedTracks = files.flatMap { file ->
            if (file.isDirectory) {
                loadTracksFromFolder(file).orEmpty()
            } else if (file.isFile && file.extension.lowercase() in audioExtensions) {
                listOf(Track(file))
            } else {
                emptyList()
            }
        } + urls.mapNotNull { Track.fromUrl(it) }
        if (droppedTracks.isEmpty()) return false

        val tracks = tab.tracks.toMutableList()
        val paths = tracks.mapTo(mutableSetOf()) { it.path }
        var existingTrack: Track? = null
        for (droppedTrack in droppedTracks) {
            val path = droppedTrack.path
            val duplicateIndex = tracks.indexOfFirst { it.path == path }
            if (duplicateIndex >= 0) {
                if (existingTrack == null) existingTrack = tracks[duplicateIndex]
            } else if (paths.add(path)) {
                tracks += droppedTrack
            }
        }

        if (tracks.size != tab.tracks.size) {
            val updatedTab = tab.copy(
                folderPath = null,
                filePath = tracks.firstOrNull()?.path,
                filePaths = tracks.map { it.path },
                tracks = tracks
            )
            tabs = tabs.toMutableList().also { it[activeTabIndex] = updatedTab }
        }
        existingTrack?.let { selectedTrack = it }
        return true
    }

    fun removeTrackFromActivePlaylist(track: Track) {
        val tab = tabs.getOrNull(activeTabIndex) ?: return
        val remainingTracks = tab.tracks.filterNot { it.path == track.path }
        if (remainingTracks.size == tab.tracks.size) return

        tabs = tabs.toMutableList().also { updatedTabs ->
            updatedTabs[activeTabIndex] = tab.copy(
                folderPath = null,
                filePath = remainingTracks.firstOrNull()?.path,
                filePaths = remainingTracks.map { it.path },
                tracks = remainingTracks
            )
        }
        if (selectedTrack?.path == track.path) {
            selectedTrack = null
        }
    }

    val tabsDropHandler = rememberUpdatedState(newValue = { media: DroppedMedia ->
        val droppedFolders = media.files.filter { it.isDirectory }
        droppedFolders.asReversed().forEach { addTabFromFile(it, addToStart = true) }

        val droppedFiles = media.files.filter { it.isFile }
        if (droppedFiles.isNotEmpty() || media.urls.isNotEmpty()) {
            addMediaAsPlaylist(droppedFiles, media.urls)
        }
        droppedFolders.isNotEmpty() || droppedFiles.isNotEmpty() || media.urls.isNotEmpty()
    })
    val tracksDropHandler = rememberUpdatedState(newValue = { media: DroppedMedia ->
        addMediaToActivePlaylist(media.files, media.urls)
    })
    val tabsDropTarget = remember {
        object : DragAndDropTarget {
            override fun onDrop(event: DragAndDropEvent): Boolean {
                val media = extractDroppedMedia(event)
                return tabsDropHandler.value(media)
            }
        }
    }
    val tracksDropTarget = remember {
        object : DragAndDropTarget {
            override fun onDrop(event: DragAndDropEvent): Boolean {
                val media = extractDroppedMedia(event)
                return tracksDropHandler.value(media)
            }
        }
    }

    AppContent(
        tabs = tabs,
        activeTabIndex = activeTabIndex,
        activeTab = activeTab,
        currentTrack = currentTrack,
        selectedTrack = selectedTrack,
        seekDuration = seekDuration,
        sliderPosition = sliderPosition,
        playerState = playerState,
        volume = volume,
        playbackMode = playbackMode,
        playbackError = playbackError,
        tabMovementConfig = tabMovementConfig,
        tabsDropTarget = tabsDropTarget,
        tracksDropTarget = tracksDropTarget,
        onSeek = ::seekTrack,
        onPositionChange = { position ->
            isSeeking = true
            sliderPosition = position
        },
        onPlayPause = {
            when (playerState) {
                AudioPlayerState.PLAYING -> audioState.player.pause()
                AudioPlayerState.PAUSED -> audioState.player.play()
                else -> currentTrack?.let { playTrack(it) }
            }
        },
        onNext = ::playNext,
        onPrevious = ::playPrevious,
        onStop = {
            manuallyStopped = true
            audioState.player.stop()
            sliderPosition = 0f
        },
        onVolumeChange = { value ->
            volume = value
            audioState.player.setVolume(value)
        },
        onToggleShuffle = { playbackMode = PlaybackMode.SHUFFLE },
        onToggleRepeatTrack = { playbackMode = PlaybackMode.REPEAT_TRACK },
        onToggleRepeatPlaylist = { playbackMode = PlaybackMode.REPEAT_PLAYLIST },
        onTabSelected = { activeTabIndex = it },
        onTabClosed = { index ->
            tabs = tabs.filterIndexed { i, _ -> i != index }
            if (activeTabIndex >= tabs.size) {
                activeTabIndex = tabs.size - 1
            } else if (index < activeTabIndex) {
                activeTabIndex--
            }
        },
        onTabRenamed = { index, title ->
            tabs = tabs.mapIndexed { i, tab ->
                if (i == index) tab.copy(title = title) else tab
            }
        },
        onTabMoved = { fromIndex, toIndex ->
            if (fromIndex != toIndex) {
                val activeTabId = tabs.getOrNull(activeTabIndex)?.id
                val updatedTabs = tabs.toMutableList().also { reorderedTabs ->
                    val movedTab = reorderedTabs.removeAt(fromIndex)
                    reorderedTabs.add(toIndex, movedTab)
                }
                tabs = updatedTabs
                // Preserve the selected tab by identity instead of its changing index.
                val newActiveIndex = updatedTabs.indexOfFirst { it.id == activeTabId }
                if (newActiveIndex >= 0) {
                    activeTabIndex = newActiveIndex
                }
            }
        },
        onTrackClick = ::playTrack,
        onTrackRemove = ::removeTrackFromActivePlaylist,
        onDismissPlaybackError = { playbackError = null }
    )
}