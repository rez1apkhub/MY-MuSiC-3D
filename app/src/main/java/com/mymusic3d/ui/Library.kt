package com.mymusic3d.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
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
import com.mymusic3d.data.FileFilter
import com.mymusic3d.data.DurationFilter
import com.mymusic3d.data.LibraryOrder
import com.mymusic3d.data.LibraryFilter
import com.mymusic3d.playback.PlayerViewModel
import kotlinx.coroutines.launch

private enum class DetailKind { ALBUM, ARTIST, FOLDER, PLAYLIST }
private data class Detail(val kind: DetailKind, val title: String, val key: String)

private val tabs = listOf("Songs", "Albums", "Artists", "Folders", "Playlists", "Recent", "Favorites")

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
    var fileIndex by rememberSaveable { mutableIntStateOf(0) }
    var durationIndex by rememberSaveable { mutableIntStateOf(0) }
    var orderIndex by rememberSaveable { mutableIntStateOf(0) }
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    var showFilter by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<Detail?>(null) }
    var newPlaylist by remember { mutableStateOf(false) }
    var plName by remember { mutableStateOf("") }

    val filter = LibraryFilter(FileFilter.entries[fileIndex], DurationFilter.entries[durationIndex],
        favoritesOnly, LibraryOrder.entries[orderIndex])
    val shown = remember(songs, query, filter, favs) { filter.apply(songs, query, favs) }
    val restrictions = filter.restrictsTracks || query.isNotBlank()

    BackHandler(enabled = detail != null) { detail = null }

    @Composable
    fun SongList(list: List<Song>, trailing: ((Song) -> Unit)? = null) {
        val st = rememberLazyListState()
        val scope = rememberCoroutineScope()
        val curId = current?.id
        LaunchedEffect(list) {
            if (list.isNotEmpty()) {
                val i = list.indexOfFirst { it.id == curId }
                st.scrollToItem((i - 2).coerceAtLeast(0))
            }
        }
        if (list.isEmpty()) {
            EmptyLibrary(if (restrictions) "No songs match your filters." else "Nothing here yet")
            return
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Chip("▶ Play all", false) { vm.playList(list, 0) }
            Chip("Shuffle", false) { vm.shuffleAll(list) }
            if (list.any { it.id == curId }) Chip("Now playing", false) {
                scope.launch {
                    val i = list.indexOfFirst { it.id == curId }
                    if (i >= 0) st.animateScrollToItem((i - 2).coerceAtLeast(0))
                }
            }
        }
        Text("${list.size} songs", color = Color.White.copy(0.62f), fontSize = 11.sp,
            modifier = Modifier.padding(start = 4.dp, bottom = 5.dp))
        LazyColumn(Modifier.fillMaxSize(), state = st, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            itemsIndexed(list, key = { _, song -> song.id }) { i, s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        SongRow(s, s.id == current?.id, s.id in favs, { vm.playList(list, i) }, { onMore(s) })
                    }
                    if (trailing != null) IconButton(onClick = { trailing(s) }) { Icon(Icons.Rounded.Close, "Remove from playlist") }
                }
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        val d = detail
        if (d == null) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 3.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically) {
                NeonTitle("Library", 25.sp, Modifier.weight(1f))
                Text("${songs.size} tracks", color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.padding(bottom = 7.dp)) {
                itemsIndexed(tabs) { i, t -> Chip(t, i == tab) { tab = i } }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { detail = null }) { Icon(Icons.Rounded.ArrowBack, "Back to library") }
                Text(d.title, fontWeight = FontWeight.Bold, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        // One search/filter bar shared by song lists, collection tabs and collection detail.
        Row(Modifier.fillMaxWidth().padding(bottom = 5.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Glass(Modifier.weight(1f).height(45.dp), corner = 15.dp, tint = HoloColors.Cyan, lift = 2.dp) {
                Row(Modifier.fillMaxSize().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Search, "Search tracks", tint = accent, modifier = Modifier.size(21.dp))
                    Spacer(Modifier.width(7.dp))
                    BasicTextField(
                        query, { query = it }, singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                        cursorBrush = SolidColor(accent), modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            Box {
                                if (query.isEmpty()) Text("Search tracks, artists…", color = Color.White.copy(0.52f),
                                    fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                inner()
                            }
                        }
                    )
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }, modifier = Modifier.size(27.dp)) {
                        Icon(Icons.Rounded.Close, "Clear search", modifier = Modifier.size(18.dp))
                    }
                }
            }
            val tint = HoloColors.Violet
            Row(Modifier.height(45.dp)
                .then(if (filter.activeCount > 0) Modifier.selectedHolo(15.dp, tint)
                    else Modifier.holoSurface(15.dp, tint, lift = 2.dp))
                .clickable { showFilter = true }.padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(Icons.Rounded.Tune, "Filter options", tint = if (filter.activeCount > 0) HoloColors.Ink else tint,
                    modifier = Modifier.size(20.dp))
                Text(if (filter.activeCount > 0) "Filter ${filter.activeCount}" else "Filter", fontSize = 12.sp,
                    fontWeight = FontWeight.Bold, color = if (filter.activeCount > 0) HoloColors.Ink else Color.White)
            }
        }

        if (filter.activeCount > 0) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (filter.file != FileFilter.ALL) Chip(filter.file.label + " ×", true) { fileIndex = 0 }
                if (filter.duration != DurationFilter.ANY) Chip(filter.duration.label + " ×", true) { durationIndex = 0 }
                if (favoritesOnly) Chip("Favorites only ×", true) { favoritesOnly = false }
                if (filter.order != LibraryOrder.DEFAULT) Chip(filter.order.label + " ×", true) { orderIndex = 0 }
                Chip("Clear filters", false) { fileIndex = 0; durationIndex = 0; orderIndex = 0; favoritesOnly = false }
            }
        }

        if (loading) Text("Scanning music…", Modifier.padding(10.dp), color = Color.White.copy(0.7f), fontSize = 12.sp)
        if (d != null) {
            val selected = remember(d, songs, playlists) {
                when (d.kind) {
                    DetailKind.ALBUM -> songs.filter { it.albumId.toString() == d.key }
                    DetailKind.ARTIST -> songs.filter { it.artist == d.key }
                    DetailKind.FOLDER -> songs.filter { it.folder == d.key }
                    DetailKind.PLAYLIST -> playlists.firstOrNull { it.id.toString() == d.key }?.songs.orEmpty()
                }
            }
            val list = remember(selected, query, filter, favs) { filter.apply(selected, query, favs) }
            val plId = if (d.kind == DetailKind.PLAYLIST) d.key.toLongOrNull() else null
            if (plId != null) SongList(list) { vm.removeFromPlaylist(plId, it) } else SongList(list)
        } else when (tab) {
            0 -> SongList(shown)
            1 -> {
                val albums = remember(shown) { shown.groupBy { it.albumId }.values.sortedBy { it.first().album.lowercase() } }
                if (albums.isEmpty()) EmptyLibrary("No matching albums")
                LazyVerticalGrid(GridCells.Fixed(2), horizontalArrangement = Arrangement.spacedBy(9.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    itemsIndexed(albums, key = { _, album -> album.first().albumId }) { _, a ->
                        Glass(Modifier.clickable { detail = Detail(DetailKind.ALBUM, a.first().album, a.first().albumId.toString()) },
                            corner = 19.dp, tint = HoloColors.Violet, lift = 3.dp) {
                            Column(Modifier.padding(7.dp)) {
                                ArtThumb(a.first(), Modifier.fillMaxWidth().aspectRatio(1f)
                                    .clip(RoundedCornerShape(13.dp)))
                                Text(a.first().album, fontWeight = FontWeight.SemiBold, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                                Text("${a.first().artist} · ${a.size} tracks", fontSize = 11.sp,
                                    color = Color.White.copy(0.68f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
            2 -> {
                val artists = remember(shown) { shown.groupBy { it.artist }.entries.sortedBy { it.key.lowercase() } }
                if (artists.isEmpty()) EmptyLibrary("No matching artists")
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    itemsIndexed(artists, key = { _, e -> e.key }) { _, e ->
                        GroupRow(Icons.Rounded.Person, e.key, "${e.value.size} songs") { detail = Detail(DetailKind.ARTIST, e.key, e.key) }
                    }
                }
            }
            3 -> {
                val folders = remember(shown) { shown.groupBy { it.folder }.entries.sortedBy { it.key.lowercase() } }
                if (folders.isEmpty()) EmptyLibrary("No matching folders")
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    itemsIndexed(folders, key = { _, e -> e.key }) { _, e ->
                        val name = e.key.substringAfterLast('/').ifBlank { "Music folder" }
                        GroupRow(Icons.Rounded.Folder, name, "${e.value.size} songs · ${e.key}") {
                            detail = Detail(DetailKind.FOLDER, name, e.key)
                        }
                    }
                }
            }
            4 -> {
                Chip("+ New playlist", false) { plName = ""; newPlaylist = true }
                Spacer(Modifier.height(6.dp))
                val filtered = remember(playlists, query, filter, favs) {
                    playlists.map { it to filter.apply(it.songs, query, favs) }.filter { !restrictions || it.second.isNotEmpty() }
                }
                if (filtered.isEmpty()) EmptyLibrary(if (restrictions) "No matching playlists" else "No playlists yet")
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    itemsIndexed(filtered, key = { _, p -> p.first.id }) { _, (p, tracks) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) {
                                GroupRow(Icons.Rounded.QueueMusic, p.name, "${tracks.size} songs") {
                                    detail = Detail(DetailKind.PLAYLIST, p.name, p.id.toString())
                                }
                            }
                            IconButton(onClick = { vm.deletePlaylist(p.id) }) { Icon(Icons.Rounded.Delete, "Delete playlist") }
                        }
                    }
                }
            }
            5 -> SongList(remember(recents, query, filter, favs) { filter.apply(recents, query, favs) })
            else -> SongList(remember(favSongs, query, filter, favs) { filter.apply(favSongs, query, favs) })
        }
    }

    if (showFilter) LibraryFilterDialog(filter, onDismiss = { showFilter = false }) { new ->
        fileIndex = new.file.ordinal
        durationIndex = new.duration.ordinal
        orderIndex = new.order.ordinal
        favoritesOnly = new.favoritesOnly
        showFilter = false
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibraryFilterDialog(initial: LibraryFilter, onDismiss: () -> Unit, onApply: (LibraryFilter) -> Unit) {
    var file by remember { mutableStateOf(initial.file) }
    var duration by remember { mutableStateOf(initial.duration) }
    var favorites by remember { mutableStateOf(initial.favoritesOnly) }
    var order by remember { mutableStateOf(initial.order) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Filter library") },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                Text("File type", fontWeight = FontWeight.Bold, color = HoloColors.Cyan)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FileFilter.entries.forEach { item -> Chip(item.label, file == item) { file = item } }
                }
                Text("Music length", fontWeight = FontWeight.Bold, color = HoloColors.Amber)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DurationFilter.entries.forEach { item -> Chip(item.label, duration == item) { duration = item } }
                }
                Text("Sort by", fontWeight = FontWeight.Bold, color = HoloColors.Violet)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LibraryOrder.entries.forEach { item -> Chip(item.label, order == item) { order = item } }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Favorites only", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    Switch(favorites, { favorites = it })
                }
                Text("File type uses the filename extension.", fontSize = 11.sp, color = Color.White.copy(0.55f))
                TextButton(onClick = { file = FileFilter.ALL; duration = DurationFilter.ANY; order = LibraryOrder.DEFAULT; favorites = false }) {
                    Text("Reset filters")
                }
            }
        },
        confirmButton = { Button(onClick = { onApply(LibraryFilter(file, duration, favorites, order)) }) { Text("Apply") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun EmptyLibrary(text: String) {
    Glass(Modifier.fillMaxWidth().padding(vertical = 8.dp), corner = 17.dp, lift = 1.dp) {
        Text(text, Modifier.padding(22.dp), color = Color.White.copy(0.72f), fontSize = 14.sp)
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
        Modifier.fillMaxWidth().holoSurface(16.dp, accent, lift = 1.dp, strength = 0.83f)
            .clickable(onClick = onClick).padding(9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(45.dp).holoSurface(13.dp, accent, lift = 2.dp), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = accent)
        }
        Column(Modifier.weight(1f).padding(start = 11.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, fontSize = 12.sp, color = Color.White.copy(0.66f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = accent, modifier = Modifier.size(21.dp))
    }
}
