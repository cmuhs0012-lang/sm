package com.example.ui.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.screens.FolderDetailScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.PlaylistDetailScreen
import com.example.ui.viewmodel.LibraryViewModel

object PrismPlayRoutes {
    const val HOME = "home"
    const val FOLDER_DETAIL = "folder/{folderId}"
    const val PLAYLIST_DETAIL = "playlist/{playlistId}"
    const val PLAYER = "player"

    fun folderDetail(folderId: String): String = "folder/${Uri.encode(folderId)}"
    fun playlistDetail(playlistId: Long): String = "playlist/$playlistId"
}

@Composable
fun PrismPlayNavGraph(
    libraryViewModel: LibraryViewModel
) {
    val navController = rememberNavController()
    val activeQueue by libraryViewModel.activeQueue.collectAsStateWithLifecycle()

    NavHost(
        navController = navController,
        startDestination = PrismPlayRoutes.HOME
    ) {
        composable(PrismPlayRoutes.HOME) {
            HomeScreen(
                viewModel = libraryViewModel,
                onOpenFolder = { folderId ->
                    navController.navigate(PrismPlayRoutes.folderDetail(folderId))
                },
                onOpenPlaylist = { playlistId ->
                    navController.navigate(PrismPlayRoutes.playlistDetail(playlistId))
                },
                onStartPlayer = {
                    navController.navigate(PrismPlayRoutes.PLAYER) {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable(
            route = PrismPlayRoutes.FOLDER_DETAIL,
            arguments = listOf(navArgument("folderId") { type = NavType.StringType })
        ) { backStackEntry ->
            val encodedId = backStackEntry.arguments?.getString("folderId") ?: ""
            val folderId = Uri.decode(encodedId)
            FolderDetailScreen(
                folderId = folderId,
                viewModel = libraryViewModel,
                onBack = { navController.popBackStack() },
                onStartPlayer = {
                    navController.navigate(PrismPlayRoutes.PLAYER) {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable(
            route = PrismPlayRoutes.PLAYLIST_DETAIL,
            arguments = listOf(navArgument("playlistId") { type = NavType.LongType })
        ) { backStackEntry ->
            val playlistId = backStackEntry.arguments?.getLong("playlistId") ?: -1L
            PlaylistDetailScreen(
                playlistId = playlistId,
                viewModel = libraryViewModel,
                onBack = { navController.popBackStack() },
                onStartPlayer = {
                    navController.navigate(PrismPlayRoutes.PLAYER) {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable(PrismPlayRoutes.PLAYER) {
            val queue = activeQueue
            if (queue != null && queue.videos.isNotEmpty()) {
                PlayerScreen(
                    queue = queue,
                    onSaveProgress = { videoIndex, positionMs, durationMs ->
                        queue.videos.getOrNull(videoIndex)?.let { video ->
                            libraryViewModel.savePlaybackProgress(
                                video = video,
                                positionMs = positionMs,
                                durationMs = durationMs
                            )
                        }
                    },
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}
