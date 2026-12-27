package com.mymusic3d.audio

import kotlin.math.ln
import kotlin.math.max

/** Hardware-independent target curve, sampled at the actual device EQ band centers. */
object SoundProfile {
    private val boomCurve = listOf(8f, 8f, 5f, 2f, 0f, 0f, 0f, 0f, 0f, 0f)

    private fun interpolate(hz: Float, values: List<Float>): Float {
        val pos = (ln(hz.coerceAtLeast(1f) / 31.25f) / ln(2f)).coerceIn(0f, 9f)
        val lo = pos.toInt().coerceAtMost(8)
        val fraction = pos - lo
        return values[lo] * (1f - fraction) + values[lo + 1] * fraction
    }

    fun requestedDb(hz: Float, bands: List<Float>, strength: Int): Float =
        (interpolate(hz, bands) + interpolate(hz, boomCurve) * strength.coerceIn(0, 1000) / 1000f)
            .coerceIn(-12f, 12f)

    /** Moderate platform effect ceilings. Keep fixed-strength effects off. */
    fun nativeBassStrength(requested: Int): Short = (requested.coerceIn(0, 1000) * 450 / 1000).toShort()
    fun nativeSpatialStrength(requested: Int): Short = (requested.coerceIn(0, 1000) * 600 / 1000).toShort()
    fun useNativeBass(boomRequested: Boolean, equalizerActive: Boolean, adjustable: Boolean): Boolean =
        boomRequested && !equalizerActive && adjustable

    /** Conservative relative EQ gain. Native BassBoost and output stages remain device-dependent. */
    fun withHeadroom(requested: FloatArray, strength: Int): FloatArray {
        val peak = max(0f, requested.maxOrNull() ?: 0f)
        val reserve = 1.5f * strength.coerceIn(0, 1000) / 1000f
        return FloatArray(requested.size) { requested[it] - peak - reserve }
    }
}
