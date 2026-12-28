package com.mymusic3d.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.mymusic3d.audio.AudioFx
import com.mymusic3d.audio.OutputRoute
import com.mymusic3d.data.Song
import com.mymusic3d.playback.PlayerViewModel
import kotlin.math.max
import kotlin.math.roundToInt

enum class Screen { Home, Library, Equalizer, Queue, Settings, Lyrics, SettingsThemes, SettingsLibrary, SettingsHolo, SettingsBackup }

/** Compact right-hand panel. Only the arrangement changes; audio settings
 * are still backed by the same V2.1 AudioFx state and methods. */
@Composable
private fun HomeSoundPanel(modifier: Modifier, scale: Float, onOpen: () -> Unit) {
    val enabled by AudioFx.enabled.collectAsState()
    val boom by AudioFx.boom.collectAsState()
    val spatial by AudioFx.spatial.collectAsState()
    val status by AudioFx.status.collectAsState()
    val route by OutputRoute.state.collectAsState()
    val preset by AudioFx.selectedPreset.collectAsState()
    val accent = LocalAccent.current

    Glass(modifier, corner = 18.dp, tint = HoloColors.Violet, lift = 2.dp) {
        Column(Modifier.fillMaxSize().padding(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            HomeSoundOption("BOOM Bass", enabled && boom, HoloColors.Amber, scale,
                Modifier.weight(1f).fillMaxWidth(),
                if (enabled && boom && status.ready && !status.bassActive) " !" else "") {
                AudioFx.setBoom(!(enabled && boom))
            }
            HomeSoundOption("3D Sound", enabled && spatial, HoloColors.Violet, scale,
                Modifier.weight(1f).fillMaxWidth(),
                if (enabled && spatial && status.ready && !status.spatialActive && !route.systemSpatial) " !" else "") {
                AudioFx.setSpatial(!(enabled && spatial))
            }
            HomeSoundOption("Pure Audio", !enabled, HoloColors.Mint, scale,
                Modifier.weight(1f).fillMaxWidth()) { AudioFx.setEnabled(!enabled) }
            Row(Modifier.weight(1f).fillMaxWidth()
                .holoSurface(10.dp, accent, lift = 0.dp, strength = 0.75f)
                .clickable(onClick = onOpen).padding(horizontal = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(Icons.Rounded.GraphicEq, "Open equalizer", tint = accent, modifier = Modifier.size((20f * scale).dp))
                Column(Modifier.weight(1f)) {
                    Text("Equalizer", fontSize = (11f * scale).sp, lineHeight = (12f * scale).sp,
                        color = accent, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(if (enabled) preset else "Bypassed", color = Color.White.copy(0.68f),
                        fontSize = (9f * scale).sp, lineHeight = (10f * scale).sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.Rounded.ChevronRight, null, tint = accent, modifier = Modifier.size((15f * scale).dp))
            }
        }
    }
}

@Composable
private fun HomeSoundOption(label: String, selected: Boolean, tint: Color, scale: Float,
    modifier: Modifier, alert: String = "", onClick: () -> Unit) {
    Row(modifier.then(if (selected) Modifier.selectedHolo(10.dp, tint)
        else Modifier.holoSurface(10.dp, tint, lift = 0.dp, strength = 0.48f))
        .clickable(onClick = onClick).padding(horizontal = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        val ink = if (selected) HoloColors.Ink else Color.White.copy(0.80f)
        Box(Modifier.size((7f * scale).dp).background(if (selected) HoloColors.Ink else tint.copy(0.40f), CircleShape))
        Text(label + alert, Modifier.weight(1f), color = ink, fontWeight = FontWeight.Bold,
            fontSize = (12f * scale).sp, lineHeight = (13f * scale).sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (selected) Icon(Icons.Rounded.Check, null, tint = ink, modifier = Modifier.size((15f * scale).dp))
    }
}

@Composable
private fun QuickSoundButton(
    label: String, active: Boolean, modifier: Modifier, alert: String? = null,
    tint: Color? = null, onClick: () -> Unit
) {
    val accent = tint ?: LocalAccent.current
    Box(modifier.heightIn(min = 44.dp)
        .then(if (active) Modifier.selectedHolo(12.dp, accent)
            else Modifier.holoSurface(12.dp, accent, lift = 0.dp, strength = 0.38f))
        .clickable(onClick = onClick).padding(horizontal = 3.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center) {
        Text(if (alert == null) label else "$label $alert", fontSize = 11.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            color = if (active) HoloColors.Ink else Color.White.copy(0.78f), maxLines = 2, textAlign = TextAlign.Center)
    }
}

/** No-scroll dashboard: all Home panels share the bounded screen height.
 * The complete recents list and detailed EQ remain available through their controls. */
@Composable
fun HomeScreen(
    vm: PlayerViewModel,
    onNav: (Screen) -> Unit,
    onMore: (Song) -> Unit,
    onSleep: () -> Unit,
    vinylMode: Boolean,
    onVisualMode: (Boolean) -> Unit,
    onHeroBounds: (Int, Int, Int, Int) -> Unit
) {
    val accent = LocalAccent.current
    val current by vm.current.collectAsState()
    val playing by vm.isPlaying.collectAsState()
    val recents by vm.recentSongs.collectAsState()
    val pos by vm.positionMs.collectAsState()
    val dur by vm.durationMs.collectAsState()
    val songs by vm.songs.collectAsState()
    val prevSong by vm.prevSong.collectAsState()
    val nextSong by vm.nextSong.collectAsState()
    val repeat by vm.repeatMode.collectAsState()
    val shuffle by vm.shuffle.collectAsState()
    val format by vm.sourceFormat.collectAsState()
    val lyrics by vm.lyrics.collectAsState()
    val favs by vm.favorites.collectAsState()
    val sleepLeft by vm.sleepRemainingMs.collectAsState()
    val seekable by vm.canSeek.collectAsState()
    val queue by vm.queue.collectAsState()
    var dragging by remember(current?.id) { mutableStateOf(false) }
    var dragFraction by remember(current?.id) { mutableFloatStateOf(0f) }
    var recentDialog by remember { mutableStateOf(false) }
    val fraction = if (dur > 0) (pos.toDouble() / dur).toFloat().coerceIn(0f, 1f) else 0f
    val displayedFraction = if (dragging) dragFraction else fraction
    val shownPosition = if (dragging) (dragFraction.toDouble() * dur.coerceAtLeast(0)).toLong() else pos

    LaunchedEffect(seekable) { if (!seekable) dragging = false }

    if (recentDialog) {
        AlertDialog(
            onDismissRequest = { recentDialog = false },
            title = { Text("Recently played") },
            text = {
                if (recents.isEmpty()) Text("No recent tracks yet")
                else LazyColumn(Modifier.heightIn(max = 330.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    itemsIndexed(recents, key = { _, song -> song.id }) { i, song ->
                        SongRow(song, current?.id == song.id, song.id in favs,
                            { vm.playList(recents, i); recentDialog = false },
                            { recentDialog = false; onMore(song) })
                    }
                }
            },
            confirmButton = { TextButton(onClick = { recentDialog = false }) { Text("Close") } },
            dismissButton = { TextButton(onClick = { vm.shuffleAll(); recentDialog = false }) { Text("Shuffle all") } }
        )
    }

    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        // Ratios are based on the actual space between header and navigation.
        // No scrolling, no minimum panel heights that can force items offscreen.
        // Capture BoxWithConstraints scope values before entering nested layout scopes.
        val homeHeight = maxHeight
        val showSpectrum = homeHeight > 340.dp
        val scale = (homeHeight.value / 470f).coerceIn(0.68f, 1.0f)
        val gap = (5f * scale).dp
        val playSize = (homeHeight.value * 0.112f).coerceIn(28f, 58f).dp
        val controlSize = (41f * scale).dp
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(gap)) {
            Row(Modifier.fillMaxWidth().weight(1.42f), horizontalArrangement = Arrangement.spacedBy(gap)) {
                Box(Modifier.weight(1.08f).fillMaxHeight()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Brush.verticalGradient(listOf(Color.White.copy(0.045f), Color.Transparent, Color.Black.copy(0.10f))))
                    .border(1.dp, Brush.linearGradient(listOf(accent.copy(0.45f), Color.White.copy(0.09f), HoloColors.Violet.copy(0.45f))), RoundedCornerShape(18.dp))) {
                    Column(Modifier.fillMaxSize().padding(3.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        // Reserve separate bounds only for the actual GL scene, not the controls.
                        Box(Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { coords ->
                            val p = coords.positionInRoot()
                            onHeroBounds(p.x.roundToInt(), p.y.roundToInt(), coords.size.width, coords.size.height)
                        })
                        Row(Modifier.fillMaxWidth().height((27f * scale).dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            VisualModeButton("Hologram", !vinylMode, Modifier.weight(1.25f).fillMaxHeight(), scale) { onVisualMode(false) }
                            VisualModeButton("Vinyl", vinylMode, Modifier.weight(1f).fillMaxHeight(), scale) { onVisualMode(true) }
                        }
                    }
                }
                HomeSoundPanel(Modifier.weight(0.92f).fillMaxHeight(), scale) { onNav(Screen.Equalizer) }
            }

            Glass(Modifier.fillMaxWidth().weight(1.57f), corner = 22.dp, tint = accent, lift = 4.dp) {
                Column(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 5.dp)) {
                    Row(Modifier.weight(1.18f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        ArtThumb(current, Modifier.size((44f * scale).dp)
                            .holoSurface(12.dp, accent, lift = 2.dp).padding(2.dp).clip(RoundedCornerShape(10.dp)))
                        Spacer(Modifier.width(7.dp))
                        Column(Modifier.weight(1f)) {
                            Text(current?.title ?: "Select a song", fontWeight = FontWeight.Bold, fontSize = (16f * scale).sp,
                                lineHeight = (18f * scale).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(current?.let { "${it.artist} · ${it.album}" } ?: "${songs.size} songs in your library",
                                fontSize = (12f * scale).sp, lineHeight = (14f * scale).sp, color = Color.White.copy(0.72f),
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (current != null && format.isNotBlank()) {
                                Text(format, color = HoloColors.Mint, fontSize = (10f * scale).sp,
                                    lineHeight = (12f * scale).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        val favorite = current?.let { it.id in favs } == true
                        IconButton(onClick = { current?.let(vm::toggleFavorite) }, enabled = current != null,
                            modifier = Modifier.size((34f * scale).dp)) {
                            Icon(if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                if (favorite) "Remove favorite" else "Add favorite",
                                tint = if (favorite) HoloColors.Rose else Color.White.copy(0.72f),
                                modifier = Modifier.size((22f * scale).dp))
                        }
                        IconButton(onClick = { current?.let(onMore) }, enabled = current != null,
                            modifier = Modifier.size((30f * scale).dp)) {
                            Icon(Icons.Rounded.MoreVert, "Song options", tint = Color.White.copy(0.8f),
                                modifier = Modifier.size((21f * scale).dp))
                        }
                    }
                    if (showSpectrum) HomeSpectrum(accent, Modifier.fillMaxWidth().height((10f * scale).dp))
                    Row(Modifier.weight(0.83f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(fmt(shownPosition.coerceIn(0L, dur.coerceAtLeast(0L))), fontSize = (11f * scale).sp,
                            lineHeight = (13f * scale).sp, color = accent, fontWeight = FontWeight.Bold)
                        Slider(
                            value = displayedFraction, onValueChange = { dragging = true; dragFraction = it },
                            onValueChangeFinished = {
                                if (dragging && seekable && dur > 0) vm.seek((dragFraction.toDouble() * dur).toLong())
                                dragging = false
                            },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            enabled = seekable && current != null && dur > 0,
                            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent,
                                inactiveTrackColor = Color.White.copy(0.18f))
                        )
                        Text(fmt(dur), fontSize = (11f * scale).sp, lineHeight = (13f * scale).sp, color = Color.White.copy(0.78f))
                    }
                    Row(Modifier.weight(1.12f).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically) {
                        HomeTransport(Icons.Rounded.Shuffle, if (shuffle) "Shuffle on" else "Shuffle off", shuffle, HoloColors.Cyan, controlSize) { vm.toggleShuffle() }
                        IconButton(onClick = { vm.previous() }, modifier = Modifier.size(controlSize)) {
                            Icon(Icons.Rounded.SkipPrevious, "Previous song", Modifier.size((27f * scale).dp))
                        }
                        PlayButton3D(playing, displayedFraction, { vm.togglePlay() }, playSize)
                        IconButton(onClick = { vm.next() }, modifier = Modifier.size(controlSize)) {
                            Icon(Icons.Rounded.SkipNext, "Next song", Modifier.size((27f * scale).dp))
                        }
                        val repeatLabel = when (repeat) {
                            Player.REPEAT_MODE_ALL -> "All"
                            Player.REPEAT_MODE_ONE -> "1"
                            else -> "Off"
                        }
                        HomeTransport(Icons.Rounded.Repeat, "Repeat $repeatLabel", repeat != Player.REPEAT_MODE_OFF,
                            HoloColors.Violet, controlSize, stateLabel = repeatLabel) { vm.cycleRepeat() }
                    }
                }
            }

            Row(Modifier.fillMaxWidth().weight(0.45f), horizontalArrangement = Arrangement.spacedBy(gap)) {
                HomeNeighbor("PREVIOUS", prevSong, HoloColors.Blue, Modifier.weight(1f).fillMaxHeight(), scale) { vm.playPrevSong() }
                HomeNeighbor("NEXT", nextSong, HoloColors.Rose, Modifier.weight(1f).fillMaxHeight(), scale) { vm.playNextSong() }
            }
            Glass(Modifier.fillMaxWidth().weight(0.68f), corner = 15.dp, tint = HoloColors.Blue, lift = 1.dp) {
                Column(Modifier.fillMaxSize().padding(horizontal = 5.dp, vertical = 3.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(Modifier.fillMaxWidth().clickable { recentDialog = true },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Recent", fontSize = (11f * scale).sp, lineHeight = (13f * scale).sp,
                            color = accent, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text("${recents.size} tracks  ›", fontSize = (10f * scale).sp, lineHeight = (12f * scale).sp,
                            color = Color.White.copy(0.80f), maxLines = 1)
                    }
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        if (recents.isEmpty()) {
                            Text("No recent tracks", fontSize = (11f * scale).sp, color = Color.White.copy(0.65f))
                        } else {
                            recents.take(5).forEachIndexed { i, song ->
                                val selected = current?.id == song.id
                                Column(Modifier.weight(1f).fillMaxHeight()
                                    .then(if (selected) Modifier.selectedPanel(8.dp, accent)
                                        else Modifier.holoSurface(8.dp, HoloColors.Blue, lift = 0.dp, strength = 0.62f))
                                    .clickable { vm.playList(recents, i) }.padding(horizontal = 2.dp, vertical = 2.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                        ArtThumb(song, Modifier.size((30f * scale).dp).clip(RoundedCornerShape(5.dp)))
                                    }
                                    Text(song.title, color = Color.White, fontSize = (9f * scale).sp,
                                        lineHeight = (11f * scale).sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                                }
                            }
                            kotlin.repeat((5 - recents.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            Glass(Modifier.fillMaxWidth().weight(0.43f), corner = 16.dp, tint = HoloColors.Violet, lift = 2.dp) {
                Row(Modifier.fillMaxSize().padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    val text = if (lyrics.isEmpty()) "Lyrics" else {
                        val idx = lyrics.indexOfLast { it.timeMs <= shownPosition }
                        lyrics.getOrNull(idx)?.text?.ifBlank { "Lyrics" } ?: "Lyrics"
                    }
                    Column(Modifier.weight(1.35f).fillMaxHeight().clickable { onNav(Screen.Lyrics) }.padding(horizontal = 5.dp),
                        verticalArrangement = Arrangement.Center) {
                        Text(text, color = if (lyrics.isNotEmpty()) HoloColors.Violet else Color.White,
                            fontSize = (12f * scale).sp, lineHeight = (14f * scale).sp,
                            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (lyrics.isEmpty()) "Load synced lyrics" else "Open lyrics", color = Color.White.copy(0.58f),
                            fontSize = (9f * scale).sp, lineHeight = (11f * scale).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    HomeSmallAction(Icons.Rounded.QueueMusic, "Queue", "${queue.size}", false, HoloColors.Blue,
                        Modifier.weight(0.8f).fillMaxHeight(), scale) { onNav(Screen.Queue) }
                    HomeSmallAction(Icons.Rounded.Bedtime, "Sleep timer", if (sleepLeft > 0) fmt(sleepLeft) else "Sleep", sleepLeft > 0,
                        HoloColors.Mint, Modifier.weight(0.8f).fillMaxHeight(), scale, onSleep)
                }
            }
        }
    }
}

@Composable
private fun HomeNeighbor(label: String, song: Song?, tint: Color, modifier: Modifier, scale: Float, onClick: () -> Unit) {
    Glass(modifier.clickable(enabled = song != null, onClick = onClick), corner = 15.dp, tint = tint, lift = 2.dp) {
        Row(Modifier.fillMaxSize().padding(4.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ArtThumb(song, Modifier.size((30f * scale).dp).clip(RoundedCornerShape(8.dp)))
            Column(Modifier.weight(1f)) {
                Text(label, fontSize = (9f * scale).sp, lineHeight = (11f * scale).sp, color = tint,
                    fontWeight = FontWeight.Bold, maxLines = 1)
                Text(song?.title ?: "—", fontSize = (12f * scale).sp, lineHeight = (14f * scale).sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun HomeSpectrum(accent: Color, modifier: Modifier) {
    val spectrum by AudioFx.spectrum.collectAsState()
    Spectrum(spectrum, modifier, accent)
}

@Composable
private fun VisualModeButton(label: String, selected: Boolean, modifier: Modifier, scale: Float, onClick: () -> Unit) {
    val tint = if (label == "Vinyl") HoloColors.Violet else HoloColors.Cyan
    Box(modifier
        .then(if (selected) Modifier.selectedHolo(9.dp, tint) else Modifier.holoSurface(9.dp, tint, lift = 0.dp, strength = 0.8f))
        .clickable(onClick = onClick).padding(horizontal = 3.dp), contentAlignment = Alignment.Center) {
        Text(label, color = if (selected) HoloColors.Ink else Color.White,
            fontSize = (10f * scale).sp, lineHeight = (12f * scale).sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun HomeTransport(icon: ImageVector, label: String, selected: Boolean, tint: Color,
    size: androidx.compose.ui.unit.Dp, stateLabel: String? = null, onClick: () -> Unit) {
    Box(Modifier.size(size)
        .then(if (selected) Modifier.selectedHolo(13.dp, tint) else Modifier.holoSurface(13.dp, tint, lift = 0.dp, strength = 0.42f))
        .clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        val ink = if (selected) HoloColors.Ink else Color.White.copy(0.78f)
        if (stateLabel == null) {
            Icon(icon, label, tint = ink, modifier = Modifier.size(size * 0.56f))
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(icon, label, tint = ink, modifier = Modifier.size(size * 0.50f))
                Text(stateLabel, color = ink, fontSize = (size.value * 0.23f).sp,
                    lineHeight = (size.value * 0.25f).sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

@Composable
private fun HomeSmallAction(icon: ImageVector, label: String, value: String, selected: Boolean, tint: Color,
    modifier: Modifier, scale: Float, onClick: () -> Unit) {
    Row(modifier.then(if (selected) Modifier.selectedPanel(10.dp, tint) else Modifier.holoSurface(10.dp, tint, lift = 0.dp, strength = 0.58f))
        .clickable(onClick = onClick).padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, label, tint = tint, modifier = Modifier.size((18f * scale).dp))
        Spacer(Modifier.width(4.dp))
        Column {
            Text(if (label == "Queue") "Queue" else "Sleep", fontSize = (9f * scale).sp, lineHeight = (11f * scale).sp, color = tint, maxLines = 1)
            if (value != "Sleep") Text(value, fontSize = (11f * scale).sp, lineHeight = (13f * scale).sp,
                color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
fun QueueScreen(vm: PlayerViewModel, onBack: () -> Unit) {
    val accent = LocalAccent.current
    val queue by vm.queue.collectAsState()
    val idx by vm.currentIndex.collectAsState()
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(32.dp)) }
            NeonTitle("Up next  (${queue.size})", 22.sp)
        }
        if (queue.isEmpty()) Text("Queue is empty", Modifier.padding(24.dp), color = Color.White.copy(0.6f))
        LazyColumn(Modifier.weight(1f)) {
            itemsIndexed(queue) { i, s ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(14.dp))
                        .then(if (i == idx) Modifier.selectedPanel(14.dp, accent) else Modifier.holoSurface(14.dp, HoloColors.Blue, lift = 0.dp, strength = 0.48f))
                        .clickable { vm.playQueueIndex(i) }.padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ArtThumb(s, Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)))
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Text(s.title, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color.White, fontWeight = if (i == idx) FontWeight.Bold else FontWeight.SemiBold)
                        Text(s.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = Color.White.copy(0.6f))
                    }
                    IconButton(onClick = { vm.moveInQueue(i, i - 1) }) { Icon(Icons.Rounded.KeyboardArrowUp, null) }
                    IconButton(onClick = { vm.moveInQueue(i, i + 1) }) { Icon(Icons.Rounded.KeyboardArrowDown, null) }
                    IconButton(onClick = { vm.removeFromQueue(i) }) { Icon(Icons.Rounded.Close, null) }
                }
            }
        }
    }
}

@Composable
fun EqualizerScreen(vm: PlayerViewModel, onBack: () -> Unit) {
    val sourceFormat by vm.sourceFormat.collectAsState()
    val accent = LocalAccent.current
    val bands by AudioFx.bands.collectAsState()
    val enabled by AudioFx.enabled.collectAsState()
    val boom by AudioFx.boom.collectAsState()
    val spatial by AudioFx.spatial.collectAsState()
    val status by AudioFx.status.collectAsState()
    val route by OutputRoute.state.collectAsState()
    val bass by AudioFx.bass.collectAsState()
    val virt by AudioFx.virtualizer.collectAsState()
    val selected by AudioFx.selectedPreset.collectAsState()
    val custom by AudioFx.customPresets.collectAsState()
    var advanced by remember { mutableStateOf(false) }
    var saveDialog by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    val bassSlider = SliderDefaults.colors(thumbColor = HoloColors.Amber, activeTrackColor = HoloColors.Amber, inactiveTrackColor = Color.White.copy(0.2f))
    val spatialSlider = SliderDefaults.colors(thumbColor = HoloColors.Violet, activeTrackColor = HoloColors.Violet, inactiveTrackColor = Color.White.copy(0.2f))

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SubHeader("Audio Lab", onBack)
        Glass(Modifier.fillMaxWidth(), corner = 20.dp, tint = HoloColors.Mint) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("PURE AUDIO", color = HoloColors.Mint, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("Bypass EQ, bass and 3D effects", fontSize = 12.sp, color = Color.White.copy(0.68f))
                    }
                    Switch(!enabled, { AudioFx.setEnabled(!it) }, colors = SwitchDefaults.colors(checkedTrackColor = HoloColors.Mint, checkedThumbColor = HoloColors.Ink))
                }
                Text("App effects bypassed in Pure Audio. Hi-res PCM requested where supported.",
                    fontSize = 11.sp, color = Color.White.copy(0.72f))
                if (sourceFormat.isNotBlank()) Text("Source: $sourceFormat", fontSize = 12.sp,
                    color = HoloColors.Mint, fontWeight = FontWeight.SemiBold)
                Text(route.label, fontSize = 11.sp, color = Color.White.copy(0.82f), fontWeight = FontWeight.Medium)
                if (route.bluetooth) Text("TWS quality depends on negotiated codec, phone and earbuds. Lossless source ≠ lossless Bluetooth.",
                    fontSize = 11.sp, color = Color.White.copy(0.66f))
                if (!enabled && route.systemSpatial) Text("Android spatializer is enabled outside this app.",
                    fontSize = 11.sp, color = Color.White.copy(0.66f))
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("Comfort", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = HoloColors.Mint)
                        Text("Gentle treble, balanced low end", fontSize = 11.sp, color = Color.White.copy(0.73f))
                    }
                    QuickSoundButton("Use Comfort", enabled && selected == "Comfort" && !boom && !spatial,
                        Modifier.width(100.dp), tint = HoloColors.Mint) { AudioFx.setComfort() }
                }
                if (enabled && selected == "Comfort" && status.ready && !status.equalizerActive) {
                    Text("Comfort EQ is unavailable on this device/session. Use Pure Audio.",
                        fontSize = 11.sp, color = Color.White.copy(0.72f), modifier = Modifier.padding(top = 5.dp))
                }
            }
        }
        Glass(Modifier.fillMaxWidth(), corner = 20.dp, tint = HoloColors.Amber) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("BOOM BASS", color = HoloColors.Amber, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("Deep sub-bass with headroom protection", fontSize = 12.sp, color = Color.White.copy(0.68f))
                    }
                    Switch(enabled && boom, { AudioFx.setBoom(it) }, colors = SwitchDefaults.colors(checkedTrackColor = HoloColors.Amber, checkedThumbColor = HoloColors.Ink))
                }
                if (enabled && boom) {
                    Text("Intensity · ${bass / 10}%", color = HoloColors.Amber, fontWeight = FontWeight.SemiBold)
                    Slider(bass.toFloat(), { AudioFx.setBass(it.toInt()) }, valueRange = 0f..1000f, colors = bassSlider)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(350 to "Deep", 650 to "Punch", 1000 to "BOOM").forEach { (v, label) ->
                            QuickSoundButton(label, bass == v, Modifier.weight(1f), tint = HoloColors.Amber) { AudioFx.setBass(v) }
                        }
                    }
                    val label = when {
                        bass == 0 -> "Intensity is zero"
                        !status.ready -> "Waiting for playback"
                        status.bassActive -> "Bass enabled on current audio session"
                        else -> "Bass effect unavailable on this device/session"
                    }
                    Text(label, fontSize = 12.sp, color = if (status.bassActive) accent else Color.White.copy(0.7f),
                        modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
        Glass(Modifier.fillMaxWidth(), corner = 20.dp, tint = HoloColors.Violet) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("3D SOUND", color = HoloColors.Violet, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("Natural to immersive headphone soundstage", fontSize = 12.sp, color = Color.White.copy(0.68f))
                    }
                    Switch(enabled && spatial, { AudioFx.setSpatial(it) }, colors = SwitchDefaults.colors(checkedTrackColor = HoloColors.Violet, checkedThumbColor = HoloColors.Ink))
                }
                if (enabled && spatial) {
                    if (!status.ready || status.spatialAdjustable) {
                        Text("Width · ${virt / 10}%", color = HoloColors.Violet, fontWeight = FontWeight.SemiBold)
                        Slider(virt.toFloat(), { AudioFx.setVirtualizer(it.toInt()) }, valueRange = 0f..1000f, colors = spatialSlider)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(300 to "Natural", 550 to "Wide", 800 to "Immersive").forEach { (v, label) ->
                                QuickSoundButton(label, virt == v, Modifier.weight(1f), tint = HoloColors.Violet) { AudioFx.setVirtualizer(v) }
                            }
                        }
                        Spacer(Modifier.height(7.dp))
                    }
                    Text(when {
                        virt == 0 -> "Intensity is zero"
                        !status.ready -> "Waiting for playback"
                        route.systemSpatial -> "Android spatializer enabled; app virtualizer skipped to avoid stacking"
                        status.spatialAvailable && !status.spatialAdjustable -> "Fixed-strength effect skipped for clean playback"
                        status.binauralActive -> "Binaural headphone virtualizer enabled"
                        status.spatialActive -> "Adaptive virtualizer enabled on current audio session"
                        else -> "Virtualizer unavailable on this device/session"
                    }, fontSize = 12.sp, color = if (status.spatialActive) accent else Color.White.copy(0.7f))
                }
            }
        }
        Text("For longer sessions, listen at a comfortable volume. Pure Audio or Comfort keeps added effects minimal.",
            fontSize = 11.sp, color = Color.White.copy(0.66f), modifier = Modifier.padding(horizontal = 4.dp))
        Glass(Modifier.fillMaxWidth().clickable { advanced = !advanced }, corner = 16.dp) {
            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Music profiles & equalizer", fontWeight = FontWeight.SemiBold)
                    Text(if (enabled) selected else "Pure Audio · FX bypassed", fontSize = 12.sp,
                        fontWeight = FontWeight.Bold, color = accent)
                }
                Icon(if (advanced) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, null)
            }
        }
        // Presets are immediately discoverable; only the manual 10-band sliders expand.
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val all = AudioFx.builtinPresets.keys.toList() + custom.keys.toList()
            itemsIndexed(all) { _, preset -> Chip(preset, enabled && preset == selected) { AudioFx.applyPreset(preset) } }
            item { Chip("+ Save preset", false) { name = ""; saveDialog = true } }
        }
        Text(
            if (!enabled) "Choose a music profile to enable its EQ."
            else (AudioFx.presetDescriptions[selected] ?: "Custom tone profile") +
                (if (status.ready && bands.any { it != 0f })
                    (if (status.equalizerActive) " · EQ active" else " · EQ unavailable")
                else ""),
            fontSize = 12.sp, color = if (enabled && status.equalizerActive) HoloColors.Mint else Color.White.copy(0.77f))
        if (selected in custom.keys) {
            TextButton(onClick = { AudioFx.deleteCustom(selected); AudioFx.applyPreset("Flat") }) { Text("Delete preset") }
        }
        if (advanced) {
            Glass(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(horizontal = 7.dp, vertical = 14.dp)) {
                    for (i in 0 until 10) {
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("%+.0f".format(bands[i]), fontSize = 10.sp, color = accent)
                            VSlider(bands[i], { AudioFx.setBand(i, it) }, Modifier.fillMaxWidth().height(160.dp).padding(vertical = 6.dp))
                            Text(AudioFx.freqLabels[i], fontSize = 10.sp, color = Color.White.copy(0.7f))
                        }
                    }
                }
            }
            Text("Genre curves map to device EQ bands. Relative gain and headroom are adjusted to reduce overload.", fontSize = 11.sp, color = Color.White.copy(0.65f))
        }
        Spacer(Modifier.height(10.dp))
    }
    if (saveDialog) {
        AlertDialog(onDismissRequest = { saveDialog = false }, title = { Text("Save custom preset") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Preset name") }) },
            confirmButton = { TextButton(onClick = { AudioFx.saveCustom(name); saveDialog = false }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { saveDialog = false }) { Text("Cancel") } })
    }
}

@Composable
private fun SubHeader(title: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, null) }
        NeonTitle(title, 24.sp)
    }
}

@Composable
private fun SettingsRow(icon: ImageVector, title: String, sub: String, onClick: () -> Unit) {
    val a1 = when (icon) {
        Icons.Rounded.GraphicEq -> HoloColors.Violet
        Icons.Rounded.LibraryMusic -> HoloColors.Cyan
        Icons.Rounded.Palette -> HoloColors.Rose
        Icons.Rounded.AccountCircle -> HoloColors.Blue
        Icons.Rounded.Backup -> HoloColors.Mint
        else -> LocalAccent.current
    }
    Glass(Modifier.fillMaxWidth().padding(vertical = 5.dp).tilt3D(6f).clickable(onClick = onClick), corner = 18.dp, tint = a1) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).holoSurface(14.dp, a1, lift = 2.dp), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = a1)
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(sub, fontSize = 12.sp, color = Color.White.copy(0.6f))
            }
            Icon(Icons.Rounded.KeyboardArrowRight, null, tint = Color.White.copy(0.6f))
        }
    }
}

@Composable
private fun SwitchRow(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val a1 = LocalAccent.current
    Glass(Modifier.fillMaxWidth().padding(top = 10.dp), corner = 18.dp) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(sub, fontSize = 12.sp, color = Color.White.copy(0.6f))
            }
            Switch(checked, onChange, colors = SwitchDefaults.colors(checkedTrackColor = a1, checkedThumbColor = Color.Black))
        }
    }
}

@Composable
fun SettingsHomeScreen(onOpen: (Screen) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        NeonTitle("Settings", 28.sp, Modifier.padding(start = 6.dp, top = 8.dp, bottom = 12.dp))
        SettingsRow(Icons.Rounded.GraphicEq, "Audio Lab", "BOOM Bass, 3D Sound, Pure Audio, advanced EQ") { onOpen(Screen.Equalizer) }
        SettingsRow(Icons.Rounded.LibraryMusic, "Song library", "Minimum duration, recordings & voice notes filter") { onOpen(Screen.SettingsLibrary) }
        SettingsRow(Icons.Rounded.Palette, "Themes", "Accent colours, Album Auto") { onOpen(Screen.SettingsThemes) }
        SettingsRow(Icons.Rounded.AccountCircle, "Hologram photo", "Change photo, auto hologram, plate name") { onOpen(Screen.SettingsHolo) }
        SettingsRow(Icons.Rounded.Backup, "Backup & restore", "Playlists, favorites, tags, EQ presets, hidden songs") { onOpen(Screen.SettingsBackup) }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun LibrarySettingsScreen(vm: PlayerViewModel, onBack: () -> Unit) {
    val accent = LocalAccent.current
    val minSec by vm.minDurationSec.collectAsState()
    val hideRec by vm.hideRecordings.collectAsState()
    val hideChat by vm.hideChatAudio.collectAsState()
    val songs by vm.songs.collectAsState()
    var tmp by remember(minSec) { mutableFloatStateOf(minSec.toFloat()) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        SubHeader("Song library", onBack)
        Glass(Modifier.fillMaxWidth().padding(top = 8.dp), corner = 18.dp) {
            Column(Modifier.padding(16.dp)) {
                Text("Minimum song duration: ${tmp.toInt()} sec", fontWeight = FontWeight.SemiBold)
                Slider(
                    tmp, { tmp = it }, valueRange = 0f..300f, steps = 59,
                    onValueChangeFinished = { vm.setMinDuration(tmp.toInt()) },
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = Color.White.copy(0.2f))
                )
                Text("Audio shorter than this is counted as a ringtone / short clip and is not added to the library.", fontSize = 12.sp, color = Color.White.copy(0.6f))
            }
        }
        SwitchRow("Hide recorded audio", "Voice recorder and call recordings", hideRec) { vm.setHideRecordings(it) }
        SwitchRow("Hide WhatsApp & chat voice notes", "WhatsApp, Telegram, Messenger, .opus voice notes", hideChat) { vm.setHideChatAudio(it) }
        Text("Songs in library: ${songs.size}", Modifier.padding(16.dp), color = accent, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun ThemesScreen(vm: PlayerViewModel, onBack: () -> Unit) {
    val idx by vm.themeIndex.collectAsState()
    val accent = LocalAccent.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        SubHeader("Themes", onBack)
        Spacer(Modifier.height(8.dp))
        Themes.forEachIndexed { i, t ->
            val tint = if (i == AUTO_THEME) accent else t.color
            Box(Modifier.fillMaxWidth().padding(vertical = 5.dp).tilt3D(6f)
                .then(if (i == idx) Modifier.selectedPanel(18.dp, tint) else Modifier.holoSurface(18.dp, tint))
                .clickable { vm.setTheme(i) }) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(26.dp).clip(RoundedCornerShape(50)).background(if (i == AUTO_THEME) accent else t.color))
                    Spacer(Modifier.width(14.dp))
                    Text(t.name, Modifier.weight(1f), fontWeight = if (i == idx) FontWeight.Bold else FontWeight.SemiBold)
                    if (i == idx) Icon(Icons.Rounded.Check, null, tint = accent)
                }
            }
        }
        Text("Album Auto picks the accent colour from the current album art.", fontSize = 12.sp, color = Color.White.copy(0.5f), modifier = Modifier.padding(12.dp))
    }
}

@Composable
fun HoloSettingsScreen(vm: PlayerViewModel, actions: Actions, onBack: () -> Unit) {
    val accent = LocalAccent.current
    val holoStatus by vm.holoStatus.collectAsState()
    val savedName by vm.holoName.collectAsState()
    var plate by remember(savedName) { mutableStateOf(savedName) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        SubHeader("Hologram photo", onBack)
        Glass(Modifier.fillMaxWidth().padding(top = 8.dp), corner = 18.dp) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    "Pick any portrait photo. The app finds the person on your phone (no internet needed) and builds the same blue hologram design.",
                    fontSize = 12.sp, color = Color.White.copy(0.65f)
                )
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("✨ Auto hologram", true) { actions.pickHoloAuto() }
                    Chip("Use image as is", false) { actions.pickHoloRaw() }
                }
                OutlinedTextField(
                    plate, { plate = it }, singleLine = true, label = { Text("Name on the plate") },
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                )
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("Save name", false) { vm.setHoloName(plate) }
                    Chip("Reset to default photo", false) { vm.resetHolo() }
                }
                if (holoStatus.isNotEmpty()) Text(holoStatus, Modifier.padding(top = 10.dp), color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun BackupScreen(vm: PlayerViewModel, actions: Actions, onBack: () -> Unit) {
    val hidden by vm.hiddenCount.collectAsState()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        SubHeader("Backup & restore", onBack)
        Glass(Modifier.fillMaxWidth().padding(top = 8.dp), corner = 18.dp) {
            Column(Modifier.padding(16.dp)) {
                Text("Playlists, favorites, hidden songs, renamed tags, lyrics links and EQ presets are saved to one file.", fontSize = 12.sp, color = Color.White.copy(0.65f))
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("Backup to file", true) { actions.backup() }
                    Chip("Restore", false) { actions.restore() }
                }
                Text("Hidden songs: $hidden", Modifier.padding(top = 14.dp, bottom = 6.dp), fontWeight = FontWeight.SemiBold)
                if (hidden > 0) Chip("Unhide all", false) { vm.unhideAll() }
            }
        }
    }
}

@Composable
fun LyricsScreen(vm: PlayerViewModel, pick: () -> Unit, onBack: () -> Unit) {
    val accent = LocalAccent.current
    val lyrics by vm.lyrics.collectAsState()
    val pos by vm.positionMs.collectAsState()
    val current by vm.current.collectAsState()
    val state = rememberLazyListState()
    val idx = lyrics.indexOfLast { it.timeMs <= pos }
    LaunchedEffect(idx) { if (idx >= 0) state.animateScrollToItem(max(0, idx - 3)) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(32.dp)) }
            Column(Modifier.weight(1f)) {
                Text(current?.title ?: "Lyrics", fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(current?.artist ?: "", fontSize = 12.sp, color = Color.White.copy(0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Row(Modifier.padding(start = 8.dp, bottom = 4.dp)) { Chip("Load .lrc", false, pick) }
        if (lyrics.isEmpty()) {
            Text(
                "No synced lyrics for this song.\nTap \"Load .lrc\" to choose a lyrics file.",
                Modifier.fillMaxWidth().padding(32.dp), textAlign = TextAlign.Center, color = Color.White.copy(0.55f)
            )
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = state, contentPadding = PaddingValues(vertical = 40.dp)) {
            itemsIndexed(lyrics) { i, l ->
                Text(
                    l.text.ifBlank { "♪" },
                    Modifier.fillMaxWidth().padding(vertical = 2.dp)
                        .then(if (i == idx) Modifier.selectedPanel(14.dp, accent) else Modifier.clip(RoundedCornerShape(14.dp)))
                        .clickable { vm.seek(l.timeMs) }.padding(vertical = 10.dp, horizontal = 8.dp),
                    textAlign = TextAlign.Center,
                    fontSize = if (i == idx) 24.sp else 18.sp,
                    fontWeight = if (i == idx) FontWeight.Black else FontWeight.Medium,
                    color = if (i == idx) accent else Color.White.copy(0.45f)
                )
            }
        }
    }
}
