package com.mymusic3d.audio

import kotlin.math.ln
import kotlin.math.max

/** Hardware-independent target curve, sampled at the actual device EQ band centers. */
object SoundProfile {
    private val boomCurve = listOf(12f, 12f, 9f, 4f, 0f, -1f, 0f, 0f, 0f, 0f)

    private fun interpolate(hz: Float, values: List<Float>): Float {
        val pos = (ln(hz.coerceAtLeast(1f) / 31.25f) / ln(2f)).coerceIn(0f, 9f)
        val lo = pos.toInt().coerceAtMost(8)
        val fraction = pos - lo
        return values[lo] * (1f - fraction) + values[lo + 1] * fraction
    }

    fun requestedDb(hz: Float, bands: List<Float>, strength: Int): Float =
        interpolate(hz, bands) + interpolate(hz, boomCurve) * strength.coerceIn(0, 1000) / 1000f

    /** Conservative relative EQ gain. Native BassBoost and output stages remain device-dependent. */
    fun withHeadroom(requested: FloatArray, strength: Int): FloatArray {
        val peak = max(0f, requested.maxOrNull() ?: 0f)
        val reserve = 3f * strength.coerceIn(0, 1000) / 1000f
        return FloatArray(requested.size) { requested[it] - peak - reserve }
    }
}
