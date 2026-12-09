package com.mymusic3d.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.mymusic3d.MainActivity
import com.mymusic3d.R
import com.mymusic3d.playback.AppPlayer

/** Home-screen widget: title, artist, previous / play-pause / next. */
class MusicWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) appWidgetManager.updateAppWidget(id, build(context))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val a = intent.action ?: return
        if (a != ACT_TOGGLE && a != ACT_NEXT && a != ACT_PREV) return
        val p = AppPlayer.get(context)
        if (p.mediaItemCount == 0) return
        when (a) {
            ACT_TOGGLE -> if (p.isPlaying) p.pause() else p.play()
            ACT_NEXT -> p.seekToNextMediaItem()
            else -> p.seekToPrevious()
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("playing", p.playWhenReady).apply()
        refresh(context)
    }

    companion object {
        private const val PREFS = "widget"
        const val ACT_TOGGLE = "com.mymusic3d.widget.TOGGLE"
        const val ACT_NEXT = "com.mymusic3d.widget.NEXT"
        const val ACT_PREV = "com.mymusic3d.widget.PREV"

        fun save(ctx: Context, title: String, artist: String, playing: Boolean) {
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("title", title).putString("artist", artist).putBoolean("playing", playing).apply()
            refresh(ctx)
        }

        fun refresh(ctx: Context) {
            try {
                val mgr = AppWidgetManager.getInstance(ctx)
                val ids = mgr.getAppWidgetIds(ComponentName(ctx, MusicWidget::class.java))
                if (ids.isEmpty()) return
                val rv = build(ctx)
                for (id in ids) mgr.updateAppWidget(id, rv)
            } catch (_: Exception) {
            }
        }

        private fun broadcast(ctx: Context, action: String): PendingIntent =
            PendingIntent.getBroadcast(
                ctx, action.hashCode(), Intent(ctx, MusicWidget::class.java).setAction(action),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

        private fun build(ctx: Context): RemoteViews {
            val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val rv = RemoteViews(ctx.packageName, R.layout.widget_music)
            rv.setTextViewText(R.id.widget_title, p.getString("title", "MY MuSiC 3D"))
            rv.setTextViewText(R.id.widget_artist, p.getString("artist", "Tap to open"))
            rv.setImageViewResource(R.id.widget_play, if (p.getBoolean("playing", false)) R.drawable.ic_w_pause else R.drawable.ic_w_play)
            rv.setOnClickPendingIntent(R.id.widget_play, broadcast(ctx, ACT_TOGGLE))
            rv.setOnClickPendingIntent(R.id.widget_next, broadcast(ctx, ACT_NEXT))
            rv.setOnClickPendingIntent(R.id.widget_prev, broadcast(ctx, ACT_PREV))
            rv.setOnClickPendingIntent(
                R.id.widget_info,
                PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )
            return rv
        }
    }
}
