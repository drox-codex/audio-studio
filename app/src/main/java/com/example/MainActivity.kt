package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.AudioStudioViewModel
import com.example.ui.components.ExpandedAudioEditorSheet
import com.example.ui.components.LibraryScreen
import com.example.ui.components.MiniPlayerBar
import com.example.ui.components.formatTimeMs
import com.example.ui.theme.AudioStudioTheme
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            AudioStudioTheme {
                AudioStudioRoot()
            }
        }
    }
}

@Composable
fun AudioStudioRoot(
    viewModel: AudioStudioViewModel = viewModel(
        factory = AudioStudioViewModel.factory(LocalContext.current)
    )
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onPermissionChanged(granted)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    val openAudioFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewModel.importAudioUri(uri, openInEditor = false)
        }
    }

    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            audioPermission
        ) == PackageManager.PERMISSION_GRANTED
        viewModel.onPermissionChanged(granted)
        if (!granted) {
            permissionLauncher.launch(audioPermission)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val notifGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!notifGranted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    Scaffold(
        containerColor = StudioBackground,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { _ ->
        Box(modifier = Modifier.fillMaxSize()) {
            LibraryScreen(
                uiState = uiState,
                onRequestPermission = { permissionLauncher.launch(audioPermission) },
                onOpenAudioFile = { openAudioFileLauncher.launch(arrayOf("audio/*")) },
                onSelectTab = viewModel::selectTab,
                onOpenAlbum = viewModel::openAlbum,
                onOpenArtist = viewModel::openArtist,
                onOpenFolder = viewModel::openFolder,
                onNavigateBackGroup = viewModel::navigateBackFromGroup,
                onToggleSearch = viewModel::toggleSearch,
                onSearchQueryChange = viewModel::updateSearchQuery,
                onRescanLibrary = viewModel::refreshLibrary,
                onPlayTrack = { track ->
                    viewModel.selectTrack(track, autoPlay = true, expandEditor = false)
                },
                onEditTrack = { track ->
                    viewModel.selectTrack(track, autoPlay = true, expandEditor = true)
                },
                onPlayNext = viewModel::playNext,
                onShowTrackInfo = viewModel::showTrackInfo,
                bottomContentPadding = if (uiState.currentTrack != null) 88.dp else 16.dp,
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            )

            // Fixed Mini Player at bottom of home screen
            if (uiState.currentTrack != null && !uiState.isEditorExpanded) {
                MiniPlayerBar(
                    track = uiState.currentTrack!!,
                    isPlaying = uiState.isPlaying,
                    currentPositionMs = uiState.currentPositionMs,
                    durationMs = uiState.durationMs,
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onSkipNext = viewModel::skipNext,
                    onExpandEditor = { viewModel.setEditorExpanded(true) },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }

            // Expanded Audio Studio Editor (only shown when Mini Player is expanded)
            AnimatedVisibility(
                visible = uiState.isEditorExpanded && uiState.currentTrack != null,
                enter = slideInVertically(initialOffsetY = { it }),
                exit = slideOutVertically(targetOffsetY = { it }),
                modifier = Modifier.fillMaxSize()
            ) {
                ExpandedAudioEditorSheet(
                    uiState = uiState,
                    onCollapse = { viewModel.setEditorExpanded(false) },
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onSeekMs = viewModel::seekToMs,
                    onSeekRelativeMs = viewModel::seekRelativeMs,
                    onSkipPrevious = viewModel::skipPrevious,
                    onSkipNext = viewModel::skipNext,
                    onToggleShuffle = viewModel::toggleShuffle,
                    onCycleRepeat = viewModel::cycleRepeatMode,
                    onSelectionChange = viewModel::updateSelection,
                    onSpeedChange = viewModel::setSpeed,
                    onPitchChange = viewModel::setPitchSemitones,
                    onToggleVarispeed = viewModel::toggleVarispeed,
                    onVolumeChange = viewModel::setVolume,
                    onToggleReversed = viewModel::toggleReversed,
                    onToggleAbLoop = viewModel::toggleAbLoop,
                    onTrimSelection = viewModel::trimToSelection,
                    onCutSelection = viewModel::cutSelection,
                    onUndoEdit = viewModel::undoEdit,
                    onFadeChange = viewModel::setFadeDurations,
                    onEqBandChange = viewModel::setEqBand,
                    onSelectEqPreset = viewModel::selectEqPreset,
                    onResetEffects = viewModel::resetEditorEffects,
                    onExportAudio = viewModel::exportAudio,
                    onDismissExport = viewModel::dismissExportState,
                    onShareExportedUri = { uri, fmt ->
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = fmt.mimeType
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share Audio"))
                    }
                )
            }
        }
    }

    // Track Info Dialog from Song Options Menu
    uiState.trackInfoDialog?.let { track ->
        AlertDialog(
            onDismissRequest = { viewModel.showTrackInfo(null) },
            containerColor = StudioSurfaceElevated,
            title = {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
            },
            text = {
                Column(modifier = Modifier.padding(top = 4.dp)) {
                    Text("Artist: ${track.artist}", color = TextSecondary)
                    Text("Album: ${track.album}", color = TextSecondary)
                    Text("Duration: ${formatTimeMs(track.durationMs)}", color = TextSecondary)
                    Text("Sample Rate: ${track.sampleRate} Hz", color = TextSecondary)
                    Text("Format: ${track.mimeType}", color = TextSecondary)
                    Text("Folder: ${track.folderPath}", color = TextSecondary)
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.showTrackInfo(null) }) {
                    Text("Close", color = ElectricBlue)
                }
            }
        )
    }
}
