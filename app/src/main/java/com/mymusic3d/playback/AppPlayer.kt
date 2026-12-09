package com.mymusic3d.playback

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer

/** Single ExoPlayer shared by the UI and the MediaSession service. */
object AppPlayer {
    @Volatile private var player: ExoPlayer? = null

    fun get(ctx: Context): ExoPlayer = player ?: synchronized(this) {
        player ?: build(ctx.applicationContext).also { player = it }
    }

    private fun build(c: Context): ExoPlayer = ExoPlayer.Builder(c)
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
}
