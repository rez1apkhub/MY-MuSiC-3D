package com.mymusic3d.playback

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import com.mymusic3d.audio.AudioFx
import com.mymusic3d.audio.OutputRoute
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultRenderersFactory
import android.os.Build

/** Single ExoPlayer shared by the UI and the MediaSession service. */
object AppPlayer {
    @Volatile private var player: ExoPlayer? = null

    fun get(ctx: Context): ExoPlayer = player ?: synchronized(this) {
        player ?: build(ctx.applicationContext).also { player = it }
    }

    // Higher precision PCM where the device/decoder supports it. Older devices
    // retain the standard output for compatibility.
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun build(c: Context): ExoPlayer {
        AudioFx.init(c)
        val p = ExoPlayer.Builder(
            c, DefaultRenderersFactory(c).setEnableAudioFloatOutput(Build.VERSION.SDK_INT >= 29)
        )
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            true // audio focus management
        )
        .setHandleAudioBecomingNoisy(true) // pause when headphones unplug
        .setWakeMode(C.WAKE_MODE_LOCAL)
        .build()
        // Apply the requested defaults once for fresh installs/upgrades, then retain user choices.
        val resume = c.getSharedPreferences("resume", 0)
        if (!resume.getBoolean("v23_mode_defaults_applied", false)) {
            resume.edit().putInt("repeat", Player.REPEAT_MODE_ALL).putBoolean("shuffle", false)
                .putBoolean("v23_mode_defaults_applied", true).apply()
        }
        p.repeatMode = when (val saved = resume.getInt("repeat", Player.REPEAT_MODE_ALL)) {
            Player.REPEAT_MODE_OFF, Player.REPEAT_MODE_ALL, Player.REPEAT_MODE_ONE -> saved
            else -> Player.REPEAT_MODE_ALL
        }
        p.shuffleModeEnabled = resume.getBoolean("shuffle", false)
        // The audio engine belongs to the shared player, not an Activity instance.
        p.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                AudioFx.attach(audioSessionId)
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) { OutputRoute.refresh(); AudioFx.attach(p.audioSessionId) }
            }
        })
        AudioFx.attach(p.audioSessionId)
        return p
    }
}
