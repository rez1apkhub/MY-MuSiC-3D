package com.mymusic3d.data

import android.content.Context
import android.provider.MediaStore
import android.provider.MediaStore.Audio.Media as M
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object MusicRepository {
    suspend fun scan(ctx: Context, minDurationMs: Long = 30000L): List<Song> = withContext(Dispatchers.IO) {
        val out = ArrayList<Song>()
        val proj = arrayOf(M._ID, M.TITLE, M.ARTIST, M.ALBUM, M.ALBUM_ID, M.DURATION, M.DATA, M.DATE_ADDED)
        val sel = "${M.IS_MUSIC} != 0 AND ${M.DURATION} > $minDurationMs"
        try {
            ctx.contentResolver.query(M.EXTERNAL_CONTENT_URI, proj, sel, null, "${M.TITLE} COLLATE NOCASE ASC")?.use { c ->
                val iId = c.getColumnIndexOrThrow(M._ID)
                val iTitle = c.getColumnIndexOrThrow(M.TITLE)
                val iArtist = c.getColumnIndexOrThrow(M.ARTIST)
                val iAlbum = c.getColumnIndexOrThrow(M.ALBUM)
                val iAlbumId = c.getColumnIndexOrThrow(M.ALBUM_ID)
                val iDur = c.getColumnIndexOrThrow(M.DURATION)
                val iData = c.getColumnIndexOrThrow(M.DATA)
                val iAdded = c.getColumnIndexOrThrow(M.DATE_ADDED)
                while (c.moveToNext()) {
                    val artist = c.getString(iArtist)?.takeIf { it != "<unknown>" } ?: "Unknown artist"
                    val album = c.getString(iAlbum)?.takeIf { it != "<unknown>" } ?: "Unknown album"
                    out.add(
                        Song(
                            id = c.getLong(iId),
                            title = c.getString(iTitle) ?: "Unknown",
                            artist = artist,
                            album = album,
                            albumId = c.getLong(iAlbumId),
                            duration = c.getLong(iDur),
                            path = c.getString(iData) ?: "",
                            dateAdded = c.getLong(iAdded)
                        )
                    )
                }
            }
        } catch (_: Exception) {
        }
        out
    }
}
