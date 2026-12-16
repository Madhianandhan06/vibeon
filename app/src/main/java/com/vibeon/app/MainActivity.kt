package com.vibeon.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Image
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Slider
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.vibeon.app.data.model.Song
import com.vibeon.app.ui.AppScreen
import com.vibeon.app.ui.PlayerViewModel
import com.vibeon.app.ui.RepeatMode
import com.vibeon.app.ui.SearchSort
import com.vibeon.app.playback.AudioMode

private val Purple = Color(0xFF7C4DFF)
private val DeepPurple = Color(0xFF26144F)
private val SurfaceDark = Color(0xFF15151E)
private val AccentGreen = Color(0xFF1ED760)

class MainActivity : ComponentActivity() {
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent {
            VibeonTheme {
                val playerViewModel: PlayerViewModel = viewModel()
                val player by playerViewModel.uiState.collectAsState()

                BackHandler(enabled = player.nowPlayingOpen) {
                    playerViewModel.openNowPlaying(false)
                }

                if (player.nowPlayingOpen) {
                    FullScreenPlayer(
                        state = player,
                        progressFlow = playerViewModel.progressState,
                        onDismiss = { playerViewModel.openNowPlaying(false) },
                        onToggle = playerViewModel::togglePlayback,
                        onNext = playerViewModel::next,
                        onPrevious = playerViewModel::previous,
                        onShuffle = playerViewModel::toggleShuffle,
                        onRepeat = playerViewModel::cycleRepeatMode,
                        onSeek = playerViewModel::seekTo,
                        onSeekBy = playerViewModel::seekBy,
                        onSleepTimer = playerViewModel::setSleepTimer,
                        onAudioMode = playerViewModel::setAudioMode,
                        onNavigate = { screen ->
                            playerViewModel.openNowPlaying(false)
                            playerViewModel.selectScreen(screen)
                        },
                        onFavorite = playerViewModel::toggleFavorite
                    )
                } else {
                    Scaffold(
                        containerColor = SurfaceDark,
                        bottomBar = {
                            Column {
                                if (player.title.isNotBlank()) {
                                    MiniPlayer(
                                        state = player,
                                        onToggle = playerViewModel::togglePlayback,
                                        onFavorite = playerViewModel::toggleFavorite,
                                        onSwipePrevious = playerViewModel::previous,
                                        onSwipeNext = playerViewModel::next,
                                        onOpen = { playerViewModel.openNowPlaying(true) }
                                    )
                                }
                                NavigationBar(containerColor = Color(0xFF1E1E29)) {
                                    AppScreen.entries.forEach { screen ->
                                        NavigationBarItem(
                                            selected = player.selectedScreen == screen,
                                            onClick = { playerViewModel.selectScreen(screen) },
                                            icon = {
                                                Icon(
                                                    imageVector = screen.icon,
                                                    contentDescription = screen.label
                                                )
                                            },
                                            label = { Text(screen.label) }
                                        )
                                    }
                                }
                            }
                        }
                    ) { padding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(padding)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(DeepPurple, SurfaceDark, Color(0xFF101016))
                                    )
                                )
                        ) {
                            when (player.selectedScreen) {
                                AppScreen.Home -> LibraryScreen(
                                    player = player,
                                    onPlay = playerViewModel::play,
                                    onFavorite = playerViewModel::toggleFavorite,
                                    onRetry = playerViewModel::retry
                                )
                                AppScreen.Search -> SearchScreen(
                                    player = player,
                                    onQuery = playerViewModel::setQuery,
                                    onGenre = playerViewModel::selectSearchGenre,
                                    onSort = playerViewModel::selectSearchSort,
                                    onPlay = playerViewModel::play,
                                    onFavorite = playerViewModel::toggleFavorite
                                )
                                AppScreen.Favorites -> FavoritesScreen(
                                    player = player,
                                    onPlay = playerViewModel::play,
                                    onFavorite = playerViewModel::toggleFavorite
                                )
                                AppScreen.Library -> LibraryScreenView(
                                    player = player,
                                    onPlay = playerViewModel::play,
                                    onFavorite = playerViewModel::toggleFavorite,
                                    onCreate = playerViewModel::createLibrary,
                                    onSelect = playerViewModel::selectLibrary,
                                    onToggleSong = playerViewModel::toggleLibrarySong
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
private val AppScreen.label: String
    get() = when (this) {
        AppScreen.Home -> "Home"
        AppScreen.Search -> "Search"
        AppScreen.Favorites -> "Favorites"
        AppScreen.Library -> "Library"
    }

private val AppScreen.icon
    get() = when (this) {
        AppScreen.Home -> Icons.Filled.Home
        AppScreen.Search -> Icons.Filled.Search
        AppScreen.Favorites -> Icons.Filled.Favorite
        AppScreen.Library -> Icons.Filled.LibraryMusic
    }

@Composable
private fun VibeonTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = androidx.compose.material3.darkColorScheme(
            primary = Purple,
            onPrimary = Color.White,
            background = SurfaceDark,
            surface = Color(0xFF181820),
            onSurface = Color.White,
            surfaceVariant = Color(0xFF24242F)
        ),
        content = content
    )
}

@Composable
private fun LibraryScreen(
    player: com.vibeon.app.ui.PlayerUiState,
    onPlay: (Song) -> Unit,
    onFavorite: (Song) -> Unit,
    onRetry: () -> Unit
) {
    if (player.isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = AccentGreen)
        }
        return
    }
    if (player.error != null) {
        EmptyState(player.error, "Check your connection and try again.", onRetry)
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 20.dp)
    ) {
        item {
            player.featuredSong?.let {
                FeaturedHero(it, onPlay, onFavorite, it.id in player.favoriteIds)
            }
        }
        item { SectionTitle("Your music", "${player.songs.size} songs") }
        items(player.songs, key = { it.id }) { song ->
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                SongCard(song, song.id in player.favoriteIds, onPlay, onFavorite)
            }
        }
    }
}

@Composable
private fun SearchScreen(
    player: com.vibeon.app.ui.PlayerUiState,
    onQuery: (String) -> Unit,
    onGenre: (String) -> Unit,
    onSort: (SearchSort) -> Unit,
    onPlay: (Song) -> Unit,
    onFavorite: (Song) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Header("Search", "Find songs, artists, albums")
        OutlinedTextField(
            value = player.query,
            onValueChange = onQuery,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            placeholder = { Text("Search your library") },
            singleLine = true
        )
        GenreRow(player.genres, player.searchGenre, onGenre)
        LazyRow(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(SearchSort.entries) { sort ->
                FilterChip(
                    selected = player.searchSort == sort,
                    onClick = { onSort(sort) },
                    label = { Text(sort.name) }
                )
            }
        }
        ContentList(player, onPlay, onFavorite, {})
    }
}

@Composable
private fun FavoritesScreen(
    player: com.vibeon.app.ui.PlayerUiState,
    onPlay: (Song) -> Unit,
    onFavorite: (Song) -> Unit
) {
    val favorites = remember(player.catalogSongs, player.favoriteIds) {
        player.catalogSongs.filter { it.id in player.favoriteIds }
    }
    Column(modifier = Modifier.fillMaxSize()) {
        Header("Favorites", "${favorites.size} saved songs")
        if (favorites.isEmpty()) {
            EmptyState("No favorites yet", "Tap the heart on any song to save it.")
        } else {
            SongList(favorites, player.favoriteIds, onPlay, onFavorite)
        }
    }
}

@Composable
private fun Header(title: String, subtitle: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(R.drawable.vibeon_logo),
            contentDescription = "Vibeon",
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(Color(0xFF171722)),
            contentScale = ContentScale.Crop
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFBDBDCA))
        }
    }
}

@Composable
private fun FeaturedHero(
    song: Song,
    onPlay: (Song) -> Unit,
    onFavorite: (Song) -> Unit,
    favorite: Boolean
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 12.dp)
            .aspectRatio(4f / 3f),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF24242D))
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = song.coverImageUrl,
                contentDescription = song.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color(0xB5121218), Color(0xF5121218))
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(20.dp)
            ) {
                Text(
                    song.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Black,
                    maxLines = 2
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "${song.artist} • ${song.genre}",
                    color = Color(0xFFE2E2EA),
                    maxLines = 2
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { onPlay(song) },
                        shape = CircleShape
                    ) {
                        Text("▶  Play")
                    }
                    Button(
                        onClick = { onFavorite(song) },
                        shape = CircleShape,
                        modifier = Modifier.size(width = 112.dp, height = 48.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            horizontal = 8.dp,
                            vertical = 0.dp
                        ),
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color.Black
                        )
                    ) {
                        Text(if (favorite) "♥ Saved" else "♡ Save")
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String, subtitle: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 12.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.weight(1f))
        Text(subtitle, color = Color(0xFF8B8B98), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun FeaturedRail(
    songs: List<Song>,
    favorites: Set<String>,
    onPlay: (Song) -> Unit,
    onFavorite: (Song) -> Unit
) {
    LazyRow(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(songs, key = { it.id }) { song ->
            Card(
                onClick = { onPlay(song) },
                modifier = Modifier.width(150.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E27)),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column {
                    AsyncImage(
                        model = song.coverImageUrl,
                        contentDescription = song.title,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp),
                        contentScale = ContentScale.Crop
                    )
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(song.title, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(
                            song.artist,
                            color = Color(0xFFAAAAB5),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1
                        )
                        Text(
                            if (song.id in favorites) "♥ Saved" else "♡ Favorite",
                            color = if (song.id in favorites) AccentGreen else Color(0xFFAAAAB5),
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GenreRow(genres: List<String>, selected: String, onGenre: (String) -> Unit) {
    LazyRow(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(genres) { genre ->
            FilterChip(
                selected = genre == selected,
                onClick = { onGenre(genre) },
                label = { Text(genre) }
            )
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
}

@Composable
private fun ContentList(
    player: com.vibeon.app.ui.PlayerUiState,
    onPlay: (Song) -> Unit,
    onFavorite: (Song) -> Unit,
    onRetry: () -> Unit
) {
    when {
        player.isLoading -> Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) { CircularProgressIndicator() }
        player.error != null -> EmptyState(player.error, "Check your connection and try again.", onRetry)
        player.songs.isEmpty() -> EmptyState("No songs found", "Try another search or genre.")
        else -> SongList(player.songs, player.favoriteIds, onPlay, onFavorite)
    }
}

@Composable
private fun SongList(
    songs: List<Song>,
    favorites: Set<String>,
    onPlay: (Song) -> Unit,
    onFavorite: (Song) -> Unit
) {
    LazyColumn(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 20.dp,
            end = 20.dp,
            bottom = 20.dp
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(songs, key = { it.id }) { song ->
            SongCard(song, song.id in favorites, onPlay, onFavorite)
        }
    }
}

@Composable
private fun SongCard(
    song: Song,
    favorite: Boolean,
    onPlay: (Song) -> Unit,
    onFavorite: (Song) -> Unit
) {
    Card(
        onClick = { onPlay(song) },
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1D1D25)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = song.coverImageUrl,
                contentDescription = song.title,
                modifier = Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(12.dp)),
                contentScale = ContentScale.Crop
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(song.title, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(
                    "${song.artist} • ${song.genre}",
                    color = Color(0xFFBDBDCA),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1
                )
            }
            TextButtonCompact(if (favorite) "♥" else "♡") {
                onFavorite(song)
            }
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun MiniPlayer(
    state: com.vibeon.app.ui.PlayerUiState,
    onToggle: () -> Unit,
    onFavorite: (Song) -> Unit,
    onSwipePrevious: () -> Unit,
    onSwipeNext: () -> Unit,
    onOpen: () -> Unit
) {
    val song = remember(state.catalogSongs, state.currentSongId) {
        state.catalogSongs.firstOrNull { it.id == state.currentSongId }
    }
    var dragDistance by remember { mutableStateOf(0f) }
    Surface(
        onClick = onOpen,
        color = Color(0xFF24242D),
        tonalElevation = 12.dp,
        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { _, delta ->
                            dragDistance += delta
                        },
                        onDragEnd = {
                            when {
                                dragDistance > 80f -> onSwipePrevious()
                                dragDistance < -80f -> onSwipeNext()
                            }
                            dragDistance = 0f
                        },
                        onDragCancel = {
                            dragDistance = 0f
                        }
                    )
                },
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = state.coverUrl,
                contentDescription = state.title,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp)),
                contentScale = ContentScale.Crop
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = state.title,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(
                        iterations = Int.MAX_VALUE,
                        initialDelayMillis = 900
                    )
                )
                Text(
                    text = state.artist,
                    color = Color(0xFFBDBDCA),
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(
                        iterations = Int.MAX_VALUE,
                        initialDelayMillis = 900
                    )
                )
            }
            if (song != null) {
                IconButtonCompact(
                    Icons.Filled.Favorite,
                    "Favorite",
                    { onFavorite(song) },
                    tint = if (song.id in state.favoriteIds) AccentGreen else Color.White
                )
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(AccentGreen),
                contentAlignment = Alignment.Center
            ) {
                IconButtonCompact(
                    if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    if (state.isPlaying) "Pause" else "Play",
                    onToggle
                )
            }
        }
    }
}

@Composable
private fun TextButtonCompact(label: String, onClick: () -> Unit) {
    androidx.compose.material3.TextButton(onClick = onClick) {
        Text(label, color = Color.White)
    }
}

@Composable
private fun IconButtonCompact(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
    tint: Color = Color.White
) {
    androidx.compose.material3.IconButton(
        onClick = onClick,
        modifier = Modifier.size(36.dp)
    ) {
        Icon(icon, description, tint = tint)
    }
}

@Composable
private fun FullScreenPlayer(
    state: com.vibeon.app.ui.PlayerUiState,
    progressFlow: kotlinx.coroutines.flow.StateFlow<com.vibeon.app.ui.PlaybackProgress>,
    onDismiss: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    onSeek: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onSleepTimer: (Int?) -> Unit,
    onAudioMode: (AudioMode) -> Unit,
    onNavigate: (AppScreen) -> Unit,
    onFavorite: (Song) -> Unit
) {
    val song = remember(state.catalogSongs, state.currentSongId) {
        state.catalogSongs.firstOrNull { it.id == state.currentSongId }
    }
    var timerMenuExpanded by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF211D2D), Color(0xFF121218), Color(0xFF08080C))
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButtonCompact(Icons.Filled.Close, "Close", onDismiss)
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    "NOW PLAYING",
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFF7F7FA)
                )
                Spacer(modifier = Modifier.weight(1f))
                Box {
                    IconButtonCompact(
                        Icons.Filled.Timer,
                        "Sleep timer",
                        { timerMenuExpanded = true },
                        tint = if (state.sleepTimerRemainingMs != null) AccentGreen else Color.White
                    )
                    DropdownMenu(
                        expanded = timerMenuExpanded,
                        onDismissRequest = { timerMenuExpanded = false },
                        containerColor = Color(0xFF25252F)
                    ) {
                        listOf(10, 20, 30, 45, 60).forEach { minutes ->
                            DropdownMenuItem(
                                text = { Text("$minutes minutes", color = Color.White) },
                                onClick = {
                                    onSleepTimer(minutes)
                                    timerMenuExpanded = false
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (state.sleepTimerRemainingMs == null) "Timer off" else "Cancel timer",
                                    color = if (state.sleepTimerRemainingMs == null) Color(0xFFAAAAB5) else Color(0xFFFF6B6B)
                                )
                            },
                            onClick = {
                                onSleepTimer(null)
                                timerMenuExpanded = false
                            }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(30.dp))
            AsyncImage(
                model = state.coverUrl,
                contentDescription = state.title,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp)),
                contentScale = ContentScale.Crop
            )
            Spacer(modifier = Modifier.height(28.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = state.title,
                    color = Color(0xFFFFFFFF),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier
                        .weight(1f)
                        .basicMarquee(
                            iterations = Int.MAX_VALUE,
                            initialDelayMillis = 900
                        )
                )
                if (song != null) {
                    IconButtonCompact(
                        Icons.Filled.Favorite,
                        "Favorite",
                        { onFavorite(song) },
                        tint = if (song.id in state.favoriteIds) AccentGreen else Color.White
                    )
                }
            }
            Text(
                text = state.artist,
                color = Color(0xFFC4C4CF),
                maxLines = 1,
                modifier = Modifier
                    .fillMaxWidth()
                    .basicMarquee(
                        iterations = Int.MAX_VALUE,
                        initialDelayMillis = 900
                    )
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(AudioMode.Clear, AudioMode.Bass, AudioMode.Spatial360).forEach { mode ->
                    FilterChip(
                        selected = state.audioMode == mode,
                        onClick = { onAudioMode(mode) },
                        label = { Text(mode.label) }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
            }
            Spacer(modifier = Modifier.height(18.dp))
            PlayerProgress(
                progressFlow = progressFlow,
                onSeek = onSeek
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButtonCompact(
                    Icons.Filled.Shuffle,
                    "Shuffle",
                    onShuffle,
                    tint = if (state.shuffleEnabled) AccentGreen else Color.White
                )
                IconButtonCompact(
                    Icons.Filled.Replay10,
                    "Back 10 seconds",
                    { onSeekBy(-10_000L) }
                )
                IconButtonCompact(Icons.Filled.SkipPrevious, "Previous", onPrevious)
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(AccentGreen),
                    contentAlignment = Alignment.Center
                ) {
                    IconButtonCompact(
                        if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        if (state.isPlaying) "Pause" else "Play",
                        onToggle
                    )
                }
                IconButtonCompact(Icons.Filled.SkipNext, "Next", onNext)
                IconButtonCompact(
                    Icons.Filled.Forward10,
                    "Forward 10 seconds",
                    { onSeekBy(10_000L) }
                )
                IconButtonCompact(
                    if (state.repeatMode == RepeatMode.One) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                    "Repeat",
                    onRepeat,
                    tint = if (state.repeatMode == RepeatMode.Off) Color.White else AccentGreen
                )
            }
            Spacer(modifier = Modifier.height(24.dp))
            NavigationBar(
                containerColor = Color.Transparent,
                tonalElevation = 0.dp
            ) {
                AppScreen.entries.forEach { screen ->
                    NavigationBarItem(
                        selected = state.selectedScreen == screen,
                        onClick = { onNavigate(screen) },
                        icon = {
                            Icon(
                                imageVector = screen.icon,
                                contentDescription = screen.label
                            )
                        },
                        label = { Text(screen.label) }
                    )
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun PlayerProgress(
    progressFlow: kotlinx.coroutines.flow.StateFlow<com.vibeon.app.ui.PlaybackProgress>,
    onSeek: (Long) -> Unit
) {
    val progressState by progressFlow.collectAsState()
    val positionMs = progressState.positionMs
    val durationMs = progressState.durationMs
    var draggingPosition by remember { mutableStateOf<Float?>(null) }
    val progress = if (durationMs > 0L) {
        (draggingPosition ?: positionMs.toFloat()) / durationMs.toFloat()
    } else {
        0f
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Slider(
            value = progress.coerceIn(0f, 1f),
            onValueChange = { draggingPosition = it * durationMs },
            onValueChangeFinished = {
                draggingPosition?.toLong()?.let(onSeek)
                draggingPosition = null
            },
            colors = androidx.compose.material3.SliderDefaults.colors(
                thumbColor = Color(0xFFFFFFFF),
                activeTrackColor = AccentGreen,
                inactiveTrackColor = Color(0xFF4A4A55)
            ),
            thumb = {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                )
            },
            track = { sliderState ->
                val fraction = sliderState.value.coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF4A4A55))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(AccentGreen)
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
        ) {
            Text(
                formatDuration(draggingPosition?.toLong() ?: positionMs),
                color = Color(0xFFC4C4CF),
                style = MaterialTheme.typography.labelMedium
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                formatDuration(durationMs),
                color = Color(0xFFC4C4CF),
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

private fun formatDuration(milliseconds: Long): String {
    val seconds = (milliseconds / 1000).coerceAtLeast(0)
    return "%d:%02d".format(seconds / 60, seconds % 60)
}

@Composable
private fun EmptyState(
    title: String,
    message: String,
    onRetry: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(message, color = Color(0xFFBDBDCA))
        if (onRetry != null) {
            Spacer(modifier = Modifier.height(16.dp))
            Button(onClick = onRetry) { Text("Retry") }
        }
    }
}

@Composable
private fun LibraryScreenView(
    player: com.vibeon.app.ui.PlayerUiState,
    onPlay: (Song) -> Unit,
    onFavorite: (Song) -> Unit,
    onCreate: (String) -> Unit,
    onSelect: (String?) -> Unit,
    onToggleSong: (String, Song) -> Unit
) {
    var libraryName by remember { mutableStateOf("") }
    val selected = player.selectedLibrary
    val selectedIds = selected?.let(player.libraries::get).orEmpty()
    val selectedSongs = remember(player.catalogSongs, selectedIds) {
        player.catalogSongs.filter { it.id in selectedIds }
    }
    val libraryNames = remember(player.libraries) { player.libraries.keys.toList() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Header("Your library", "Create playlists and organize music") }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = libraryName,
                    onValueChange = { libraryName = it },
                    modifier = Modifier.weight(1f),
                    label = { Text("Playlist name") },
                    singleLine = true
                )
                Spacer(modifier = Modifier.width(8.dp))
                androidx.compose.material3.FilledIconButton(
                    onClick = {
                        onCreate(libraryName)
                        libraryName = ""
                    }
                ) {
                    Icon(Icons.Filled.Add, "Create playlist")
                }
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selected == null,
                        onClick = { onSelect(null) },
                        label = { Text("All songs") }
                    )
                }
                items(libraryNames) { name ->
                    FilterChip(
                        selected = selected == name,
                        onClick = { onSelect(name) },
                        label = { Text(name) }
                    )
                }
            }
        }
        if (selected == null) {
            item {
                Text("Choose a playlist or create one above.", color = Color(0xFFBDBDCA))
            }
        } else if (selectedSongs.isEmpty()) {
            item {
                Text("Add songs to $selected from the list below.", color = Color(0xFFBDBDCA))
            }
        } else {
            items(selectedSongs, key = { it.id }) { song ->
                SongCard(song, song.id in player.favoriteIds, onPlay, onFavorite)
            }
        }
        if (selected != null) {
            item {
                Text(
                    "Add or remove songs",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            items(player.catalogSongs, key = { "library-${it.id}" }) { song ->
                Card(
                    onClick = { onToggleSong(selected, song) },
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1D1D25))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(song.title, modifier = Modifier.weight(1f))
                        Icon(
                            if (song.id in selectedIds) Icons.Filled.Favorite else Icons.Filled.Add,
                            contentDescription = null,
                            tint = if (song.id in selectedIds) AccentGreen else Color.White
                        )
                    }
                }
            }
        }
    }
}

