package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PlaybackHistoryEntity
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistVideoCrossRef
import com.example.data.local.PrismPlayDatabase
import com.example.util.formatDuration
import com.example.util.formatFileSize
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private lateinit var database: PrismPlayDatabase

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, PrismPlayDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `read app name string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("PrismPlay", appName)
    }

    @Test
    fun `formatDuration and formatFileSize return expected strings`() {
        assertEquals("1:05", formatDuration(65_000L))
        assertEquals("1:02:03", formatDuration(3_723_000L))
        assertEquals("1.0 MB", formatFileSize(1024L * 1024L))
    }

    @Test
    fun `playback history stores and retrieves last played video`() = runTest {
        val historyDao = database.playbackHistoryDao()
        val entry = PlaybackHistoryEntity(
            videoUri = "content://media/external/video/media/42",
            videoId = 42L,
            title = "Sample Clip",
            durationMs = 120_000L,
            lastPositionMs = 45_000L,
            lastPlayedAtMs = 1_700_000_000_000L,
            folderName = "Movies"
        )
        historyDao.upsert(entry)

        val latest = historyDao.observeLastPlayed().first()
        assertNotNull(latest)
        assertEquals(45_000L, latest?.lastPositionMs)
        assertEquals("Sample Clip", latest?.title)
    }

    @Test
    fun `custom playlist create rename add video and delete`() = runTest {
        val playlistDao = database.playlistDao()
        val playlistId = playlistDao.insertPlaylist(PlaylistEntity(name = "Watch Later"))
        playlistDao.renamePlaylist(playlistId, "Favorites")
        playlistDao.insertPlaylistVideo(
            PlaylistVideoCrossRef(
                playlistId = playlistId,
                videoUri = "content://media/external/video/media/10",
                sortOrder = 0
            )
        )

        val playlists = playlistDao.observePlaylistsWithEntries().first()
        assertEquals(1, playlists.size)
        assertEquals("Favorites", playlists.first().playlist.name)
        assertEquals(1, playlists.first().entries.size)

        playlistDao.deletePlaylist(playlistId)
        val afterDelete = playlistDao.observePlaylistsWithEntries().first()
        assertEquals(0, afterDelete.size)
    }
}
