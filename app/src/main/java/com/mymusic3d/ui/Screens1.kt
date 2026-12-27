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

enum class Screen { Home, Playing, Library, Equalizer, Queue, Settings, Lyrics, SettingsThemes, SettingsLibrary, SettingsHolo, SettingsBackup }

@Composable
private fun SoundQuickControls(onOpen: () -> Unit) {
    val enabled by AudioFx.enabled.collectAsState()
    val boom by AudioFx.boom.collectAsState()
    val spatial by AudioFx.spatial.collectAsState()
    val status by AudioFx.status.collectAsState()
    val route by OutputRoute.state.collectAsState()
    val accent = LocalAccent.current

    Glass(Modifier.fillMaxWidth(), corner = 18.dp) {
        Row(Modifier.fillMaxWidth().padding(5.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            QuickSoundButton("BOOM Bass", enabled && boom, Modifier.weight(1f),
                if (enabled && boom && status.ready && !status.bassActive) "!" else null, HoloColors.Amber) {
                AudioFx.setBoom(!(enabled && boom))
            }
            QuickSoundButton("3D Sound", enabled && spatial, Modifier.weight(1f),
                if (enabled && spatial && status.ready && !status.spatialActive && !route.systemSpatial) "!" else null, HoloColors.Violet) {
                AudioFx.setSpatial(!(enabled && spatial))
            }
            QuickSoundButton("Pure Audio", !enabled, Modifier.weight(1f), tint = HoloColors.Mint) { AudioFx.setEnabled(!enabled) }
            IconButton(onClick = onOpen, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Rounded.GraphicEq, "Audio settings", tint = accent)
            }
        }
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

@Composable
fun HomeScreen(vm: PlayerViewModel, onNav: (Screen) -> Unit, onMore: (Song) -> Unit) {
    val accent = LocalAccent.current
    val accent2 = LocalAccent2.current
    val current by vm.current.collectAsState()
    val playing by vm.isPlaying.collectAsState()
    val spectrum by AudioFx.spectrum.collectAsState()
    val recents by vm.recentSongs.collectAsState()
    val pos by vm.positionMs.collectAsState()
    val dur by vm.durationMs.collectAsState()
    val songs by vm.songs.collectAsState()
    
    val prevSong by vm.prevSong.collectAsState()
    val nextSong by vm.nextSong.collectAsState()
    val repeat by vm.repeatMode.collectAsState()
    val shuffle by vm.shuffle.collectAsState()

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        // the rotating 3D hologram is rendered here by OpenGL; the credit sits right under the picture
        Box(Modifier.weight(1f).fillMaxWidth().padding(bottom = 6.dp), contentAlignment = Alignment.BottomCenter) {
            HoloCredit()
        }

        Glass(Modifier.fillMaxWidth().tilt3D(8f)) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { onNav(Screen.Playing) }) {
                    ArtThumb(current, Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(current?.title ?: "Nothing playing", fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(current?.artist ?: "${songs.size} songs in your library", fontSize = 12.sp, color = Color.White.copy(0.65f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { vm.previous() }, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.SkipPrevious, null, Modifier.size(26.dp)) }
                    PlayButton3D(playing, if (dur > 0) pos.toFloat() / dur else 0f, { vm.togglePlay() }, 54.dp)
                    IconButton(onClick = { vm.next() }, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.SkipNext, null, Modifier.size(26.dp)) }
                }
                Spectrum(spectrum, Modifier.fillMaxWidth().height(26.dp).padding(top = 6.dp), accent)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NeighborCard("PREVIOUS", prevSong, { vm.playPrevSong() }, Modifier.weight(1f))
            NeighborCard("NEXT", nextSong, { vm.playNextSong() }, Modifier.weight(1f))
        }
        Spacer(Modifier.height(4.dp))
        SoundQuickControls { onNav(Screen.Equalizer) }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Shuffle all", shuffle) { vm.shuffleAll() }
            Chip("Repeat song", repeat == Player.REPEAT_MODE_ONE) {
                vm.setRepeat(if (repeat == Player.REPEAT_MODE_ONE) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ONE)
            }
            Chip("Library", false) { onNav(Screen.Library) }
            Chip("Equalizer", false) { onNav(Screen.Equalizer) }
        }
        if (recents.isNotEmpty()) {
            Text("Recently played", fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(recents.take(12)) { i, s ->
                    Column(Modifier.width(52.dp).clickable { vm.playList(recents, i) }) {
                        ArtThumb(s, Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)))
                        Text(s.title, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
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
    val format by vm.sourceFormat.collectAsState()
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
            Text("NOW PLAYING", Modifier.weight(1f), fontSize = 12.sp, letterSpacing = 4.sp, color = accent)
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

        if (format.isNotBlank() && current != null) Text(format, fontSize = 11.sp, color = accent, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, maxLines = 1)
        SoundQuickControls { onNav(Screen.Equalizer) }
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
            PlayButton3D(playing, if (dur > 0) pos.toFloat() / dur else 0f, { vm.togglePlay() }, 76.dp)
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
            IconButton(onClick = { onNav(Screen.Queue) }) { Icon(Icons.Rounded.QueueMusic, null, tint = Color.White.copy(0.8f)) }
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
                        .then(if (i == idx) Modifier.selectedPanel(14.dp, accent) else Modifier)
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
