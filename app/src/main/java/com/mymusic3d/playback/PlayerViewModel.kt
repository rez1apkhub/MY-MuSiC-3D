package com.mymusic3d.playback

import android.app.Application
import android.content.ComponentName
import android.graphics.Bitmap
import android.net.Uri
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import com.mymusic3d.widget.MusicWidget
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.Tracks
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.mymusic3d.audio.AudioFx
import com.mymusic3d.audio.OutputRoute
import com.mymusic3d.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PlayerViewModel(private val app: Application) : AndroidViewModel(app) {
    val player: ExoPlayer = AppPlayer.get(app)
    private val dao = AppDatabase.get(app).dao()
    private val prefs = app.getSharedPreferences("ui", 0)
    private val metaPrefs = app.getSharedPreferences("meta", 0)
    private fun hiddenIds(): Set<Long> =
        (metaPrefs.getStringSet("hidden", emptySet()) ?: emptySet()).mapNotNull { it.toLongOrNull() }.toSet()
    private fun applyMeta(list: List<Song>): List<Song> {
        val hidden = hiddenIds()
        return list.filter { it.id !in hidden }.map { s ->
            val t = metaPrefs.getString("tag_${s.id}", null)
            val p = t?.split("\u0001")
            if (p != null && p.size == 2) s.copy(title = p[0], artist = p[1]) else s
        }
    }
    val hiddenCount = MutableStateFlow(hiddenIds().size)
    val minDurationSec = MutableStateFlow(prefs.getInt("min_sec", 30))
    val hideRecordings = MutableStateFlow(prefs.getBoolean("hide_rec", true))
    val hideChatAudio = MutableStateFlow(prefs.getBoolean("hide_chat", true))
    val playingMinutes = MutableStateFlow(0)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var byId: Map<Long, Song> = emptyMap()
    private var lyricsJob: Job? = null
    private var sleepJob: Job? = null

    val songs = MutableStateFlow<List<Song>>(emptyList())
    val loading = MutableStateFlow(false)
    val current = MutableStateFlow<Song?>(null)
    val sourceFormat = MutableStateFlow("")
    val isPlaying = MutableStateFlow(false)
    val positionMs = MutableStateFlow(0L)
    val durationMs = MutableStateFlow(0L)
    val canSeek = MutableStateFlow(false)
    val shuffle = MutableStateFlow(player.shuffleModeEnabled)
    val repeatMode = MutableStateFlow(player.repeatMode)
    val queue = MutableStateFlow<List<Song>>(emptyList())
    val currentIndex = MutableStateFlow(0)
    val nextSong = MutableStateFlow<Song?>(null)
    val prevSong = MutableStateFlow<Song?>(null)
    val lyrics = MutableStateFlow<List<LyricLine>>(emptyList())
    val sleepRemainingMs = MutableStateFlow(0L)
    val artBitmap = MutableStateFlow<Bitmap?>(null)
    val accentArt = MutableStateFlow(0xFF22D3EE.toInt())
    val themeIndex = MutableStateFlow(prefs.getInt("theme", 0))

    val favorites: StateFlow<Set<Long>> = dao.favorites().map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())
    val favoriteSongs: StateFlow<List<Song>> = combine(dao.favorites(), songs) { ids, all ->
        val set = ids.toSet(); all.filter { it.id in set }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val recentSongs: StateFlow<List<Song>> = combine(dao.recents(), songs) { ids, all ->
        val m = all.associateBy { it.id }; ids.mapNotNull { m[it] }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val playlists: StateFlow<List<PlaylistUi>> = combine(dao.playlists(), dao.allPlaylistSongs(), songs) { pls, links, all ->
        val m = all.associateBy { it.id }
        pls.map { p -> PlaylistUi(p.id, p.name, links.filter { it.playlistId == p.id }.mapNotNull { m[it.songId] }) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        AudioFx.init(app)
        // Binding a controller starts MediaSessionService (notification, lock screen, headphone buttons)
        try {
            val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
            controllerFuture = MediaController.Builder(app, token).buildAsync()
        } catch (_: Exception) {
        }
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlayingNow: Boolean) {
                isPlaying.value = isPlayingNow; pushWidget()
                if (isPlayingNow) markCurrentRecent() else saveState()
            }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) { syncCurrent(); updateSourceFormat(player.currentTracks); saveState() }
            override fun onPlaybackStateChanged(playbackState: Int) { refreshProgress() }
            override fun onEvents(player: Player, events: Player.Events) { refreshProgress() }
            override fun onTracksChanged(tracks: Tracks) { updateSourceFormat(tracks) }
            override fun onShuffleModeEnabledChanged(enabled: Boolean) { shuffle.value = enabled; updateNeighbors(); saveState() }
            override fun onRepeatModeChanged(mode: Int) { repeatMode.value = mode; updateNeighbors(); saveState() }
            override fun onTimelineChanged(timeline: Timeline, reason: Int) { syncQueue(); saveState() }
        })
        updateSourceFormat(player.currentTracks)
        isPlaying.value = player.isPlaying
        shuffle.value = player.shuffleModeEnabled
        repeatMode.value = player.repeatMode
        viewModelScope.launch {
            var tick = 0
            var playedMs = 0L
            var pausedMs = 0L
            while (true) {
                refreshProgress()
                delay(200)
                tick++
                if (player.isPlaying) { playedMs += 200; pausedMs = 0 } else { pausedMs += 200; if (pausedMs > 600_000L) playedMs = 0 }
                val mins = (playedMs / 60_000L).toInt()
                if (mins != playingMinutes.value) playingMinutes.value = mins
                if (tick % 25 == 0) { OutputRoute.refresh(); if (player.isPlaying) saveState() }
            }
        }
    }

    /** Selected source track metadata, not a claim about the final DAC output. */
    private fun updateSourceFormat(tracks: Tracks) {
        var result = ""
        loop@ for (group in tracks.groups) {
            if (group.type != C.TRACK_TYPE_AUDIO) continue
            for (i in 0 until group.length) {
                if (!group.isTrackSelected(i)) continue
                val f = group.getTrackFormat(i)
                val codec = when (f.sampleMimeType) {
                    "audio/flac" -> "FLAC · Lossless source"
                    "audio/alac" -> "ALAC · Lossless source"
                    "audio/raw" -> "PCM · Uncompressed source"
                    "audio/mpeg" -> "MP3"
                    "audio/mp4a-latm" -> "AAC"
                    "audio/opus" -> "Opus"
                    "audio/vorbis" -> "Vorbis"
                    else -> f.sampleMimeType?.substringAfter('/')?.uppercase() ?: "Audio"
                }
                val rate = if (f.sampleRate > 0) " · ${f.sampleRate / 1000.0} kHz" else ""
                val channels = if (f.channelCount == 1) " · Mono" else if (f.channelCount == 2) " · Stereo" else if (f.channelCount > 2) " · ${f.channelCount} ch" else ""
                val bits = when (f.pcmEncoding) {
                    C.ENCODING_PCM_16BIT -> " · 16-bit PCM"
                    C.ENCODING_PCM_24BIT -> " · 24-bit PCM"
                    C.ENCODING_PCM_32BIT -> " · 32-bit PCM"
                    C.ENCODING_PCM_FLOAT -> " · Float PCM"
                    else -> ""
                }
                result = codec + rate + channels + if (f.sampleMimeType == "audio/raw") bits else ""
                break@loop
            }
        }
        sourceFormat.value = result
    }

    fun scan() {
        viewModelScope.launch {
            loading.value = true
            val raw = MusicRepository.scan(app, minDurationSec.value * 1000L)
            val list = applyMeta(raw.filter { s ->
                !(hideRecordings.value && isRecording(s.path)) && !(hideChatAudio.value && isChatAudio(s.path))
            })
            byId = list.associateBy { it.id }
            songs.value = list
            loading.value = false
            val cur = current.value
            if (cur != null) byId[cur.id]?.let { updated -> current.value = updated }
            pushWidget()
            restoreIfNeeded()
            syncQueue(); syncCurrent()
        }
    }

    private fun syncQueue() {
        queue.value = (0 until player.mediaItemCount).mapNotNull { byId[player.getMediaItemAt(it).mediaId.toLongOrNull()] }
        currentIndex.value = player.currentMediaItemIndex.coerceAtLeast(0)
        updateNeighbors()
    }

    private fun updateNeighbors() {
        fun at(i: Int): Song? =
            if (i in 0 until player.mediaItemCount) byId[player.getMediaItemAt(i).mediaId.toLongOrNull()] else null
        nextSong.value = at(player.nextMediaItemIndex)
        prevSong.value = at(player.previousMediaItemIndex)
    }

    private fun syncCurrent() {
        currentIndex.value = player.currentMediaItemIndex.coerceAtLeast(0)
        updateNeighbors()
        val s = player.currentMediaItem?.mediaId?.toLongOrNull()?.let { byId[it] }
        if (s != null && s.id == current.value?.id) return
        current.value = s
        pushWidget()
        refreshProgress()
        lyricsJob?.cancel()
        if (s == null) { lyrics.value = emptyList(); artBitmap.value = null; return }
        lyrics.value = emptyList()
        lyricsJob = viewModelScope.launch { lyrics.value = withContext(Dispatchers.IO) { Lyrics.load(app, s) } }
        viewModelScope.launch {
            val b = ArtLoader.load(app, s)
            artBitmap.value = b
            accentArt.value = ArtLoader.dominant(b)
        }
        if (player.isPlaying) markCurrentRecent()
    }

    private fun markCurrentRecent() {
        // Do not treat a restored, paused song as a new listening event.
        val id = player.currentMediaItem?.mediaId?.toLongOrNull() ?: return
        val playedAt = System.currentTimeMillis()
        viewModelScope.launch { dao.addRecent(RecentEntity(id, playedAt)) }
    }

    private fun toItem(s: Song) = MediaItem.Builder()
        .setMediaId(s.id.toString())
        .setUri(s.uri)
        .setMediaMetadata(
            MediaMetadata.Builder().setTitle(s.title).setArtist(s.artist).setAlbumTitle(s.album).setArtworkUri(s.artUri).build()
        ).build()

    fun playList(list: List<Song>, index: Int) {
        if (list.isEmpty()) return
        player.setMediaItems(list.map { toItem(it) }, index.coerceIn(0, list.lastIndex), 0)
        player.prepare()
        player.play()
    }

    fun shuffleAll(list: List<Song> = songs.value) {
        if (list.isEmpty()) return
        player.shuffleModeEnabled = true
        playList(list, list.indices.random())
    }

    fun togglePlay() {
        if (player.mediaItemCount == 0) {
            if (player.shuffleModeEnabled) shuffleAll() else playList(songs.value, 0)
            return
        }
        if (player.isPlaying) player.pause() else {
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
            player.play()
        }
    }

    fun next() { if (player.hasNextMediaItem()) player.seekToNextMediaItem() }
    fun previous() { player.seekToPrevious() }
    private fun refreshProgress() {
        val d = player.duration.coerceAtLeast(0L)
        durationMs.value = d
        positionMs.value = player.currentPosition.coerceAtLeast(0L).let { if (d > 0L) it.coerceAtMost(d) else 0L }
        canSeek.value = player.isCurrentMediaItemSeekable && d > 0L && player.currentMediaItem != null
    }
    fun seek(ms: Long) {
        val d = player.duration
        if (d <= 0L || !player.isCurrentMediaItemSeekable || player.currentMediaItem == null) return
        val target = ms.coerceIn(0L, d)
        player.seekTo(target)
        positionMs.value = target
        saveState()
    }
    fun toggleShuffle() { player.shuffleModeEnabled = !player.shuffleModeEnabled }
    fun cycleRepeat() {
        player.repeatMode = when (player.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    // ---- Queue ----
    fun playNext(s: Song) {
        if (player.mediaItemCount == 0) playList(listOf(s), 0)
        else player.addMediaItem(player.currentMediaItemIndex + 1, toItem(s))
    }
    fun addToQueue(s: Song) {
        if (player.mediaItemCount == 0) playList(listOf(s), 0) else player.addMediaItem(toItem(s))
    }
    fun removeFromQueue(i: Int) { if (i in 0 until player.mediaItemCount) player.removeMediaItem(i) }
    fun moveInQueue(from: Int, to: Int) {
        if (from in 0 until player.mediaItemCount && to in 0 until player.mediaItemCount) player.moveMediaItem(from, to)
    }
    fun playQueueIndex(i: Int) { player.seekTo(i, 0); player.play() }

    // ---- Favorites & playlists ----
    fun toggleFavorite(s: Song) {
        viewModelScope.launch {
            if (s.id in favorites.value) dao.removeFavorite(s.id) else dao.addFavorite(FavoriteEntity(s.id))
        }
    }
    fun createPlaylist(name: String) { if (name.isNotBlank()) viewModelScope.launch { dao.insertPlaylist(PlaylistEntity(name = name.trim())) } }
    fun deletePlaylist(id: Long) { viewModelScope.launch { dao.clearPlaylist(id); dao.deletePlaylist(id) } }
    fun addToPlaylist(pid: Long, s: Song) { viewModelScope.launch { dao.addToPlaylist(PlaylistSongEntity(pid, s.id, System.currentTimeMillis())) } }
    fun removeFromPlaylist(pid: Long, s: Song) { viewModelScope.launch { dao.removeFromPlaylist(pid, s.id) } }

    // ---- Sleep timer ----
    fun setSleepTimer(minutes: Int) {
        sleepJob?.cancel()
        if (minutes <= 0) { sleepRemainingMs.value = 0; return }
        sleepJob = viewModelScope.launch {
            val end = System.currentTimeMillis() + minutes * 60_000L
            while (true) {
                val left = end - System.currentTimeMillis()
                if (left <= 0) break
                sleepRemainingMs.value = left
                delay(1000)
            }
            sleepRemainingMs.value = 0
            player.pause()
        }
    }

    fun setRepeat(mode: Int) { player.repeatMode = mode }
    fun playOnRepeat(s: Song) {
        player.repeatMode = Player.REPEAT_MODE_ONE
        playList(listOf(s), 0)
    }

    fun playNextSong() { if (player.hasNextMediaItem()) player.seekToNextMediaItem() }
    fun playPrevSong() { if (player.hasPreviousMediaItem()) player.seekToPreviousMediaItem() }

    // ---- Resume last session ----
    private var restored = false

    fun saveState() {
        val editor = app.getSharedPreferences("resume", 0).edit()
            .putBoolean("shuffle", player.shuffleModeEnabled)
            .putInt("repeat", player.repeatMode)
        if (player.mediaItemCount > 0) {
            val ids = (0 until player.mediaItemCount).joinToString(",") { player.getMediaItemAt(it).mediaId }
            editor.putString("queue", ids)
                .putLong("current", player.currentMediaItem?.mediaId?.toLongOrNull() ?: -1L)
                .putLong("pos", player.currentPosition.coerceAtLeast(0))
        }
        editor.apply()
    }

    /** Loads the last queue + position (paused) when the app starts with an empty player. */
    private fun restoreIfNeeded() {
        if (restored) return
        restored = true
        if (player.mediaItemCount > 0) return
        val p = app.getSharedPreferences("resume", 0)
        val ids = p.getString("queue", "")?.split(",")?.mapNotNull { it.toLongOrNull() } ?: return
        val list = ids.mapNotNull { byId[it] }
        if (list.isEmpty()) return
        val curId = p.getLong("current", -1L)
        val idx = list.indexOfFirst { it.id == curId }.coerceAtLeast(0)
        player.setMediaItems(list.map { toItem(it) }, idx, p.getLong("pos", 0L))
        player.prepare()
    }

    // ---- Library filters ----
    private fun isRecording(path: String): Boolean {
        val p = path.lowercase()
        return listOf("/recordings/", "/recording/", "/recorder", "voice recorder", "voicerecorder", "sound recorder",
            "soundrecorder", "call recording", "callrecord", "/record/").any { p.contains(it) }
    }

    private fun isChatAudio(path: String): Boolean {
        val p = path.lowercase()
        return p.endsWith(".opus") || listOf("whatsapp", "telegram", "messenger", "viber", "voice notes", "voice note", "/ptt/")
            .any { p.contains(it) }
    }

    fun setMinDuration(sec: Int) { prefs.edit().putInt("min_sec", sec).apply(); minDurationSec.value = sec; scan() }
    fun setHideRecordings(b: Boolean) { prefs.edit().putBoolean("hide_rec", b).apply(); hideRecordings.value = b; scan() }
    fun setHideChatAudio(b: Boolean) { prefs.edit().putBoolean("hide_chat", b).apply(); hideChatAudio.value = b; scan() }

    // ---- Hologram photo ----
    val holoVersion = MutableStateFlow(0)
    val holoStatus = MutableStateFlow("")
    val holoName = MutableStateFlow(prefs.getString("holo_name", "Md. Rezwanul Islam") ?: "")

    fun holoFile(): File = File(app.filesDir, "holo_custom.jpg")

    fun setHoloName(n: String) {
        prefs.edit().putString("holo_name", n.trim()).apply()
        holoName.value = n.trim()
    }

    /** auto = find the person and build the hologram design; otherwise use the picked image as is. */
    fun setHoloFromPhoto(uri: Uri, auto: Boolean) {
        viewModelScope.launch {
            holoStatus.value = if (auto) "Creating hologram…" else "Saving…"
            val src = HoloMaker.loadBitmap(app, uri, 1024)
            if (src == null) { holoStatus.value = "Could not open this image"; return@launch }
            val out = if (auto) HoloMaker.make(src, holoName.value.ifBlank { "MY MuSiC 3D" }) else HoloMaker.squareFit(src)
            if (out == null) { holoStatus.value = "No person found — try a clearer portrait photo"; return@launch }
            withContext(Dispatchers.IO) { holoFile().outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 92, it) } }
            holoVersion.value = holoVersion.value + 1
            holoStatus.value = "Hologram updated ✓"
        }
    }

    fun resetHolo() {
        holoFile().delete()
        holoVersion.value = holoVersion.value + 1
        holoStatus.value = "Default photo restored"
    }

    // ---- Library management ----
    fun hideSong(s: Song) {
        val set = HashSet(metaPrefs.getStringSet("hidden", emptySet()) ?: emptySet())
        set.add(s.id.toString())
        metaPrefs.edit().putStringSet("hidden", set).apply()
        hiddenCount.value = set.size
        songs.value = songs.value.filter { it.id != s.id }
    }

    fun unhideAll() {
        metaPrefs.edit().remove("hidden").apply()
        hiddenCount.value = 0
        scan()
    }

    /** Display-only rename (the audio file itself is not modified). */
    fun editTags(s: Song, title: String, artist: String) {
        val t = title.trim().ifBlank { s.title }
        val a = artist.trim().ifBlank { s.artist }
        metaPrefs.edit().putString("tag_${s.id}", t + "\u0001" + a).apply()
        scan()
    }

    fun attachLrc(uri: Uri) {
        val s = current.value ?: return
        viewModelScope.launch { lyrics.value = withContext(Dispatchers.IO) { Lyrics.attach(app, s, uri) } }
    }

    private fun pushWidget() {
        val c = current.value
        MusicWidget.save(app, c?.title ?: "MY MuSiC 3D", c?.artist ?: "Tap to open", player.isPlaying)
    }

    // ---- Backup / restore ----
    fun exportBackup(uri: Uri, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    val root = JSONObject()
                    val pls = JSONArray()
                    dao.playlistsOnce().forEach { pls.put(JSONObject().put("id", it.id).put("name", it.name)) }
                    root.put("playlists", pls)
                    val links = JSONArray()
                    dao.playlistSongsOnce().forEach { links.put(JSONObject().put("p", it.playlistId).put("s", it.songId).put("t", it.addedAt)) }
                    root.put("links", links)
                    val favs = JSONArray()
                    dao.favoritesOnce().forEach { favs.put(it) }
                    root.put("favorites", favs)
                    val hid = JSONArray()
                    hiddenIds().forEach { hid.put(it) }
                    root.put("hidden", hid)
                    val tags = JSONObject()
                    metaPrefs.all.forEach { (k, v) -> if (k.startsWith("tag_") && v is String) tags.put(k, v) }
                    root.put("tags", tags)
                    val lrc = JSONObject()
                    app.getSharedPreferences("lrc", 0).all.forEach { (k, v) -> if (v is String) lrc.put(k, v) }
                    root.put("lrc", lrc)
                    val fx = JSONObject()
                    app.getSharedPreferences("fx", 0).all.forEach { (k, v) -> if (v != null) fx.put(k, v) }
                    root.put("fx", fx)
                    app.contentResolver.openOutputStream(uri)?.use { it.write(root.toString(2).toByteArray()) } != null
                } catch (_: Exception) {
                    false
                }
            }
            onDone(ok)
        }
    }

    fun importBackup(uri: Uri, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    val text = app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: return@withContext false
                    val root = JSONObject(text)
                    root.optJSONArray("playlists")?.let { a ->
                        for (i in 0 until a.length()) { val o = a.getJSONObject(i); dao.upsertPlaylist(PlaylistEntity(o.getLong("id"), o.getString("name"))) }
                    }
                    root.optJSONArray("links")?.let { a ->
                        for (i in 0 until a.length()) { val o = a.getJSONObject(i); dao.addToPlaylist(PlaylistSongEntity(o.getLong("p"), o.getLong("s"), o.getLong("t"))) }
                    }
                    root.optJSONArray("favorites")?.let { a ->
                        for (i in 0 until a.length()) dao.addFavorite(FavoriteEntity(a.getLong(i)))
                    }
                    val me = metaPrefs.edit()
                    root.optJSONArray("hidden")?.let { a ->
                        val set = HashSet<String>()
                        for (i in 0 until a.length()) set.add(a.getLong(i).toString())
                        me.putStringSet("hidden", set)
                    }
                    root.optJSONObject("tags")?.let { o -> o.keys().forEach { k -> me.putString(k, o.getString(k)) } }
                    me.apply()
                    val le = app.getSharedPreferences("lrc", 0).edit()
                    root.optJSONObject("lrc")?.let { o -> o.keys().forEach { k -> le.putString(k, o.getString(k)) } }
                    le.apply()
                    root.optJSONObject("fx")?.let { o ->
                        val fe = app.getSharedPreferences("fx", 0).edit()
                        // Old sound profiles are migrated to clean playback on reload.
                        if (!o.has("sound_profile_revision")) fe.remove("sound_profile_revision")
                        if (!o.has("boom")) fe.remove("boom")
                        if (!o.has("spatial")) fe.remove("spatial")
                        o.keys().forEach { k ->
                            when (val v = o.get(k)) {
                                is Boolean -> fe.putBoolean(k, v)
                                is Int -> fe.putInt(k, v)
                                is String -> fe.putString(k, v)
                            }
                        }
                        fe.apply()
                    }
                    true
                } catch (_: Exception) {
                    false
                }
            }
            if (ok) {
                hiddenCount.value = hiddenIds().size
                AudioFx.reload(app)
                scan()
            }
            onDone(ok)
        }
    }

    fun setTheme(i: Int) { themeIndex.value = i; prefs.edit().putInt("theme", i).apply() }

    override fun onCleared() {
        controllerFuture?.let { MediaController.releaseFuture(it) }
        super.onCleared()
    }
}
