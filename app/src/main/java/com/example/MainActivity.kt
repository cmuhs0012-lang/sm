package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.PrismPlayDatabase
import com.example.data.repository.MediaStoreVideoScanner
import com.example.data.repository.VideoLibraryRepository
import com.example.ui.navigation.PrismPlayNavGraph
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.PrismPlayTheme
import com.example.ui.viewmodel.LibraryViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        val database = PrismPlayDatabase.getInstance(applicationContext)
        val scanner = MediaStoreVideoScanner(applicationContext)
        val repository = VideoLibraryRepository(
            scanner = scanner,
            historyDao = database.playbackHistoryDao(),
            playlistDao = database.playlistDao()
        )
        val factory = LibraryViewModel.Factory(repository)

        setContent {
            PrismPlayTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = ObsidianBg
                ) {
                    val libraryViewModel: LibraryViewModel = viewModel(factory = factory)
                    PrismPlayNavGraph(libraryViewModel = libraryViewModel)
                }
            }
        }
    }
}
