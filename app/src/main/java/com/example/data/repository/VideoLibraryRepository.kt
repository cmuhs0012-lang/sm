package com.example.data.repository

import android.net.Uri
import com.example.data.local.PlaybackHistoryDao
import com.example.data.local.PlaybackHistoryEntity
import com.example.data.local.PlaylistDao
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistVideoCrossRef
import com.example.data.local.PlaylistWithEntries
import com.example.data.model.VideoFolder
import com.example.data.model.VideoItem
import kotlinx.coroutines.flow.Flow

class VideoLibraryRepository(
    private val scanner: MediaStoreVideoScanner,
    private val historyDao: PlaybackHistoryDao,
    private val playlistDao: PlaylistDao
) {
    val recentHistory: Flow<List<PlaybackHistoryEntity>> = historyDao.observeRecentHistory(20)
    val lastPlayed: Flow<PlaybackHistoryEntity?> = historyDao.observeLastPlayed()
    val playlistsWithEntries: Flow<List<PlaylistWithEntries>> = playlistDao.observePlaylistsWithEntries()

    suspend fun scanAllVideos(): List<VideoItem> = scanner.scanVideos()

    fun groupFolders(videos: List<VideoItem>): List<VideoFolder> = scanner.groupIntoFolders(videos)

    suspend fun resolvePickedVideo(uri: Uri): VideoItem? = scanner.resolvePickedVideo(uri)

    suspend fun getSavedPosition(videoUri: String): Long {
        return historyDao.getByUri(videoUri)?.lastPositionMs ?: 0L
    }

    suspend fun savePlaybackProgress(
        video: VideoItem,
        positionMs: Long,
        durationMs: Long
    ) {
        val safeDuration = if (durationMs > 0L) durationMs else video.durationMs
        val effectivePos = if (safeDuration > 2500L && positionMs >= safeDuration - 2000L) {
            0L
        } else {
            positionMs.coerceAtLeast(0L)
        }
        historyDao.upsert(
            PlaybackHistoryEntity(
                videoUri = video.uri,
                videoId = video.id,
                title = video.title,
                durationMs = safeDuration,
                lastPositionMs = effectivePos,
                lastPlayedAtMs = System.currentTimeMillis(),
                folderName = video.folderName
            )
        )
    }

    suspend fun removeFromHistory(videoUri: String) {
        historyDao.deleteByUri(videoUri)
    }

    suspend fun createPlaylist(name: String): Long {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return -1L
        return playlistDao.insertPlaylist(PlaylistEntity(name = trimmed))
    }

    suspend fun renamePlaylist(playlistId: Long, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isNotEmpty()) {
            playlistDao.renamePlaylist(playlistId, trimmed)
        }
    }

    suspend fun deletePlaylist(playlistId: Long) {
        playlistDao.deletePlaylist(playlistId)
    }

    suspend fun addVideoToPlaylist(playlistId: Long, videoUri: String): Boolean {
        val nextOrder = (playlistDao.getMaxSortOrder(playlistId) ?: -1) + 1
        val insertedId = playlistDao.insertPlaylistVideo(
            PlaylistVideoCrossRef(
                playlistId = playlistId,
                videoUri = videoUri,
                sortOrder = nextOrder
            )
        )
        return insertedId != -1L
    }

    suspend fun removeVideoFromPlaylist(playlistId: Long, videoUri: String) {
        playlistDao.removeVideoFromPlaylist(playlistId, videoUri)
    }
}
