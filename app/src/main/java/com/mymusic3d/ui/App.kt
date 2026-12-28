package com.mymusic3d.ui

import android.graphics.BitmapFactory
import android.opengl.GLSurfaceView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.withContext
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import com.mymusic3d.R
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.mymusic3d.audio.AudioFx
import com.mymusic3d.data.ArtLoader
import com.mymusic3d.data.Song
import com.mymusic3d.gl.SceneRenderer
import com.mymusic3d.playback.PlayerViewModel

@Composable
fun App(vm: PlayerViewModel, granted: Boolean, requestPerms: () -> Unit, actions: Actions) {
    val ctx = LocalContext.current
    val renderer = remember { SceneRenderer() }
    var screen by remember { mutableStateOf(Screen.Home) }
    var vinylMode by rememberSaveable { mutableStateOf(false) }
    val libraryState = rememberSaveableStateHolder()
    val current by vm.current.collectAsState()
    val playing by vm.isPlaying.collectAsState()
    val songs by vm.songs.collectAsState()
    val art by vm.artBitmap.collectAsState()
    val themeIdx by vm.themeIndex.collectAsState()
    val artAccent by vm.accentArt.collectAsState()
    val favs by vm.favorites.collectAsState()
    val playlists by vm.playlists.collectAsState()
    var menuSong by remember { mutableStateOf<Song?>(null) }
    var pickFor by remember { mutableStateOf<Song?>(null) }
    var sleepDialog by remember { mutableStateOf(false) }
    var editSong by remember { mutableStateOf<Song?>(null) }
    var eqReturn by remember { mutableStateOf(Screen.Settings) }
    val playMinutes by vm.playingMinutes.collectAsState()
    var deleteSong by remember { mutableStateOf<Song?>(null) }
    var editTitle by remember { mutableStateOf("") }
    var editArtist by remember { mutableStateOf("") }

    val accent = if (themeIdx == AUTO_THEME) Color(artAccent) else Themes[themeIdx].color

    val holoVer by vm.holoVersion.collectAsState()
    LaunchedEffect(holoVer) {
        val b = withContext(Dispatchers.IO) {
            val f = vm.holoFile()
            (if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null)
                ?: BitmapFactory.decodeResource(ctx.resources, R.drawable.holo)
        }
        if (b != null) renderer.setHolo(b)
    }
    LaunchedEffect(art) { renderer.setLabel(art ?: ArtLoader.placeholder("MY MuSiC 3D")) }
    LaunchedEffect(accent) { renderer.setColors(accent.toArgb()) }
    LaunchedEffect(renderer, vinylMode) { renderer.mode = if (vinylMode) 1 else 0 }
    SideEffect { renderer.playing = playing }
    LaunchedEffect(renderer, playing) {
        AudioFx.spectrum.collect { data ->
            renderer.spectrum = data
            renderer.level = if (playing) data.take(6).average().toFloat().coerceIn(0f, 1f) else 0f
        }
    }
    val go: (Screen) -> Unit = { s ->
        if (s == Screen.Equalizer) eqReturn = if (screen == Screen.Settings) Screen.Settings else screen
        screen = s
    }
    BackHandler(enabled = screen != Screen.Home) {
        screen = when (screen) {
            Screen.Equalizer -> eqReturn
            Screen.SettingsThemes, Screen.SettingsLibrary, Screen.SettingsHolo, Screen.SettingsBackup -> Screen.Settings
            Screen.Queue, Screen.Lyrics -> Screen.Home
            else -> Screen.Home
        }
    }

    MyMusicTheme(accent) {
        Surface(Modifier.fillMaxSize(), color = Color.Transparent, contentColor = Color.White) {
            Box(Modifier.fillMaxSize()) {
                val showScene = screen == Screen.Home
                GLLayer(renderer, granted && showScene)
                if (!showScene || !granted) {
                    HoloBackdrop(Modifier.fillMaxSize())
                }
                if (!granted) {
                    Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(painterResource(R.drawable.logo), null, Modifier.size(180.dp).clip(RoundedCornerShape(36.dp)))
                        NeonTitle("MY MuSiC 3D", 30.sp, Modifier.padding(top = 12.dp))
                        Text("Allow access to your music to begin.", Modifier.padding(vertical = 16.dp), textAlign = TextAlign.Center, color = Color.White.copy(0.7f))
                        Button(onClick = requestPerms, colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black)) { Text("Grant permission") }
                    }
                } else {
                    Column(Modifier.fillMaxSize().statusBarsPadding()) {
                        PlayerHeader(playMinutes)
                        Box(Modifier.weight(1f)) {
                            Crossfade(targetState = screen, animationSpec = tween(150), label = "screen") { sc ->
                                when (sc) {
                                    Screen.Home -> HomeScreen(
                                        vm = vm, onNav = go, onMore = { menuSong = it },
                                        onSleep = { sleepDialog = true }, vinylMode = vinylMode,
                                        onVisualMode = { vinylMode = it; renderer.mode = if (it) 1 else 0 },
                                        onHeroBounds = { x, y, w, h -> renderer.setHeroBounds(x, y, w, h) }
                                    )
                                    Screen.Library -> libraryState.SaveableStateProvider("library") { LibraryScreen(vm) { menuSong = it } }
                                    Screen.Equalizer -> EqualizerScreen(vm) { screen = eqReturn }
                                    Screen.Queue -> QueueScreen(vm) { screen = Screen.Home }
                                    Screen.Settings -> SettingsHomeScreen(go)
                                    Screen.Lyrics -> LyricsScreen(vm, actions.pickLrc) { screen = Screen.Home }
                                    Screen.SettingsThemes -> ThemesScreen(vm) { screen = Screen.Settings }
                                    Screen.SettingsLibrary -> LibrarySettingsScreen(vm) { screen = Screen.Settings }
                                    Screen.SettingsHolo -> HoloSettingsScreen(vm, actions) { screen = Screen.Settings }
                                    Screen.SettingsBackup -> BackupScreen(vm, actions) { screen = Screen.Settings }
                                }
                            }
                        }
                        if (screen != Screen.Home && current != null) {
                            MiniPlayer(vm) { screen = Screen.Home }
                        }
                        BottomBar(if (screen == Screen.Equalizer) eqReturn else screen) { screen = it }
                    }
                }

                menuSong?.let { s ->
                    AlertDialog(
                        onDismissRequest = { menuSong = null },
                        title = { Text(s.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        text = {
                            Column {
                                MenuItem("Play next") { vm.playNext(s); menuSong = null }
                                MenuItem("Add to queue") { vm.addToQueue(s); menuSong = null }
                                MenuItem(if (s.id in favs) "Remove from favorites" else "Add to favorites") { vm.toggleFavorite(s); menuSong = null }
                                MenuItem("Add to playlist") { pickFor = s; menuSong = null }
                                MenuItem("Play this song on repeat") { vm.playOnRepeat(s); menuSong = null }
                                MenuItem("Edit info") { editTitle = s.title; editArtist = s.artist; editSong = s; menuSong = null }
                                MenuItem("Hide from library") { vm.hideSong(s); menuSong = null }
                                MenuItem("Delete from device") { deleteSong = s; menuSong = null }
                            }
                        },
                        confirmButton = { TextButton(onClick = { menuSong = null }) { Text("Close") } }
                    )
                }
                pickFor?.let { s ->
                    AlertDialog(
                        onDismissRequest = { pickFor = null },
                        title = { Text("Add to playlist") },
                        text = {
                            Column {
                                if (playlists.isEmpty()) Text("Create a playlist first (Library → Playlists).")
                                playlists.forEach { p -> MenuItem(p.name) { vm.addToPlaylist(p.id, s); pickFor = null } }
                            }
                        },
                        confirmButton = { TextButton(onClick = { pickFor = null }) { Text("Close") } }
                    )
                }
                editSong?.let { s ->
                    AlertDialog(
                        onDismissRequest = { editSong = null },
                        title = { Text("Edit info") },
                        text = {
                            Column {
                                OutlinedTextField(editTitle, { editTitle = it }, singleLine = true, label = { Text("Title") })
                                Spacer(Modifier.height(8.dp))
                                OutlinedTextField(editArtist, { editArtist = it }, singleLine = true, label = { Text("Artist") })
                                Text("Changes the name shown in this app only; the audio file is not modified.", fontSize = 11.sp, color = Color.White.copy(0.5f), modifier = Modifier.padding(top = 8.dp))
                            }
                        },
                        confirmButton = { TextButton(onClick = { vm.editTags(s, editTitle, editArtist); editSong = null }) { Text("Save") } },
                        dismissButton = { TextButton(onClick = { editSong = null }) { Text("Cancel") } }
                    )
                }
                deleteSong?.let { s ->
                    AlertDialog(
                        onDismissRequest = { deleteSong = null },
                        title = { Text("Delete song?") },
                        text = { Text("\"${s.title}\" will be permanently deleted from your device.") },
                        confirmButton = { TextButton(onClick = { actions.delete(s); deleteSong = null }) { Text("Delete") } },
                        dismissButton = { TextButton(onClick = { deleteSong = null }) { Text("Cancel") } }
                    )
                }
                if (sleepDialog) {
                    AlertDialog(
                        onDismissRequest = { sleepDialog = false },
                        title = { Text("Sleep timer") },
                        text = {
                            Column {
                                listOf(0 to "Off", 10 to "10 minutes", 15 to "15 minutes", 30 to "30 minutes", 45 to "45 minutes", 60 to "1 hour")
                                    .forEach { (m, label) -> MenuItem(label) { vm.setSleepTimer(m); sleepDialog = false } }
                            }
                        },
                        confirmButton = { TextButton(onClick = { sleepDialog = false }) { Text("Close") } }
                    )
                }
            }
        }
    }
}

@Composable
private fun MenuItem(text: String, onClick: () -> Unit) {
    Text(text, Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp), fontSize = 16.sp)
}

@Composable
private fun GLLayer(renderer: SceneRenderer, active: Boolean) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val view = remember {
        GLSurfaceView(ctx).apply {
            setEGLContextClientVersion(2)
            setEGLConfigChooser(8, 8, 8, 0, 16, 0)
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
        }
    }
    DisposableEffect(owner) {
        val ob = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) view.onResume() else if (e == Lifecycle.Event.ON_PAUSE) view.onPause()
        }
        owner.lifecycle.addObserver(ob)
        onDispose { owner.lifecycle.removeObserver(ob); view.onPause() }
    }
    // Render at most ~30fps, only while the Home visual scene is visible.
    LaunchedEffect(view, owner, active) {
        if (active) owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) { view.requestRender(); delay(33) }
        }
    }
    AndroidView({ view }, Modifier.fillMaxSize())
}

@Composable
private fun MiniPlayer(vm: PlayerViewModel, onOpen: () -> Unit) {
    val accent = LocalAccent.current
    val current by vm.current.collectAsState()
    val playing by vm.isPlaying.collectAsState()
    val pos by vm.positionMs.collectAsState()
    val dur by vm.durationMs.collectAsState()
    Glass(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clickable(onClick = onOpen), corner = 20.dp) {
        Column {
            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                ArtThumb(current, Modifier.size(44.dp).holoSurface(12.dp, accent, lift = 2.dp).padding(2.dp).clip(RoundedCornerShape(10.dp)))
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Text(current?.title ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                    Text(current?.artist ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = Color.White.copy(0.6f))
                }
                IconButton(onClick = { vm.togglePlay() }) { Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, Modifier.size(30.dp)) }
                IconButton(onClick = { vm.next() }) { Icon(Icons.Rounded.SkipNext, null) }
            }
            LinearProgressIndicator(
                progress = { if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f },
                modifier = Modifier.fillMaxWidth().height(3.dp), color = accent, trackColor = Color.Transparent
            )
        }
    }
}

/** Compact, shared header. Fixed green credit stays legible across all accent themes. */
@Composable
private fun PlayerHeader(minutes: Int) {
    val accent = LocalAccent.current
    val creditGreen = Color(0xFF86F7A4)
    val creditGlow = Shadow(
        color = Color(0x993AFA75),
        blurRadius = 6f
    )
    Row(
        Modifier.fillMaxWidth()
            .holoSurface(0.dp, accent, lift = 0.dp, strength = 0.76f)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "MY MuSiC 3D",
                color = accent,
                fontWeight = FontWeight.Bold,
                fontSize = 19.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "Played $minutes min",
                color = Color.White.copy(0.65f),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.widthIn(max = 160.dp)) {
            Text(
                "Developed by",
                color = creditGreen,
                style = TextStyle(fontSize = 11.sp, shadow = creditGlow),
                textAlign = TextAlign.End
            )
            Text(
                "Md. Rezwanul Islam",
                color = creditGreen,
                style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, shadow = creditGlow),
                textAlign = TextAlign.End,
                maxLines = 2
            )
        }
    }
}

@Composable
private fun BottomBar(screen: Screen, onNav: (Screen) -> Unit) {
    val items: List<Triple<Screen, ImageVector, String>> = listOf(
        Triple(Screen.Home, Icons.Rounded.Home, "Home"),
        Triple(Screen.Library, Icons.Rounded.LibraryMusic, "Library"),
        Triple(Screen.Settings, Icons.Rounded.Settings, "Settings")
    )
    val tabColors = listOf(HoloColors.Cyan, HoloColors.Amber, HoloColors.Mint)
    val current = when (screen) {
        Screen.Home, Screen.Library -> screen
        Screen.Queue, Screen.Lyrics -> Screen.Home
        else -> Screen.Settings
    }
    Glass(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).navigationBarsPadding(), corner = 28.dp) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            items.forEachIndexed { n, (s, icon, label) ->
                val sel = s == current
                val tc = tabColors[n]
                val lift by animateFloatAsState(if (sel) -1.5f else 0f, spring(dampingRatio = 0.5f), label = "lift")
                val sc by animateFloatAsState(if (sel) 1.05f else 1f, spring(dampingRatio = 0.5f), label = "sc")
                Column(
                    Modifier.weight(1f)
                        .then(if (sel) Modifier.selectedPanel(16.dp, tc) else Modifier.clip(RoundedCornerShape(16.dp)))
                        .clickable { onNav(s) }.padding(vertical = 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        Modifier
                            .graphicsLayer { translationY = lift * density; scaleX = sc; scaleY = sc }
                            .size(32.dp)
                            .background(if (sel) Brush.radialGradient(listOf(tc.copy(0.55f), Color.Transparent)) else Brush.radialGradient(listOf(Color.Transparent, Color.Transparent)), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, null, tint = if (sel) Color.White else tc.copy(0.64f))
                    }
                    Text(label, fontSize = 11.sp, color = if (sel) Color.White else tc.copy(0.77f), fontWeight = if (sel) FontWeight.ExtraBold else FontWeight.Medium, letterSpacing = 0.3.sp)
                }
            }
        }
    }
}
