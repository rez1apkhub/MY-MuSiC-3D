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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.airbnb.lottie.compose.*
import com.mymusic3d.R
import com.mymusic3d.audio.AudioFx
import com.mymusic3d.data.Song
import com.mymusic3d.playback.PlayerViewModel
import kotlin.math.max

enum class Screen { Home, Playing, Library, Equalizer, Queue, Settings, Lyrics }

@Composable
fun HomeScreen(vm: PlayerViewModel, onNav: (Screen) -> Unit, onMore: (Song) -> Unit) {
    val accent = LocalAccent.current
    val current by vm.current.collectAsState()
    val playing by vm.isPlaying.collectAsState()
    val spectrum by AudioFx.spectrum.collectAsState()
    val recents by vm.recentSongs.collectAsState()
    val pos by vm.positionMs.collectAsState()
    val dur by vm.durationMs.collectAsState()
    val songs by vm.songs.collectAsState()
    val comp by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.pulse))
    val prevSong by vm.prevSong.collectAsState()
    val nextSong by vm.nextSong.collectAsState()

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                NeonTitle("MY MuSiC 3D", 26.sp)
                Text("IMMERSIVE AUDIO", fontSize = 11.sp, color = accent, letterSpacing = 4.sp)
            }
            if (playing) LottieAnimation(comp, iterations = LottieConstants.IterateForever, modifier = Modifier.size(44.dp))
            IconButton(onClick = { onNav(Screen.Settings) }) { Icon(Icons.Rounded.Palette, null) }
        }
        // the rotating 3D hologram is rendered here by OpenGL
        Box(Modifier.weight(1f).fillMaxWidth().padding(bottom = 6.dp), contentAlignment = Alignment.BottomCenter) {
            HoloCredit()
        }

        Glass(Modifier.fillMaxWidth().tilt3D(8f)) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { onNav(Screen.Playing) }) {
                    ArtThumb(current, Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(current?.title ?: "Nothing playing", fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(current?.artist ?: "${songs.size} songs in your library", fontSize = 13.sp, color = Color.White.copy(0.65f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { vm.previous() }) { Icon(Icons.Rounded.SkipPrevious, null, Modifier.size(30.dp)) }
                    PlayButton3D(playing, if (dur > 0) pos.toFloat() / dur else 0f, { vm.togglePlay() }, 64.dp)
                    IconButton(onClick = { vm.next() }) { Icon(Icons.Rounded.SkipNext, null, Modifier.size(30.dp)) }
                }
                Spectrum(spectrum, Modifier.fillMaxWidth().height(46.dp).padding(top = 10.dp), accent)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NeighborCard("PREVIOUS", prevSong, { vm.playPrevSong() }, Modifier.weight(1f))
            NeighborCard("NEXT", nextSong, { vm.playNextSong() }, Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Shuffle all", false) { vm.shuffleAll() }
            Chip("Library", false) { onNav(Screen.Library) }
            Chip("Equalizer", false) { onNav(Screen.Equalizer) }
        }
        if (recents.isNotEmpty()) {
            Text("Recently played", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(recents.take(12)) { i, s ->
                    Column(Modifier.width(82.dp).clickable { vm.playList(recents, i) }) {
                        ArtThumb(s, Modifier.size(82.dp).clip(RoundedCornerShape(16.dp)))
                        Text(s.title, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun NowPlayingScreen(vm: PlayerViewModel, onNav: (Screen) -> Unit, onSleep: () -> Unit) {
    val accent = LocalAccent.current
    val current by vm.current.collectAsState()
    val playing by vm.isPlaying.collectAsState()
    val pos by vm.positionMs.collectAsState()
    val dur by vm.durationMs.collectAsState()
    val shuffle by vm.shuffle.collectAsState()
    val repeat by vm.repeatMode.collectAsState()
    val lyrics by vm.lyrics.collectAsState()
    val favs by vm.favorites.collectAsState()
    val sleepLeft by vm.sleepRemainingMs.collectAsState()
    val prevSong by vm.prevSong.collectAsState()
    val nextSong by vm.nextSong.collectAsState()
    var dragging by remember { mutableStateOf(false) }
    var dragPos by remember { mutableFloatStateOf(0f) }
    var repeatDialog by remember { mutableStateOf(false) }

    if (repeatDialog) {
        AlertDialog(
            onDismissRequest = { repeatDialog = false },
            title = { Text("Repeat") },
            text = {
                Column {
                    listOf(
                        Player.REPEAT_MODE_OFF to "Off",
                        Player.REPEAT_MODE_ALL to "Repeat all songs",
                        Player.REPEAT_MODE_ONE to "Repeat this song again and again"
                    ).forEach { (mode, label) ->
                        Row(
                            Modifier.fillMaxWidth().clickable { vm.setRepeat(mode); repeatDialog = false }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = repeat == mode, onClick = { vm.setRepeat(mode); repeatDialog = false })
                            Text(label, fontSize = 16.sp)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { repeatDialog = false }) { Text("Close") } }
        )
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onNav(Screen.Home) }) { Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(32.dp)) }
            Text("NOW PLAYING", Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 12.sp, letterSpacing = 4.sp, color = accent)
            IconButton(onClick = { onNav(Screen.Queue) }) { Icon(Icons.Rounded.QueueMusic, null) }
        }
        Spacer(Modifier.weight(1f)) // 3D vinyl rendered by OpenGL

        Text(current?.title ?: "Nothing playing", fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        Text(current?.let { "${it.artist} • ${it.album}" } ?: "", fontSize = 14.sp, color = Color.White.copy(0.65f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)

        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NeighborCard("PREVIOUS", prevSong, { vm.playPrevSong() }, Modifier.weight(1f))
            NeighborCard("NEXT", nextSong, { vm.playNextSong() }, Modifier.weight(1f))
        }
        Glass(Modifier.fillMaxWidth().padding(top = 8.dp).clickable { onNav(Screen.Lyrics) }, corner = 20.dp) {
            Column(Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (lyrics.isEmpty()) {
                    Text("♪  No synced lyrics — tap to open & load a .lrc file", fontSize = 12.sp, color = Color.White.copy(0.5f), textAlign = TextAlign.Center)
                } else {
                    val idx = lyrics.indexOfLast { it.timeMs <= pos }
                    for (k in 0..1) {
                        val t = lyrics.getOrNull(idx + k)?.text ?: ""
                        Text(
                            t.ifBlank { "·" }, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                            fontSize = if (k == 0) 17.sp else 13.sp, fontWeight = if (k == 0) FontWeight.Bold else FontWeight.Normal,
                            color = if (k == 0) accent else Color.White.copy(0.4f)
                        )
                    }
                }
            }
        }

        Slider(
            value = if (dragging) dragPos else pos.toFloat().coerceAtMost(max(dur, 1L).toFloat()),
            onValueChange = { dragging = true; dragPos = it },
            onValueChangeFinished = { vm.seek(dragPos.toLong()); dragging = false },
            valueRange = 0f..max(dur, 1L).toFloat(),
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = Color.White.copy(0.2f))
        )
        Row(Modifier.fillMaxWidth().offset(y = (-8).dp)) {
            Text(fmt(if (dragging) dragPos.toLong() else pos), fontSize = 12.sp, color = Color.White.copy(0.7f))
            Spacer(Modifier.weight(1f))
            Text(fmt(dur), fontSize = 12.sp, color = Color.White.copy(0.7f))
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.toggleShuffle() }) { Icon(Icons.Rounded.Shuffle, null, tint = if (shuffle) accent else Color.White.copy(0.7f)) }
            IconButton(onClick = { vm.previous() }) { Icon(Icons.Rounded.SkipPrevious, null, Modifier.size(38.dp)) }
            PlayButton3D(playing, if (dur > 0) pos.toFloat() / dur else 0f, { vm.togglePlay() }, 92.dp)
            IconButton(onClick = { vm.next() }) { Icon(Icons.Rounded.SkipNext, null, Modifier.size(38.dp)) }
            IconButton(onClick = { repeatDialog = true }) {
                Icon(if (repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, null,
                    tint = if (repeat != Player.REPEAT_MODE_OFF) accent else Color.White.copy(0.7f))
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { current?.let { vm.toggleFavorite(it) } }) {
                val f = current?.id in favs
                Icon(if (f) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null, tint = if (f) accent else Color.White.copy(0.8f))
            }
            IconButton(onClick = onSleep) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Bedtime, null, tint = if (sleepLeft > 0) accent else Color.White.copy(0.8f))
                    if (sleepLeft > 0) Text(" ${fmt(sleepLeft)}", fontSize = 11.sp, color = accent)
                }
            }
            IconButton(onClick = { onNav(Screen.Equalizer) }) { Icon(Icons.Rounded.GraphicEq, null, tint = Color.White.copy(0.8f)) }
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
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(if (i == idx) accent.copy(0.16f) else Color.Transparent)
                        .clickable { vm.playQueueIndex(i) }.padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ArtThumb(s, Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)))
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Text(s.title, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (i == idx) accent else Color.White, fontWeight = FontWeight.SemiBold)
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
fun EqualizerScreen(onBack: () -> Unit) {
    val accent = LocalAccent.current
    val bands by AudioFx.bands.collectAsState()
    val enabled by AudioFx.enabled.collectAsState()
    val bass by AudioFx.bass.collectAsState()
    val virt by AudioFx.virtualizer.collectAsState()
    val reverb by AudioFx.reverb.collectAsState()
    val selected by AudioFx.selectedPreset.collectAsState()
    val custom by AudioFx.customPresets.collectAsState()
    var saveDialog by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    val sc = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = Color.White.copy(0.2f))

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(32.dp)) }
            NeonTitle("Equalizer", 24.sp, Modifier.weight(1f))
            Switch(enabled, { AudioFx.setEnabled(it) }, colors = SwitchDefaults.colors(checkedTrackColor = accent, checkedThumbColor = Color.Black))
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
            val all = AudioFx.builtinPresets.keys.toList() + custom.keys.toList()
            itemsIndexed(all) { _, p -> Chip(p, p == selected) { AudioFx.applyPreset(p) } }
            item { Chip("+ Save preset", false) { name = ""; saveDialog = true } }
        }
        if (selected in custom.keys) {
            TextButton(onClick = { AudioFx.deleteCustom(selected); AudioFx.applyPreset("Flat") }) { Text("Delete preset \"$selected\"", color = accent) }
        }
        Glass(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(horizontal = 6.dp, vertical = 14.dp)) {
                for (i in 0 until 10) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("%+.0f".format(bands[i]), fontSize = 10.sp, color = accent)
                        VSlider(bands[i], { AudioFx.setBand(i, it) }, Modifier.fillMaxWidth().height(200.dp).padding(vertical = 6.dp))
                        Text(AudioFx.freqLabels[i], fontSize = 10.sp, color = Color.White.copy(0.7f))
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Glass(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Bass Boost  ${bass / 10}%", fontWeight = FontWeight.SemiBold)
                Slider(bass.toFloat(), { AudioFx.setBass(it.toInt()) }, valueRange = 0f..1000f, colors = sc)
                Text("Virtualizer  ${virt / 10}%", fontWeight = FontWeight.SemiBold)
                Slider(virt.toFloat(), { AudioFx.setVirtualizer(it.toInt()) }, valueRange = 0f..1000f, colors = sc)
                Text("Reverb", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(AudioFx.reverbNames) { i, n -> Chip(n, i == reverb) { AudioFx.setReverb(i) } }
                }
            }
        }
        Text("The 10 sliders are mapped onto your device's hardware EQ bands.", fontSize = 11.sp, color = Color.White.copy(0.45f), modifier = Modifier.padding(12.dp))
    }
    if (saveDialog) {
        AlertDialog(
            onDismissRequest = { saveDialog = false },
            title = { Text("Save custom preset") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Preset name") }) },
            confirmButton = { TextButton(onClick = { AudioFx.saveCustom(name); saveDialog = false }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { saveDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun SettingsScreen(vm: PlayerViewModel, actions: Actions, onBack: () -> Unit) {
    val idx by vm.themeIndex.collectAsState()
    val hidden by vm.hiddenCount.collectAsState()
    val holoStatus by vm.holoStatus.collectAsState()
    val savedName by vm.holoName.collectAsState()
    var plate by remember(savedName) { mutableStateOf(savedName) }
    val accent = LocalAccent.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(32.dp)) }
            NeonTitle("Themes", 24.sp)
        }
        Spacer(Modifier.height(8.dp))
        Themes.forEachIndexed { i, t ->
            Glass(Modifier.fillMaxWidth().padding(vertical = 5.dp).tilt3D(6f).clickable { vm.setTheme(i) }, corner = 18.dp) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(26.dp).clip(RoundedCornerShape(50)).background(if (i == AUTO_THEME) accent else t.color))
                    Spacer(Modifier.width(14.dp))
                    Text(t.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    if (i == idx) Icon(Icons.Rounded.Check, null, tint = accent)
                }
            }
        }
        Text("Album Auto picks the accent colour from the current album art.", fontSize = 12.sp, color = Color.White.copy(0.5f), modifier = Modifier.padding(12.dp))

        Text("Backup & library", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(top = 8.dp, bottom = 8.dp))
        Glass(Modifier.fillMaxWidth(), corner = 18.dp) {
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
        Text("Hologram photo", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
        Glass(Modifier.fillMaxWidth(), corner = 18.dp) {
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
        Spacer(Modifier.height(24.dp))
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
            Chip("Load .lrc", false, pick)
        }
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
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { vm.seek(l.timeMs) }.padding(vertical = 10.dp, horizontal = 8.dp),
                    textAlign = TextAlign.Center,
                    fontSize = if (i == idx) 24.sp else 18.sp,
                    fontWeight = if (i == idx) FontWeight.Black else FontWeight.Medium,
                    color = if (i == idx) accent else Color.White.copy(0.45f)
                )
            }
        }
    }
}
