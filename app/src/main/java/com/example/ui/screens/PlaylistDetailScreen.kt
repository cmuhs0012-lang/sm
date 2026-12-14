package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.VideoItem
import com.example.ui.components.AddToPlaylistDialog
import com.example.ui.components.CreateOrRenamePlaylistDialog
import com.example.ui.components.VideoDetailsDialog
import com.example.ui.components.VideoItemRow
import com.example.ui.components.rememberVideoImageLoader
import com.example.ui.viewmodel.LibraryViewModel
import com.example.util.formatDuration

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistDetailScreen(
    playlistId: Long,
    viewModel: LibraryViewModel,
    onBack: () -> Unit,
    onStartPlayer: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val imageLoader = rememberVideoImageLoader()
    val snackbarHostState = remember { SnackbarHostState() }

    val playlist = uiState.playlists.firstOrNull { it.id == playlistId }

    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var videoForPlaylistAdd by remember { mutableStateOf<VideoItem?>(null) }
    var videoForDetails by remember { mutableStateOf<VideoItem?>(null) }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("playlist_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = playlist?.name ?: "Playlist",
                            style = MaterialTheme.typography.titleLarge
                        )
                        if (playlist != null) {
                            Text(
                                text = "${playlist.videos.size} videos • ${formatDuration(playlist.totalDurationMs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    if (playlist != null) {
                        IconButton(
                            onClick = { showRenameDialog = true },
                            modifier = Modifier.testTag("rename_playlist_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = stringResource(R.string.rename_playlist)
                            )
                        }
                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.testTag("delete_playlist_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.delete_playlist)
                            )
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (playlist != null && playlist.videos.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = {
                        viewModel.playPlaylist(playlist, startIndex = 0, onReady = onStartPlayer)
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    icon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                    text = { Text("Play Sequential") },
                    modifier = Modifier.testTag("play_playlist_sequential_fab")
                )
            }
        }
    ) { innerPadding ->
        if (playlist == null || playlist.videos.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (playlist == null) "Playlist not found" else "No videos in this playlist yet",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Use the three-dot menu on any video in your library to add it here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 12.dp,
                    bottom = 96.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(playlist.videos, key = { index, item -> "${item.uri}_$index" }) { index, video ->
                    VideoItemRow(
                        video = video,
                        imageLoader = imageLoader,
                        onPlayClick = {
                            viewModel.playPlaylist(
                                playlist = playlist,
                                startIndex = index,
                                onReady = onStartPlayer
                            )
                        },
                        onAddToPlaylistClick = { videoForPlaylistAdd = video },
                        onInfoClick = { videoForDetails = video },
                        onRemoveFromPlaylistClick = {
                            viewModel.removeVideoFromPlaylist(playlist.id, video.uri)
                        }
                    )
                }
            }
        }
    }

    if (showRenameDialog && playlist != null) {
        CreateOrRenamePlaylistDialog(
            title = stringResource(R.string.rename_playlist),
            confirmLabel = "Save",
            initialName = playlist.name,
            onDismiss = { showRenameDialog = false },
            onConfirm = { newName ->
                viewModel.renamePlaylist(playlist.id, newName)
                showRenameDialog = false
            }
        )
    }

    if (showDeleteConfirm && playlist != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.delete_playlist)) },
            text = { Text("Delete \"${playlist.name}\"? Your local video files will stay safe on your device.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deletePlaylist(playlist.id)
                        showDeleteConfirm = false
                        onBack()
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    videoForPlaylistAdd?.let { video ->
        AddToPlaylistDialog(
            video = video,
            playlists = uiState.playlists,
            onDismiss = { videoForPlaylistAdd = null },
            onSelectPlaylist = { target ->
                viewModel.addVideoToPlaylist(target, video)
                videoForPlaylistAdd = null
            },
            onCreatePlaylistAndAdd = { newName ->
                viewModel.createPlaylist(newName, initialVideoToAdd = video)
                videoForPlaylistAdd = null
            }
        )
    }

    videoForDetails?.let { video ->
        VideoDetailsDialog(
            video = video,
            onDismiss = { videoForDetails = null }
        )
    }
}
