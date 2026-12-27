package com.mymusic3d.audio

import kotlin.math.ln
import kotlin.math.max

/** Hardware-independent target curve, sampled at the actual device EQ band centers. */
object SoundProfile {
    val presets: Map<String, List<Float>> = linkedMapOf(
        "Flat" to List(10) { 0f },
        "Comfort" to listOf(0.8f, 1f, 0.7f, 0.3f, 0f, 0f, -0.4f, -1f, -1.5f, -2f),
        "Bass Boost" to listOf(7f, 7f, 4f, 1f, -1f, -1f, 0f, 0f, 0f, -1f),
        "Hip-Hop" to listOf(8f, 6f, 3f, -1f, -2f, 0f, 1f, 0f, 1f, 0f),
        "Electronic" to listOf(6f, 6f, 4f, -1f, -3f, -2f, 1f, 3f, 3f, 2f),
        "Rock" to listOf(3f, 4f, 2f, 0f, -2f, 1f, 4f, 3f, 1f, 0f),
        "Pop" to listOf(1f, 2f, 1f, 0f, 1f, 3f, 3f, 1f, 1f, 0f),
        "Vocal" to listOf(-4f, -3f, -2f, 0f, 3f, 5f, 4f, 1f, -1f, -2f),
        "Acoustic" to listOf(-2f, -1f, 0f, 3f, 3f, 1f, 2f, 2f, 0f, -1f),
        "Jazz" to listOf(2f, 3f, 2f, 3f, 1f, 0f, -1f, 1f, 2f, 1f),
        "Classical" to listOf(0f, 0f, -1f, -1f, 0f, 0f, 1f, 2f, 2f, 3f),
        "Bangla Folk" to listOf(0f, 1f, 2f, 3f, 4f, 3f, 1f, 0f, -1f, -2f),
        "Treble Boost" to listOf(0f, 0f, 0f, 0f, 0f, 0.5f, 1f, 1.5f, 2f, 2.5f)
    )

    private val boomCurve = listOf(12f, 12f, 7f, 2.5f, 0f, 0f, 0f, 0f, 0f, 0f)

    private fun interpolate(hz: Float, values: List<Float>): Float {
        val pos = (ln(hz.coerceAtLeast(1f) / 31.25f) / ln(2f)).coerceIn(0f, 9f)
        val lo = pos.toInt().coerceAtMost(8)
        val fraction = pos - lo
        return values[lo] * (1f - fraction) + values[lo + 1] * fraction
    }

    fun requestedDb(hz: Float, bands: List<Float>, strength: Int): Float =
        (interpolate(hz, bands) + interpolate(hz, boomCurve) * strength.coerceIn(0, 1000) / 1000f)
            .coerceIn(-12f, 12f)

    /** Stronger optional peaks, still below maximum native strength. Keep fixed-strength effects off. */
    fun nativeBassStrength(requested: Int): Short = (requested.coerceIn(0, 1000) * 650 / 1000).toShort()
    fun nativeSpatialStrength(requested: Int): Short = (requested.coerceIn(0, 1000) * 750 / 1000).toShort()
    fun useNativeBass(boomRequested: Boolean, equalizerActive: Boolean, adjustable: Boolean): Boolean =
        boomRequested && !equalizerActive && adjustable

    /** Conservative relative EQ gain. Native BassBoost and output stages remain device-dependent. */
    fun withHeadroom(requested: FloatArray, strength: Int, minimumDb: Float = -24f, spatialStrength: Int = 0): FloatArray {
        val peak = max(0f, requested.maxOrNull() ?: 0f)
        val desiredReserve = 1.5f * strength.coerceIn(0, 1000) / 1000f +
            1f * spatialStrength.coerceIn(0, 1000) / 1000f
        val available = (-minimumDb).coerceAtLeast(0f)
        val reserve = desiredReserve.coerceAtMost(available)
        val span = peak - (requested.minOrNull() ?: 0f)
        val scale = if (span > 0f) ((available - reserve) / span).coerceIn(0f, 1f) else 1f
        return FloatArray(requested.size) { (requested[it] - peak) * scale - reserve }
    }
}
