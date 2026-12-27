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
        assertEquals(8f, maximum, 0.001f)
        assertEquals(5.2f, medium, 0.001f)
        assertTrue(maximum - high >= 7.9f)
    }

    @Test fun headroomPreservesRelativeShapeWithoutPositiveEqGains() {
        val requested = floatArrayOf(12f, 9f, 0f, -1f, 0f)
        val gains = SoundProfile.withHeadroom(requested, 1000)
        assertTrue(gains.all { it <= -1.5f })
        assertEquals(requested[0] - requested[3], gains[0] - gains[3], 0.001f)
        assertEquals(-1.5f, gains.maxOrNull()!!, 0.001f)
    }

    @Test fun arbitraryHardwareBandsAndIntensityBoundsAreFinite() {
        for (hz in listOf(0f, 60f, 230f, 910f, 3600f, 14000f, 96000f)) {
            assertTrue(SoundProfile.requestedDb(hz, flat, 1000).isFinite())
            assertEquals(SoundProfile.requestedDb(hz, flat, 1000), SoundProfile.requestedDb(hz, flat, 5000), 0.001f)
            assertEquals(SoundProfile.requestedDb(hz, flat, 0), SoundProfile.requestedDb(hz, flat, -1000), 0.001f)
        }
    }
    @Test fun adjustableNativeFallbackDoesNotStackWithEq() {
        assertTrue(SoundProfile.useNativeBass(true, false, true))
        assertTrue(!SoundProfile.useNativeBass(true, true, true))
        assertTrue(!SoundProfile.useNativeBass(true, false, false))
        assertTrue(!SoundProfile.useNativeBass(false, false, true))
    }

    @Test fun nativeEffectsStayWithinModerateStrengthBounds() {
        assertEquals(0, SoundProfile.nativeBassStrength(-100).toInt())
        assertEquals(450, SoundProfile.nativeBassStrength(1000).toInt())
        assertEquals(450, SoundProfile.nativeBassStrength(4000).toInt())
        assertEquals(300, SoundProfile.nativeSpatialStrength(500).toInt())
        assertEquals(600, SoundProfile.nativeSpatialStrength(1000).toInt())
    }

    @Test fun combinedCustomEqAndBoomIsBoundedBeforeHeadroom() {
        val maximum = SoundProfile.requestedDb(62.5f, List(10) { 12f }, 1000)
        assertEquals(12f, maximum, 0.001f)
        val levels = SoundProfile.withHeadroom(floatArrayOf(maximum, 4f, -8f), 1000)
        assertTrue(levels.all { it <= 0f })
    }
}
