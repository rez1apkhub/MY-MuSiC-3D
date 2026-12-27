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
        assertTrue(maximum - high >= 11.9f)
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
        assertEquals(650, SoundProfile.nativeBassStrength(1000).toInt())
        assertEquals(650, SoundProfile.nativeBassStrength(4000).toInt())
        assertEquals(375, SoundProfile.nativeSpatialStrength(500).toInt())
        assertEquals(750, SoundProfile.nativeSpatialStrength(1000).toInt())
    }

    @Test fun combinedCustomEqAndBoomIsBoundedBeforeHeadroom() {
        val maximum = SoundProfile.requestedDb(62.5f, List(10) { 12f }, 1000)
        assertEquals(12f, maximum, 0.001f)
        val levels = SoundProfile.withHeadroom(floatArrayOf(maximum, 4f, -8f), 1000)
        assertTrue(levels.all { it <= 0f })
    }

    @Test fun genreProfilesRemainDistinctOnCommonFiveBandEq() {
        val hz = listOf(60f, 230f, 910f, 3600f, 14000f)
        val rendered = SoundProfile.presets.values.map { curve ->
            SoundProfile.withHeadroom(hz.map { SoundProfile.requestedDb(it, curve, 0) }.toFloatArray(), 0)
                .map { kotlin.math.round(it * 10f) / 10f }
        }
        assertEquals(SoundProfile.presets.size, rendered.toSet().size)
        assertTrue(SoundProfile.presets.values.all { it.size == 10 })
        val hipHop = SoundProfile.presets.getValue("Hip-Hop")
        val vocal = SoundProfile.presets.getValue("Vocal")
        assertTrue(SoundProfile.requestedDb(60f, hipHop, 0) - SoundProfile.requestedDb(60f, vocal, 0) > 8f)
        assertTrue(SoundProfile.requestedDb(1000f, vocal, 0) > SoundProfile.requestedDb(1000f, hipHop, 0))
    }

    @Test fun narrowDeviceRangeKeepsRelativeShapeAndHeadroom() {
        val gains = SoundProfile.withHeadroom(floatArrayOf(12f, 5f, -3f, -12f), 1000,
            minimumDb = -8f, spatialStrength = 1000)
        assertTrue(gains.all { it in -8.001f..-2.499f })
        assertTrue(gains.toList().zipWithNext().all { (a, b) -> a > b })
    }
}
