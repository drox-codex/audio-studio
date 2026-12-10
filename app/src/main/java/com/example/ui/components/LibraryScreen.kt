package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AlbumGroup
import com.example.model.ArtistGroup
import com.example.model.AudioTrack
import com.example.model.FolderGroup
import com.example.model.LibraryTab
import com.example.ui.AudioStudioUiState
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioCardBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun LibraryScreen(
    uiState: AudioStudioUiState,
    onRequestPermission: () -> Unit,
    onOpenAudioFile: () -> Unit,
    onSelectTab: (LibraryTab) -> Unit,
    onOpenAlbum: (AlbumGroup) -> Unit,
    onOpenArtist: (ArtistGroup) -> Unit,
    onOpenFolder: (FolderGroup) -> Unit,
    onNavigateBackGroup: () -> Boolean,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onRescanLibrary: () -> Unit,
    onPlayTrack: (AudioTrack) -> Unit,
    onEditTrack: (AudioTrack) -> Unit,
    onPlayNext: (AudioTrack) -> Unit,
    onShowTrackInfo: (AudioTrack) -> Unit,
    bottomContentPadding: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    val inDrillDown = uiState.selectedAlbum != null ||
        uiState.selectedArtist != null ||
        uiState.selectedFolder != null ||
        uiState.searchVisible

    BackHandler(enabled = inDrillDown) {
        onNavigateBackGroup()
    }

    Column(modifier = modifier.fillMaxSize()) {
        AudioStudioHeader(
            searchVisible = uiState.searchVisible,
            searchQuery = uiState.searchQuery,
            onToggleSearch = onToggleSearch,
            onSearchQueryChange = onSearchQueryChange,
            onOpenAudioFile = onOpenAudioFile,
            onRescanLibrary = onRescanLibrary
        )

        LibraryTabRow(
            selectedTab = uiState.selectedTab,
            onSelectTab = onSelectTab
        )

        val drillTitle = when {
            uiState.selectedTab == LibraryTab.ALBUMS && uiState.selectedAlbum != null ->
                uiState.selectedAlbum.name
            uiState.selectedTab == LibraryTab.ARTISTS && uiState.selectedArtist != null ->
                uiState.selectedArtist.name
            uiState.selectedTab == LibraryTab.FOLDERS && uiState.selectedFolder != null ->
                uiState.selectedFolder.name
            else -> null
        }

        if (drillTitle != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { onNavigateBackGroup() },
                    modifier = Modifier.testTag("group_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = TextPrimary
                    )
                }
                Text(
                    text = drillTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        when {
            uiState.isScanningLibrary -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = ElectricBlue)
                }
            }

            !uiState.hasAudioPermission && uiState.combinedTracks.isEmpty() -> {
                LibraryEmptyOrPermissionState(
                    title = stringResource(R.string.permission_title),
                    subtitle = stringResource(R.string.permission_body),
                    primaryLabel = stringResource(R.string.grant_permission),
                    onPrimaryClick = onRequestPermission,
                    secondaryLabel = stringResource(R.string.open_audio_file),
                    onSecondaryClick = onOpenAudioFile,
                    modifier = Modifier.padding(bottom = bottomContentPadding)
                )
            }

            uiState.combinedTracks.isEmpty() -> {
                LibraryEmptyOrPermissionState(
                    title = stringResource(R.string.empty_library_title),
                    subtitle = stringResource(R.string.empty_library_subtitle),
                    primaryLabel = stringResource(R.string.open_audio_file),
                    onPrimaryClick = onOpenAudioFile,
                    secondaryLabel = stringResource(R.string.grant_permission),
                    onSecondaryClick = onRescanLibrary,
                    modifier = Modifier.padding(bottom = bottomContentPadding)
                )
            }

            uiState.selectedTab == LibraryTab.ALBUMS && uiState.selectedAlbum == null -> {
                val q = uiState.searchQuery.trim().lowercase()
                val albums = if (q.isEmpty()) uiState.albums else {
                    uiState.albums.filter {
                        it.name.lowercase().contains(q) || it.artist.lowercase().contains(q)
                    }
                }
                LazyColumn(
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 8.dp,
                        bottom = bottomContentPadding + 16.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(albums, key = { "${it.albumId}_${it.name}" }) { album ->
                        GroupRowCard(
                            title = album.name,
                            subtitle = "${album.artist} • ${album.trackCount} tracks",
                            icon = Icons.Default.Album,
                            artUri = album.albumArtUri,
                            onClick = { onOpenAlbum(album) }
                        )
                    }
                }
            }

            uiState.selectedTab == LibraryTab.ARTISTS && uiState.selectedArtist == null -> {
                val q = uiState.searchQuery.trim().lowercase()
                val artists = if (q.isEmpty()) uiState.artists else {
                    uiState.artists.filter { it.name.lowercase().contains(q) }
                }
                LazyColumn(
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 8.dp,
                        bottom = bottomContentPadding + 16.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(artists, key = { it.name }) { artist ->
                        GroupRowCard(
                            title = artist.name,
                            subtitle = "${artist.albumCount} albums • ${artist.trackCount} tracks",
                            icon = Icons.Default.Person,
                            artUri = null,
                            onClick = { onOpenArtist(artist) }
                        )
                    }
                }
            }

            uiState.selectedTab == LibraryTab.FOLDERS && uiState.selectedFolder == null -> {
                val q = uiState.searchQuery.trim().lowercase()
                val folders = if (q.isEmpty()) uiState.folders else {
                    uiState.folders.filter {
                        it.name.lowercase().contains(q) || it.path.lowercase().contains(q)
                    }
                }
                LazyColumn(
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 8.dp,
                        bottom = bottomContentPadding + 16.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(folders, key = { it.path }) { folder ->
                        GroupRowCard(
                            title = folder.name,
                            subtitle = "${folder.path} • ${folder.trackCount} tracks",
                            icon = Icons.Default.Folder,
                            artUri = null,
                            onClick = { onOpenFolder(folder) }
                        )
                    }
                }
            }

            else -> {
                val songs = uiState.displayedSongs
                if (songs.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = bottomContentPadding),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No matching songs",
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextSecondary
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.testTag("songs_list"),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = bottomContentPadding + 16.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(songs, key = { it.uri.toString() }) { track ->
                            val isCurrent = uiState.currentTrack?.uri == track.uri
                            SongRowCard(
                                track = track,
                                isActive = isCurrent,
                                isPlaying = isCurrent && uiState.isPlaying,
                                onPlay = { onPlayTrack(track) },
                                onEdit = { onEditTrack(track) },
                                onPlayNext = { onPlayNext(track) },
                                onTrackInfo = { onShowTrackInfo(track) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SongRowCard(
    track: AudioTrack,
    isActive: Boolean,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onEdit: () -> Unit,
    onPlayNext: () -> Unit,
    onTrackInfo: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    val borderColor = if (isActive) ElectricBlue else StudioCardBorder

    Surface(
        color = StudioSurface,
        shape = shape,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, borderColor, shape)
            .clip(shape)
            .clickable(onClick = onPlay)
            .testTag("song_card_${track.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                TrackArtwork(artUri = track.albumArtUri, size = 52.dp, cornerRadius = 10.dp)
                if (isActive) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(ElectricBlue.copy(alpha = 0.25f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.GraphicEq else Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = TextPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isActive) ElectricBlue else TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${track.artist} • ${formatTimeMs(track.durationMs)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("song_options_${track.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.cd_more_options),
                        tint = TextSecondary
                    )
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = StudioSurfaceElevated
                ) {
                    DropdownMenuItem(
                        text = { Text("Play", color = TextPrimary) },
                        leadingIcon = { Icon(Icons.Default.PlayArrow, null, tint = ElectricBlue) },
                        onClick = {
                            menuExpanded = false
                            onPlay()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Open in Audio Studio", color = TextPrimary) },
                        leadingIcon = { Icon(Icons.Default.Tune, null, tint = ElectricBlue) },
                        onClick = {
                            menuExpanded = false
                            onEdit()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Play Next", color = TextPrimary) },
                        leadingIcon = { Icon(Icons.Default.QueueMusic, null, tint = TextSecondary) },
                        onClick = {
                            menuExpanded = false
                            onPlayNext()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Track Info", color = TextPrimary) },
                        leadingIcon = { Icon(Icons.Default.Info, null, tint = TextSecondary) },
                        onClick = {
                            menuExpanded = false
                            onTrackInfo()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupRowCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    artUri: Any?,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        color = StudioSurface,
        shape = shape,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, StudioCardBorder, shape)
            .clip(shape)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (artUri != null) {
                TrackArtwork(artUri = artUri, size = 48.dp, cornerRadius = 10.dp)
            } else {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(StudioCard),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = ElectricBlue)
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun LibraryEmptyOrPermissionState(
    title: String,
    subtitle: String,
    primaryLabel: String,
    onPrimaryClick: () -> Unit,
    secondaryLabel: String,
    onSecondaryClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(StudioSurfaceElevated)
                .border(1.dp, StudioCardBorder, RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.LibraryMusic,
                contentDescription = null,
                tint = ElectricBlue,
                modifier = Modifier.size(34.dp)
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(22.dp))

        Button(
            onClick = onPrimaryClick,
            colors = ButtonDefaults.buttonColors(
                containerColor = ElectricBlue,
                contentColor = TextPrimary
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("primary_library_cta")
        ) {
            Text(text = primaryLabel, style = MaterialTheme.typography.labelLarge)
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedButton(
            onClick = onSecondaryClick,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("secondary_library_cta")
        ) {
            Icon(
                imageVector = Icons.Default.FolderOpen,
                contentDescription = null,
                tint = ElectricBlue,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.size(8.dp))
            Text(
                text = secondaryLabel,
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary
            )
        }
    }
}
