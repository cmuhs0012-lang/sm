package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.provider.Settings
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeMute
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.model.AspectRatioMode
import com.example.ui.viewmodel.PlaybackQueue
import com.example.util.formatDuration
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private enum class HudOverlayType {
    BRIGHTNESS,
    VOLUME
}

private data class SeekIndicatorState(
    val isForward: Boolean,
    val triggerId: Long
)

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    queue: PlaybackQueue,
    onSaveProgress: (videoIndex: Int, positionMs: Long, durationMs: Long) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current

    BackHandler(onBack = onBack)

    // System bars immersive mode + restore brightness on dispose
    DisposableEffect(activity, view) {
        val window = activity?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.show(WindowInsetsCompat.Type.systemBars())
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                val attrs = window.attributes
                attrs.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                window.attributes = attrs
            }
        }
    }

    val audioManager = remember {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }

    var currentIndex by remember(queue) { mutableIntStateOf(queue.startIndex.coerceIn(0, queue.videos.lastIndex)) }
    var isPlaying by remember { mutableStateOf(true) }
    var currentPositionMs by remember(queue) { mutableLongStateOf(queue.initialPositionMs) }
    var durationMs by remember(queue) {
        mutableLongStateOf(queue.videos.getOrNull(queue.startIndex)?.durationMs ?: 0L)
    }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableLongStateOf(0L) }

    var controlsVisible by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var unlockButtonVisible by remember { mutableStateOf(false) }
    var aspectRatioMode by remember { mutableStateOf(AspectRatioMode.FIT) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var speedMenuExpanded by remember { mutableStateOf(false) }

    // Gesture HUD states
    var activeHud by remember { mutableStateOf<HudOverlayType?>(null) }
    var hudFraction by remember { mutableFloatStateOf(0.5f) }
    var hudTriggerCounter by remember { mutableLongStateOf(0L) }
    var seekIndicator by remember { mutableStateOf<SeekIndicatorState?>(null) }

    // Initialize initial brightness fraction safely
    var brightnessFraction by remember {
        val currentWindowBrightness = activity?.window?.attributes?.screenBrightness ?: -1f
        val initial = if (currentWindowBrightness in 0f..1f) {
            currentWindowBrightness
        } else {
            val sys = runCatching {
                Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
            }.getOrDefault(128)
            (sys / 255f).coerceIn(0.05f, 1f)
        }
        mutableFloatStateOf(initial)
    }

    var volumeAccumulator by remember {
        val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        mutableFloatStateOf(cur.toFloat() / maxVolume.toFloat())
    }

    val exoPlayer = remember(queue) {
        ExoPlayer.Builder(context)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true
            )
            .build()
            .apply {
                val items = queue.videos.map { video ->
                    MediaItem.Builder()
                        .setUri(Uri.parse(video.uri))
                        .setMediaId(video.uri)
                        .build()
                }
                setMediaItems(items, queue.startIndex, queue.initialPositionMs)
                prepare()
                playWhenReady = true
            }
    }

    // Listen to ExoPlayer events
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (!playing) {
                    val idx = exoPlayer.currentMediaItemIndex
                    val dur = exoPlayer.duration.takeIf { it > 0L }
                        ?: queue.videos.getOrNull(idx)?.durationMs ?: 0L
                    onSaveProgress(idx, exoPlayer.currentPosition, dur)
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val previousIndex = currentIndex
                if (previousIndex in queue.videos.indices) {
                    val prevDur = queue.videos[previousIndex].durationMs
                    onSaveProgress(previousIndex, prevDur, prevDur)
                }
                currentIndex = exoPlayer.currentMediaItemIndex.coerceIn(0, queue.videos.lastIndex)
                durationMs = exoPlayer.duration.takeIf { it > 0L }
                    ?: queue.videos.getOrNull(currentIndex)?.durationMs ?: 0L
                currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    val dur = exoPlayer.duration
                    if (dur > 0L) durationMs = dur
                } else if (playbackState == Player.STATE_ENDED) {
                    val idx = exoPlayer.currentMediaItemIndex
                    val dur = exoPlayer.duration.takeIf { it > 0L }
                        ?: queue.videos.getOrNull(idx)?.durationMs ?: 0L
                    onSaveProgress(idx, dur, dur)
                    controlsVisible = true
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            val idx = exoPlayer.currentMediaItemIndex
            val pos = exoPlayer.currentPosition
            val dur = exoPlayer.duration.takeIf { it > 0L }
                ?: queue.videos.getOrNull(idx)?.durationMs ?: 0L
            onSaveProgress(idx, pos, dur)
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Pause cleanly on lifecycle background
    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                val idx = exoPlayer.currentMediaItemIndex
                val pos = exoPlayer.currentPosition
                val dur = exoPlayer.duration.takeIf { it > 0L }
                    ?: queue.videos.getOrNull(idx)?.durationMs ?: 0L
                onSaveProgress(idx, pos, dur)
                exoPlayer.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Poll position and periodically persist progress
    LaunchedEffect(exoPlayer) {
        var tick = 0
        while (true) {
            if (!isScrubbing) {
                currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                val dur = exoPlayer.duration
                if (dur > 0L) durationMs = dur
            }
            if (exoPlayer.isPlaying && tick % 6 == 0) {
                onSaveProgress(currentIndex, exoPlayer.currentPosition, durationMs)
            }
            tick++
            delay(400L)
        }
    }

    // Auto-hide controls
    LaunchedEffect(controlsVisible, isPlaying, isScrubbing, speedMenuExpanded, isLocked) {
        if (controlsVisible && isPlaying && !isScrubbing && !speedMenuExpanded && !isLocked) {
            delay(3500L)
            controlsVisible = false
        }
    }

    // Auto-hide unlock pill when locked
    LaunchedEffect(unlockButtonVisible, isLocked) {
        if (isLocked && unlockButtonVisible) {
            delay(2800L)
            unlockButtonVisible = false
        }
    }

    // Auto-hide brightness / volume HUD
    LaunchedEffect(hudTriggerCounter) {
        if (activeHud != null) {
            delay(1100L)
            activeHud = null
        }
    }

    // Auto-hide double-tap seek indicator
    LaunchedEffect(seekIndicator) {
        if (seekIndicator != null) {
            delay(750L)
            seekIndicator = null
        }
    }

    val currentVideo = queue.videos.getOrNull(currentIndex)
    val hasPrevious = currentIndex > 0
    val hasNext = currentIndex < queue.videos.lastIndex
    val speedOptions = remember { listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Hardware-accelerated Media3 PlayerView
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    player = exoPlayer
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { playerView ->
                playerView.player = exoPlayer
                playerView.resizeMode = when (aspectRatioMode) {
                    AspectRatioMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                    AspectRatioMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                    AspectRatioMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Gesture detection layer
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(isLocked) {
                    detectTapGestures(
                        onTap = {
                            if (isLocked) {
                                unlockButtonVisible = !unlockButtonVisible
                            } else {
                                controlsVisible = !controlsVisible
                            }
                        },
                        onDoubleTap = { offset ->
                            if (isLocked) return@detectTapGestures
                            val isRightSide = offset.x >= size.width / 2f
                            if (isRightSide) {
                                val target = (exoPlayer.currentPosition + 10_000L)
                                    .coerceAtMost(durationMs.coerceAtLeast(0L))
                                exoPlayer.seekTo(target)
                                currentPositionMs = target
                                seekIndicator = SeekIndicatorState(
                                    isForward = true,
                                    triggerId = System.currentTimeMillis()
                                )
                            } else {
                                val target = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                                exoPlayer.seekTo(target)
                                currentPositionMs = target
                                seekIndicator = SeekIndicatorState(
                                    isForward = false,
                                    triggerId = System.currentTimeMillis()
                                )
                            }
                        }
                    )
                }
                .pointerInput(isLocked) {
                    var dragIsLeft = true
                    detectVerticalDragGestures(
                        onDragStart = { offset ->
                            if (!isLocked) {
                                dragIsLeft = offset.x < size.width / 2f
                                if (!dragIsLeft) {
                                    volumeAccumulator = audioManager
                                        .getStreamVolume(AudioManager.STREAM_MUSIC)
                                        .toFloat() / maxVolume.toFloat()
                                }
                            }
                        },
                        onVerticalDrag = { change, dragAmount ->
                            if (isLocked) return@detectVerticalDragGestures
                            change.consume()
                            val delta = -dragAmount / (size.height.coerceAtLeast(1) * 0.7f)
                            if (dragIsLeft) {
                                brightnessFraction = (brightnessFraction + delta).coerceIn(0.01f, 1f)
                                activity?.window?.let { win ->
                                    val attrs = win.attributes
                                    attrs.screenBrightness = brightnessFraction
                                    win.attributes = attrs
                                }
                                hudFraction = brightnessFraction
                                activeHud = HudOverlayType.BRIGHTNESS
                                hudTriggerCounter++
                            } else {
                                volumeAccumulator = (volumeAccumulator + delta).coerceIn(0f, 1f)
                                val targetVol = (volumeAccumulator * maxVolume).roundToInt()
                                    .coerceIn(0, maxVolume)
                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                hudFraction = volumeAccumulator
                                activeHud = HudOverlayType.VOLUME
                                hudTriggerCounter++
                            }
                        }
                    )
                }
        )

        // Double-tap seek visual feedback
        AnimatedVisibility(
            visible = seekIndicator != null && !isLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            seekIndicator?.let { state ->
                Box(modifier = Modifier.fillMaxSize()) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .align(if (state.isForward) Alignment.CenterEnd else Alignment.CenterStart)
                            .padding(horizontal = 40.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (state.isForward) Icons.Rounded.Forward10 else Icons.Rounded.Replay10,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (state.isForward) "+10s" else "-10s",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }

        // Brightness / Volume gesture HUD pill
        AnimatedVisibility(
            visible = activeHud != null && !isLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 64.dp)
        ) {
            activeHud?.let { hudType ->
                Surface(
                    color = Color.Black.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.width(200.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = when (hudType) {
                                    HudOverlayType.BRIGHTNESS -> Icons.Rounded.BrightnessHigh
                                    HudOverlayType.VOLUME -> if (hudFraction <= 0.01f) {
                                        Icons.AutoMirrored.Rounded.VolumeMute
                                    } else {
                                        Icons.AutoMirrored.Rounded.VolumeUp
                                    }
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "${if (hudType == HudOverlayType.BRIGHTNESS) "Brightness" else "Volume"} ${(hudFraction * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White
                            )
                        }
                        LinearProgressIndicator(
                            progress = { hudFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = Color.White.copy(alpha = 0.25f),
                            strokeCap = StrokeCap.Round
                        )
                    }
                }
            }
        }

        // Main Player Controls Overlay
        AnimatedVisibility(
            visible = controlsVisible && !isLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.75f),
                                Color.Black.copy(alpha = 0.22f),
                                Color.Black.copy(alpha = 0.85f)
                            )
                        )
                    )
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                // Top Control Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("player_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentVideo?.title ?: "Playing Video",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val queueText = buildString {
                            queue.sourceLabel?.let { append(it) }
                            if (queue.videos.size > 1) {
                                if (isNotEmpty()) append(" • ")
                                append("${currentIndex + 1} of ${queue.videos.size}")
                            }
                        }
                        if (queueText.isNotBlank()) {
                            Text(
                                text = queueText,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Aspect Ratio Toggle (Fit, Fill, Zoom)
                    Surface(
                        color = Color.White.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { aspectRatioMode = aspectRatioMode.next() }
                            .testTag("player_aspect_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AspectRatio,
                                contentDescription = "Aspect ratio",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = aspectRatioMode.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    // Playback Speed Selector (0.5x to 2.0x)
                    Box {
                        Surface(
                            color = Color.White.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { speedMenuExpanded = true }
                                .testTag("player_speed_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Speed,
                                    contentDescription = "Playback speed",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "${playbackSpeed}x",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = speedMenuExpanded,
                            onDismissRequest = { speedMenuExpanded = false }
                        ) {
                            speedOptions.forEach { speed ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "${speed}x",
                                            color = if (speed == playbackSpeed) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                    },
                                    onClick = {
                                        playbackSpeed = speed
                                        exoPlayer.setPlaybackSpeed(speed)
                                        speedMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    // Screen Lock Button
                    IconButton(
                        onClick = {
                            isLocked = true
                            controlsVisible = false
                            unlockButtonVisible = true
                        },
                        modifier = Modifier.testTag("player_lock_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LockOpen,
                            contentDescription = "Lock screen",
                            tint = Color.White
                        )
                    }
                }

                // Center Transport Controls
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    IconButton(
                        onClick = {
                            if (hasPrevious) {
                                exoPlayer.seekToPreviousMediaItem()
                            }
                        },
                        enabled = hasPrevious,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("player_previous_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Previous video",
                            tint = if (hasPrevious) Color.White else Color.White.copy(alpha = 0.3f),
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            val target = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                            exoPlayer.seekTo(target)
                            currentPositionMs = target
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("player_rewind_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Replay10,
                            contentDescription = "Rewind 10 seconds",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .clickable {
                                if (exoPlayer.isPlaying) {
                                    exoPlayer.pause()
                                } else {
                                    if (exoPlayer.playbackState == Player.STATE_ENDED) {
                                        exoPlayer.seekTo(0L)
                                    }
                                    exoPlayer.play()
                                }
                            }
                            .testTag("player_play_pause_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(38.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            val target = (exoPlayer.currentPosition + 10_000L)
                                .coerceAtMost(durationMs.coerceAtLeast(0L))
                            exoPlayer.seekTo(target)
                            currentPositionMs = target
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("player_forward_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Forward10,
                            contentDescription = "Forward 10 seconds",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            if (hasNext) {
                                exoPlayer.seekToNextMediaItem()
                            }
                        },
                        enabled = hasNext,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("player_next_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Next video",
                            tint = if (hasNext) Color.White else Color.White.copy(alpha = 0.3f),
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }

                // Bottom Timeline Scrubber Bar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    val displayedPos = if (isScrubbing) scrubPositionMs else currentPositionMs
                    val safeMax = durationMs.coerceAtLeast(1L).toFloat()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = formatDuration(displayedPos),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                        Text(
                            text = formatDuration(durationMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.75f)
                        )
                    }

                    Slider(
                        value = displayedPos.toFloat().coerceIn(0f, safeMax),
                        onValueChange = { value ->
                            isScrubbing = true
                            scrubPositionMs = value.toLong()
                        },
                        onValueChangeFinished = {
                            exoPlayer.seekTo(scrubPositionMs)
                            currentPositionMs = scrubPositionMs
                            isScrubbing = false
                        },
                        valueRange = 0f..safeMax,
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("player_seek_slider")
                    )
                }
            }
        }

        // Screen Lock Floating Unlock Pill
        AnimatedVisibility(
            visible = isLocked && unlockButtonVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(bottom = 32.dp)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.82f),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .clickable {
                        isLocked = false
                        unlockButtonVisible = false
                        controlsVisible = true
                    }
                    .testTag("player_unlock_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.unlock_controls),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                }
            }
        }
    }
}
