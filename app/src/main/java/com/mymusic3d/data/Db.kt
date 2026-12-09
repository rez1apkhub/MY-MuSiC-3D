package com.mymusic3d.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity data class PlaylistEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String)
@Entity(primaryKeys = ["playlistId", "songId"]) data class PlaylistSongEntity(val playlistId: Long, val songId: Long, val addedAt: Long)
@Entity data class FavoriteEntity(@PrimaryKey val songId: Long)
@Entity data class RecentEntity(@PrimaryKey val songId: Long, val playedAt: Long)

@Dao
interface MusicDao {
    @Query("SELECT * FROM PlaylistEntity ORDER BY name COLLATE NOCASE") fun playlists(): Flow<List<PlaylistEntity>>
    @Insert suspend fun insertPlaylist(p: PlaylistEntity): Long
    @Query("DELETE FROM PlaylistEntity WHERE id = :id") suspend fun deletePlaylist(id: Long)
    @Query("DELETE FROM PlaylistSongEntity WHERE playlistId = :id") suspend fun clearPlaylist(id: Long)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun addToPlaylist(e: PlaylistSongEntity)
    @Query("DELETE FROM PlaylistSongEntity WHERE playlistId = :pid AND songId = :sid") suspend fun removeFromPlaylist(pid: Long, sid: Long)
    @Query("SELECT * FROM PlaylistSongEntity ORDER BY addedAt") fun allPlaylistSongs(): Flow<List<PlaylistSongEntity>>

    @Query("SELECT songId FROM FavoriteEntity") fun favorites(): Flow<List<Long>>
    @Query("SELECT * FROM PlaylistEntity") suspend fun playlistsOnce(): List<PlaylistEntity>
    @Query("SELECT * FROM PlaylistSongEntity") suspend fun playlistSongsOnce(): List<PlaylistSongEntity>
    @Query("SELECT songId FROM FavoriteEntity") suspend fun favoritesOnce(): List<Long>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertPlaylist(p: PlaylistEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun addFavorite(f: FavoriteEntity)
    @Query("DELETE FROM FavoriteEntity WHERE songId = :id") suspend fun removeFavorite(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun addRecent(r: RecentEntity)
    @Query("SELECT songId FROM RecentEntity ORDER BY playedAt DESC LIMIT 50") fun recents(): Flow<List<Long>>
}

@Database(
    entities = [PlaylistEntity::class, PlaylistSongEntity::class, FavoriteEntity::class, RecentEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): MusicDao

    companion object {
        @Volatile private var inst: AppDatabase? = null
        fun get(ctx: Context): AppDatabase = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(ctx.applicationContext, AppDatabase::class.java, "mymusic3d.db")
                .build().also { inst = it }
        }
    }
}
