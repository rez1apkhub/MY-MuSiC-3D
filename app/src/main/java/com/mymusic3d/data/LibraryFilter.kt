package com.mymusic3d.data

private val wavExtensions = setOf("wav", "wave")
private val m4aExtensions = setOf("m4a", "aac", "alac")
private val oggExtensions = setOf("ogg", "oga", "opus")
private val knownExtensions = setOf("mp3", "flac") + wavExtensions + m4aExtensions + oggExtensions

enum class FileFilter(val label: String) {
    ALL("All files"), MP3("MP3"), FLAC("FLAC"), WAV("WAV"),
    M4A_AAC("M4A / AAC"), OGG_OPUS("OGG / OPUS"), OTHER("Other / unknown");

    fun matches(path: String): Boolean {
        val ext = path.substringAfterLast('/').substringAfterLast('.', "").lowercase()
        return when (this) {
            ALL -> true
            MP3 -> ext == "mp3"
            FLAC -> ext == "flac"
            WAV -> ext in wavExtensions
            M4A_AAC -> ext in m4aExtensions
            OGG_OPUS -> ext in oggExtensions
            OTHER -> ext !in knownExtensions
        }
    }
}

enum class DurationFilter(val label: String) {
    ANY("Any length"), SHORT("Under 2 min"), MEDIUM("2–5 min"), LONG("Over 5 min");

    fun matches(ms: Long): Boolean = when (this) {
        ANY -> true
        SHORT -> ms in 1L until 120_000L
        MEDIUM -> ms in 120_000L..300_000L
        LONG -> ms > 300_000L
    }
}

enum class LibraryOrder(val label: String) {
    DEFAULT("Original order"), TITLE("Title A–Z"), ARTIST("Artist A–Z"),
    NEWEST("Newest"), OLDEST("Oldest"), SHORTEST("Shortest"), LONGEST("Longest")
}

data class LibraryFilter(
    val file: FileFilter = FileFilter.ALL,
    val duration: DurationFilter = DurationFilter.ANY,
    val favoritesOnly: Boolean = false,
    val order: LibraryOrder = LibraryOrder.DEFAULT
) {
    val activeCount: Int get() = listOf(file != FileFilter.ALL, duration != DurationFilter.ANY, favoritesOnly,
        order != LibraryOrder.DEFAULT).count { it }
    val restrictsTracks: Boolean get() = file != FileFilter.ALL || duration != DurationFilter.ANY || favoritesOnly

    /** File type uses the local file extension, not a guessed decoder codec. Default
     * order preserves the original Recent and Playlist sequences. */
    fun apply(input: List<Song>, query: String, favorites: Set<Long>): List<Song> {
        val q = query.trim()
        val result = input.filter { song ->
            (q.isEmpty() || song.title.contains(q, true) || song.artist.contains(q, true) ||
                song.album.contains(q, true) || song.folder.contains(q, true)) &&
                file.matches(song.path) && duration.matches(song.duration) &&
                (!favoritesOnly || song.id in favorites)
        }
        return when (order) {
            LibraryOrder.DEFAULT -> result
            LibraryOrder.TITLE -> result.sortedBy { it.title.lowercase() }
            LibraryOrder.ARTIST -> result.sortedWith(compareBy<Song> { it.artist.lowercase() }.thenBy { it.title.lowercase() })
            LibraryOrder.NEWEST -> result.sortedByDescending { it.dateAdded }
            LibraryOrder.OLDEST -> result.sortedBy { it.dateAdded }
            LibraryOrder.SHORTEST -> result.sortedBy { it.duration }
            LibraryOrder.LONGEST -> result.sortedByDescending { it.duration }
        }
    }
}
