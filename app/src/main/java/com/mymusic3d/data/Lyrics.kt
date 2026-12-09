package com.mymusic3d.data

import android.content.Context
import android.net.Uri
import java.io.File

/** Synced lyrics: a .lrc picked by the user (per song) or a .lrc next to the song file. */
object Lyrics {
    private val stamp = Regex("\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?]")

    fun parse(lines: List<String>): List<LyricLine> {
        val out = ArrayList<LyricLine>()
        lines.forEach { line ->
            val matches = stamp.findAll(line).toList()
            if (matches.isNotEmpty()) {
                val text = line.substring(matches.last().range.last + 1).trim()
                matches.forEach { m ->
                    val min = m.groupValues[1].toLong()
                    val sec = m.groupValues[2].toLong()
                    val fr = m.groupValues[3]
                    val ms = when (fr.length) {
                        0 -> 0L
                        1 -> fr.toLong() * 100
                        2 -> fr.toLong() * 10
                        else -> fr.toLong()
                    }
                    out.add(LyricLine(min * 60000 + sec * 1000 + ms, text))
                }
            }
        }
        return out.sortedBy { it.timeMs }
    }

    private fun readUri(ctx: Context, uri: Uri): List<LyricLine> =
        try {
            val t = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            if (t == null) emptyList() else parse(t.lines())
        } catch (_: Exception) {
            emptyList()
        }

    fun load(ctx: Context, song: Song): List<LyricLine> {
        try {
            val saved = ctx.getSharedPreferences("lrc", Context.MODE_PRIVATE).getString(song.id.toString(), null)
            if (saved != null) {
                val l = readUri(ctx, Uri.parse(saved))
                if (l.isNotEmpty()) return l
            }
            if (song.path.isBlank()) return emptyList()
            val f = File(song.path.substringBeforeLast('.') + ".lrc")
            if (!f.exists()) return emptyList()
            return parse(f.readLines())
        } catch (_: Exception) {
            return emptyList()
        }
    }

    /** Remember the picked file for this song and return its lines. */
    fun attach(ctx: Context, song: Song, uri: Uri): List<LyricLine> {
        ctx.getSharedPreferences("lrc", Context.MODE_PRIVATE).edit().putString(song.id.toString(), uri.toString()).apply()
        return readUri(ctx, uri)
    }
}
