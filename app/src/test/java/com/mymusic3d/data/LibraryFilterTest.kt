package com.mymusic3d.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryFilterTest {
    private val tracks = listOf(
        Song(1L, "Sun", "Zed", "Sky", 1L, 119_000L, "/Music/Pop/sun.MP3", 30L),
        Song(2L, "Rain", "Ada", "Sky", 1L, 120_000L, "/Music/FLAC/rain.flac", 20L),
        Song(3L, "Cloud", "Ada", "Sea", 2L, 300_000L, "/Music/FLAC/cloud.FLAC", 10L),
        Song(4L, "Wind", "Zed", "Sea", 2L, 300_001L, "/Music/wind.m4a", 40L),
        Song(5L, "Unknown", "Unknown", "Other", 3L, 0L, "", 50L)
    )

    @Test fun combinesQueryFormatLengthFavoritesAndSort() {
        val f = LibraryFilter(FileFilter.FLAC, DurationFilter.MEDIUM, true, LibraryOrder.TITLE)
        assertEquals(listOf(3L, 2L), f.apply(tracks, "ada", setOf(2L, 3L, 4L)).map { it.id })
        assertEquals(listOf(2L), f.apply(tracks, "sky", setOf(2L, 3L)).map { it.id })
        assertEquals(emptyList<Song>(), f.apply(tracks, "zed", setOf(2L, 3L)))
        assertEquals(4, f.activeCount)
    }

    @Test fun durationBoundariesAndUnknownAreUnambiguous() {
        assertTrue(DurationFilter.SHORT.matches(119_999L))
        assertFalse(DurationFilter.SHORT.matches(120_000L))
        assertTrue(DurationFilter.MEDIUM.matches(120_000L))
        assertTrue(DurationFilter.MEDIUM.matches(300_000L))
        assertTrue(DurationFilter.LONG.matches(300_001L))
        assertFalse(DurationFilter.LONG.matches(300_000L))
        assertFalse(DurationFilter.SHORT.matches(0L))
    }

    @Test fun fileExtensionIsCaseInsensitiveAndMissingExtensionIsOther() {
        assertTrue(FileFilter.FLAC.matches("/Music/test.FLAC"))
        assertTrue(FileFilter.M4A_AAC.matches("/Music/test.m4a"))
        assertTrue(FileFilter.OTHER.matches("/Music.dir/test"))
        assertTrue(FileFilter.OTHER.matches(""))
        assertFalse(FileFilter.MP3.matches("/Music/test.mp3.wav"))
    }

    @Test fun defaultOrderPreservesPlaylistAndRecentOrder() {
        val reversed = tracks.reversed()
        assertEquals(reversed, LibraryFilter().apply(reversed, "", emptySet()))
        assertEquals(listOf(5L, 4L, 1L, 2L, 3L), LibraryFilter(order = LibraryOrder.NEWEST)
            .apply(tracks, "", emptySet()).map { it.id })
        assertEquals(listOf(2L, 3L), LibraryFilter().apply(tracks, "flac", emptySet()).map { it.id })
    }
}
