package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.PlaybackHistoryEntity
import com.example.data.model.SortOrder
import com.example.data.model.VideoFolder
import com.example.data.model.VideoItem
import com.example.data.repository.VideoLibraryRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ContinueWatchingItem(
    val history: PlaybackHistoryEntity,
    val video: VideoItem
) {
    val progressFraction: Float
        get() = if (history.durationMs > 0L) {
            (history.lastPositionMs.toFloat() / history.durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}

data class PlaylistUiModel(
    val id: Long,
    val name: String,
    val videos: List<VideoItem>,
    val totalDurationMs: Long,
    val coverUri: String?
)

data class PlaybackQueue(
    val videos: List<VideoItem>,
    val startIndex: Int = 0,
    val initialPositionMs: Long = 0L,
    val sourceLabel: String? = null,
    val isPlaylistQueue: Boolean = false
)

data class LibraryUiState(
    val hasStoragePermission: Boolean = false,
    val isScanning: Boolean = false,
    val allVideos: List<VideoItem> = emptyList(),
    val filteredVideos: List<VideoItem> = emptyList(),
    val folders: List<VideoFolder> = emptyList(),
    val continueWatching: List<ContinueWatchingItem> = emptyList(),
    val lastPlayed: ContinueWatchingItem? = null,
    val playlists: List<PlaylistUiModel> = emptyList(),
    val searchQuery: String = "",
    val sortOrder: SortOrder = SortOrder.DATE_DESC,
    val statusMessage: String? = null
)

class LibraryViewModel(
    private val repository: VideoLibraryRepository
) : ViewModel() {

    private val hasPermissionFlow = MutableStateFlow(false)
    private val isScanningFlow = MutableStateFlow(false)
    private val scannedVideosFlow = MutableStateFlow<List<VideoItem>>(emptyList())
    private val searchQueryFlow = MutableStateFlow("")
    private val sortOrderFlow = MutableStateFlow(SortOrder.DATE_DESC)
    private val statusMessageFlow = MutableStateFlow<String?>(null)

    private val _activeQueue = MutableStateFlow<PlaybackQueue?>(null)
    val activeQueue: StateFlow<PlaybackQueue?> = _activeQueue

    val uiState: StateFlow<LibraryUiState> = combine(
        hasPermissionFlow,
        isScanningFlow,
        scannedVideosFlow,
        searchQueryFlow,
        sortOrderFlow,
        repository.recentHistory,
        repository.playlistsWithEntries,
        statusMessageFlow
    ) { values ->
        val hasPerm = values[0] as Boolean
        val scanning = values[1] as Boolean
        @Suppress("UNCHECKED_CAST")
        val allVideos = values[2] as List<VideoItem>
        val query = values[3] as String
        val sort = values[4] as SortOrder
        @Suppress("UNCHECKED_CAST")
        val historyList = values[5] as List<PlaybackHistoryEntity>
        @Suppress("UNCHECKED_CAST")
        val rawPlaylists = values[6] as List<com.example.data.local.PlaylistWithEntries>
        val statusMsg = values[7] as String?

        val videoByUri = allVideos.associateBy { it.uri }

        val sortedFilteredVideos = allVideos
            .filter { video ->
                query.isBlank() ||
                    video.title.contains(query, ignoreCase = true) ||
                    video.folderName.contains(query, ignoreCase = true)
            }
            .let { list ->
                when (sort) {
                    SortOrder.DATE_DESC -> list.sortedByDescending { it.dateAddedSec }
                    SortOrder.NAME_ASC -> list.sortedBy { it.title.lowercase() }
                    SortOrder.DURATION_DESC -> list.sortedByDescending { it.durationMs }
                    SortOrder.SIZE_DESC -> list.sortedByDescending { it.sizeBytes }
                }
            }

        val folders = repository.groupFolders(allVideos).filter { folder ->
            query.isBlank() || folder.name.contains(query, ignoreCase = true)
        }

        val continueItems = historyList.map { entity ->
            val matchedVideo = videoByUri[entity.videoUri] ?: VideoItem(
                id = entity.videoId,
                title = entity.title,
                displayName = entity.title,
                uri = entity.videoUri,
                durationMs = entity.durationMs,
                sizeBytes = 0L,
                dateAddedSec = entity.lastPlayedAtMs / 1000L,
                folderName = entity.folderName,
                folderId = entity.folderName,
                mimeType = "video/mp4"
            )
            ContinueWatchingItem(history = entity, video = matchedVideo)
        }

        val playlists = rawPlaylists.map { item ->
            val resolvedVideos = item.entries
                .sortedBy { it.sortOrder }
                .mapNotNull { entry ->
                    videoByUri[entry.videoUri] ?: continueItems
                        .firstOrNull { it.video.uri == entry.videoUri }?.video
                }
            PlaylistUiModel(
                id = item.playlist.id,
                name = item.playlist.name,
                videos = resolvedVideos,
                totalDurationMs = resolvedVideos.sumOf { it.durationMs },
                coverUri = resolvedVideos.firstOrNull()?.uri
            )
        }

        LibraryUiState(
            hasStoragePermission = hasPerm,
            isScanning = scanning,
            allVideos = allVideos,
            filteredVideos = sortedFilteredVideos,
            folders = folders,
            continueWatching = continueItems,
            lastPlayed = continueItems.firstOrNull(),
            playlists = playlists,
            searchQuery = query,
            sortOrder = sort,
            statusMessage = statusMsg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = LibraryUiState()
    )

    fun onPermissionChanged(granted: Boolean) {
        val previouslyGranted = hasPermissionFlow.value
        hasPermissionFlow.value = granted
        if (granted && (!previouslyGranted || scannedVideosFlow.value.isEmpty())) {
            refreshLibrary()
        }
    }

    fun refreshLibrary() {
        if (!hasPermissionFlow.value) return
        viewModelScope.launch {
            isScanningFlow.value = true
            val scanned = repository.scanAllVideos()
            scannedVideosFlow.value = scanned
            isScanningFlow.value = false
        }
    }

    fun updateSearchQuery(query: String) {
        searchQueryFlow.value = query
    }

    fun cycleSortOrder() {
        val entries = SortOrder.entries
        val next = entries[(sortOrderFlow.value.ordinal + 1) % entries.size]
        sortOrderFlow.value = next
    }

    fun clearStatusMessage() {
        statusMessageFlow.value = null
    }

    fun prepareSingleVideoPlayback(video: VideoItem, onReady: () -> Unit) {
        viewModelScope.launch {
            val savedPos = repository.getSavedPosition(video.uri)
            _activeQueue.value = PlaybackQueue(
                videos = listOf(video),
                startIndex = 0,
                initialPositionMs = savedPos,
                sourceLabel = video.folderName,
                isPlaylistQueue = false
            )
            onReady()
        }
    }

    fun resumeContinueWatching(item: ContinueWatchingItem, onReady: () -> Unit) {
        _activeQueue.value = PlaybackQueue(
            videos = listOf(item.video),
            startIndex = 0,
            initialPositionMs = item.history.lastPositionMs,
            sourceLabel = "Continue Watching",
            isPlaylistQueue = false
        )
        onReady()
    }

    fun playPlaylist(
        playlist: PlaylistUiModel,
        startIndex: Int = 0,
        onReady: () -> Unit
    ) {
        if (playlist.videos.isEmpty()) {
            statusMessageFlow.value = "Playlist is empty"
            return
        }
        val clampedIndex = startIndex.coerceIn(0, playlist.videos.lastIndex)
        _activeQueue.value = PlaybackQueue(
            videos = playlist.videos,
            startIndex = clampedIndex,
            initialPositionMs = 0L,
            sourceLabel = playlist.name,
            isPlaylistQueue = true
        )
        onReady()
    }

    fun playFolder(
        folderName: String,
        videos: List<VideoItem>,
        startIndex: Int = 0,
        onReady: () -> Unit
    ) {
        if (videos.isEmpty()) return
        val clampedIndex = startIndex.coerceIn(0, videos.lastIndex)
        viewModelScope.launch {
            val savedPos = repository.getSavedPosition(videos[clampedIndex].uri)
            _activeQueue.value = PlaybackQueue(
                videos = videos,
                startIndex = clampedIndex,
                initialPositionMs = savedPos,
                sourceLabel = folderName,
                isPlaylistQueue = true
            )
            onReady()
        }
    }

    fun openExternalVideo(uri: Uri, onReady: () -> Unit) {
        viewModelScope.launch {
            val resolved = repository.resolvePickedVideo(uri)
            if (resolved != null) {
                val savedPos = repository.getSavedPosition(resolved.uri)
                _activeQueue.value = PlaybackQueue(
                    videos = listOf(resolved),
                    startIndex = 0,
                    initialPositionMs = savedPos,
                    sourceLabel = "Opened File",
                    isPlaylistQueue = false
                )
                onReady()
            } else {
                statusMessageFlow.value = "Unable to open selected video"
            }
        }
    }

    fun savePlaybackProgress(video: VideoItem, positionMs: Long, durationMs: Long) {
        viewModelScope.launch {
            repository.savePlaybackProgress(video, positionMs, durationMs)
        }
    }

    fun removeFromContinueWatching(videoUri: String) {
        viewModelScope.launch {
            repository.removeFromHistory(videoUri)
        }
    }

    fun createPlaylist(name: String, initialVideoToAdd: VideoItem? = null) {
        viewModelScope.launch {
            val newId = repository.createPlaylist(name)
            if (newId > 0L) {
                if (initialVideoToAdd != null) {
                    repository.addVideoToPlaylist(newId, initialVideoToAdd.uri)
                    statusMessageFlow.value = "Created \"${name.trim()}\" and added video"
                } else {
                    statusMessageFlow.value = "Created playlist \"${name.trim()}\""
                }
            }
        }
    }

    fun renamePlaylist(playlistId: Long, newName: String) {
        viewModelScope.launch {
            repository.renamePlaylist(playlistId, newName)
            statusMessageFlow.value = "Renamed playlist to \"${newName.trim()}\""
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
            statusMessageFlow.value = "Playlist deleted"
        }
    }

    fun addVideoToPlaylist(playlist: PlaylistUiModel, video: VideoItem) {
        viewModelScope.launch {
            val inserted = repository.addVideoToPlaylist(playlist.id, video.uri)
            statusMessageFlow.value = if (inserted) {
                "Added to \"${playlist.name}\""
            } else {
                "Already in \"${playlist.name}\""
            }
        }
    }

    fun removeVideoFromPlaylist(playlistId: Long, videoUri: String) {
        viewModelScope.launch {
            repository.removeVideoFromPlaylist(playlistId, videoUri)
            statusMessageFlow.value = "Removed from playlist"
        }
    }

    fun getVideosForFolder(folderId: String): List<VideoItem> {
        return uiState.value.allVideos.filter { it.folderId == folderId }
    }

    class Factory(
        private val repository: VideoLibraryRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LibraryViewModel(repository) as T
        }
    }
}
