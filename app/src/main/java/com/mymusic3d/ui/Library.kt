package com.mymusic3d.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.draw.shadow
import kotlin.math.max
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mymusic3d.data.Song
import com.mymusic3d.playback.PlayerViewModel

private data class Detail(val title: String, val songs: List<Song>, val playlistId: Long? = null)

private val tabs = listOf("Songs", "Albums", "Artists", "Folders", "Playlists", "Recent", "Favorites")
private val sorts = listOf("Title", "Artist", "Newest", "Duration")

@Composable
fun LibraryScreen(vm: PlayerViewModel, onMore: (Song) -> Unit) {
    val accent = LocalAccent.current
    val songs by vm.songs.collectAsState()
    val loading by vm.loading.collectAsState()
    val current by vm.current.collectAsState()
    val favs by vm.favorites.collectAsState()
    val recents by vm.recentSongs.collectAsState()
    val favSongs by vm.favoriteSongs.collectAsState()
    val playlists by vm.playlists.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableIntStateOf(0) }
    var detail by remember { mutableStateOf<Detail?>(null) }
    var newPlaylist by remember { mutableStateOf(false) }
    var plName by remember { mutableStateOf("") }

    BackHandler(enabled = detail != null) { detail = null }

    @Composable
    fun SongList(list: List<Song>, trailing: ((Song) -> Unit)? = null) {
        val st = rememberLazyListState()
        val scope = rememberCoroutineScope()
        val curId = current?.id
        // jump straight to the song that is playing right now
        LaunchedEffect(list.isNotEmpty()) {
            val i = list.indexOfFirst { it.id == curId }
            if (i >= 0) st.scrollToItem(max(0, i - 2))
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("▶ Play all", true) { vm.playList(list, 0) }
            Chip("Shuffle", false) { vm.shuffleAll(list) }
            Chip("◎ Now playing", false) {
                scope.launch {
                    val i = list.indexOfFirst { it.id == curId }
                    if (i >= 0) st.animateScrollToItem(max(0, i - 2))
                }
            }
        }
        if (list.isEmpty()) Text("Nothing here yet", Modifier.padding(24.dp), color = Color.White.copy(0.55f))
        LazyColumn(Modifier.fillMaxSize(), state = st) {
            itemsIndexed(list) { i, s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        SongRow(s, s.id == current?.id, s.id in favs, { vm.playList(list, i) }, { onMore(s) })
                    }
                    if (trailing != null) IconButton(onClick = { trailing(s) }) { Icon(Icons.Rounded.Close, null) }
                }
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        val d = detail
        if (d != null) {
            val list = if (d.playlistId != null) playlists.firstOrNull { it.id == d.playlistId }?.songs ?: emptyList() else d.songs
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { detail = null }) { Icon(Icons.Rounded.ArrowBack, null) }
                Text(d.title, fontWeight = FontWeight.Bold, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (d.playlistId != null) SongList(list) { vm.removeFromPlaylist(d.playlistId, it) } else SongList(list)
        } else {
            NeonTitle("Library", 28.sp, Modifier.padding(start = 6.dp, top = 8.dp, bottom = 8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                itemsIndexed(tabs) { i, t -> Chip(t, i == tab) { tab = i } }
            }
            if (loading) Text("Scanning music…", Modifier.padding(16.dp), color = Color.White.copy(0.6f))
            when (tab) {
                0 -> {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 6.dp)) {
                        Glass(Modifier.weight(1f).height(44.dp), corner = 22.dp) {
                            Row(Modifier.padding(horizontal = 14.dp).fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Search, null, tint = Color.White.copy(0.7f))
                                Spacer(Modifier.width(8.dp))
                                BasicTextField(
                                    query, { query = it }, singleLine = true,
                                    textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                                    cursorBrush = SolidColor(accent),
                                    modifier = Modifier.weight(1f),
                                    decorationBox = { inner ->
                                        if (query.isEmpty()) Text("Search songs, artists, albums", color = Color.White.copy(0.45f), fontSize = 15.sp)
                                        inner()
                                    }
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Chip("↕ ${sorts[sort]}", false) { sort = (sort + 1) % sorts.size }
                    }
                    val shown = remember(songs, query, sort) {
                        val f = if (query.isBlank()) songs else songs.filter {
                            it.title.contains(query, true) || it.artist.contains(query, true) || it.album.contains(query, true)
                        }
                        when (sort) {
                            0 -> f.sortedBy { it.title.lowercase() }
                            1 -> f.sortedBy { it.artist.lowercase() }
                            2 -> f.sortedByDescending { it.dateAdded }
                            else -> f.sortedByDescending { it.duration }
                        }
                    }
                    SongList(shown)
                }
                1 -> {
                    val albums = remember(songs) { songs.groupBy { it.albumId }.values.sortedBy { it.first().album.lowercase() } }
                    LazyVerticalGrid(GridCells.Fixed(2), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        itemsIndexed(albums) { _, a ->
                            Column(Modifier.tilt3D(12f).clickable { detail = Detail(a.first().album, a) }) {
                                ArtThumb(a.first(), Modifier.fillMaxWidth().aspectRatio(1f)
                                    .holoSurface(20.dp, HoloColors.Violet, lift = 6.dp)
                                    .padding(3.dp).clip(RoundedCornerShape(17.dp)))
                                Text(a.first().album, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                                Text("${a.first().artist} • ${a.size}", fontSize = 12.sp, color = Color.White.copy(0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                2 -> {
                    val artists = remember(songs) { songs.groupBy { it.artist }.entries.sortedBy { it.key.lowercase() } }
                    LazyColumn {
                        itemsIndexed(artists) { _, e ->
                            GroupRow(Icons.Rounded.Person, e.key, "${e.value.size} songs") { detail = Detail(e.key, e.value) }
                        }
                    }
                }
                3 -> {
                    val folders = remember(songs) { songs.groupBy { it.folder }.entries.sortedBy { it.key.lowercase() } }
                    LazyColumn {
                        itemsIndexed(folders) { _, e ->
                            GroupRow(Icons.Rounded.Folder, e.key.substringAfterLast('/'), "${e.value.size} songs • ${e.key}") { detail = Detail(e.key.substringAfterLast('/'), e.value) }
                        }
                    }
                }
                4 -> {
                    Chip("+ New playlist", true) { plName = ""; newPlaylist = true }
                    Spacer(Modifier.height(8.dp))
                    if (playlists.isEmpty()) Text("No playlists yet", Modifier.padding(16.dp), color = Color.White.copy(0.55f))
                    LazyColumn {
                        itemsIndexed(playlists) { _, p ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.weight(1f)) {
                                    GroupRow(Icons.Rounded.QueueMusic, p.name, "${p.songs.size} songs") { detail = Detail(p.name, p.songs, p.id) }
                                }
                                IconButton(onClick = { vm.deletePlaylist(p.id) }) { Icon(Icons.Rounded.Delete, null) }
                            }
                        }
                    }
                }
                5 -> SongList(recents)
                else -> SongList(favSongs)
            }
        }
    }

    if (newPlaylist) {
        AlertDialog(
            onDismissRequest = { newPlaylist = false },
            title = { Text("New playlist") },
            text = { OutlinedTextField(plName, { plName = it }, singleLine = true, label = { Text("Name") }) },
            confirmButton = { TextButton(onClick = { vm.createPlaylist(plName); newPlaylist = false }) { Text("Create") } },
            dismissButton = { TextButton(onClick = { newPlaylist = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun GroupRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String, onClick: () -> Unit) {
    val accent = when (icon) {
        Icons.Rounded.Person -> HoloColors.Rose
        Icons.Rounded.Folder -> HoloColors.Amber
        Icons.Rounded.QueueMusic -> HoloColors.Violet
        else -> LocalAccent.current
    }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).holoSurface(16.dp, accent, lift = 0.dp, strength = 0.65f)
            .clickable(onClick = onClick).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(46.dp).holoSurface(14.dp, accent, lift = 0.dp), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = accent)
        }
        Column(Modifier.padding(start = 12.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, fontSize = 12.sp, color = Color.White.copy(0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
