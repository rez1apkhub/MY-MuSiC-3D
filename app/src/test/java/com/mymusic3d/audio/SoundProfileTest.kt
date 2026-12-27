package com.mymusic3d.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundProfileTest {
    private val flat = List(10) { 0f }

    @Test fun flatProfileHasNoChanges() {
        val requested = floatArrayOf(31.25f, 125f, 1000f, 16000f).map {
            SoundProfile.requestedDb(it, flat, 0)
        }.toFloatArray()
        SoundProfile.withHeadroom(requested, 0).forEach {
            assertEquals(0f, it, 0.001f)
        }
    }

    @Test fun boomIncreasesRelativeBassAndScalesWithStrength() {
        val maximum = SoundProfile.requestedDb(62.5f, flat, 1000)
        val medium = SoundProfile.requestedDb(62.5f, flat, 650)
        val high = SoundProfile.requestedDb(4000f, flat, 1000)
        assertEquals(12f, maximum, 0.001f)
        assertEquals(7.8f, medium, 0.001f)
        assertTrue(maximum - high >= 11f)
    }

    @Test fun headroomPreservesRelativeShapeWithoutPositiveEqGains() {
        val requested = floatArrayOf(12f, 9f, 0f, -1f, 0f)
        val gains = SoundProfile.withHeadroom(requested, 1000)
        assertTrue(gains.all { it <= -3f })
        assertEquals(requested[0] - requested[3], gains[0] - gains[3], 0.001f)
        assertEquals(-3f, gains.maxOrNull()!!, 0.001f)
    }

    @Test fun arbitraryHardwareBandsAndIntensityBoundsAreFinite() {
        for (hz in listOf(0f, 60f, 230f, 910f, 3600f, 14000f, 96000f)) {
            assertTrue(SoundProfile.requestedDb(hz, flat, 1000).isFinite())
            assertEquals(SoundProfile.requestedDb(hz, flat, 1000), SoundProfile.requestedDb(hz, flat, 5000), 0.001f)
            assertEquals(SoundProfile.requestedDb(hz, flat, 0), SoundProfile.requestedDb(hz, flat, -1000), 0.001f)
        }
    }
}
