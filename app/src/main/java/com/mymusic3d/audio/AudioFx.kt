package com.mymusic3d.audio

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioFormat
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import android.media.audiofx.Visualizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.math.roundToInt

/** 10-band equalizer UI mapped onto the device's hardware EQ, plus optional bass/virtualizer and a read-only FFT visualizer. */
object AudioFx {
    val freqLabels = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")

    val builtinPresets = SoundProfile.presets
    val presetDescriptions = mapOf(
        "Flat" to "Neutral EQ",
        "Comfort" to "Soft treble and balanced lows",
        "Bass Boost" to "Deep low end, restrained mids",
        "Hip-Hop" to "Sub-bass and kick, clear lead vocals",
        "Electronic" to "Deep lows, crisp top, spacious synths",
        "Rock" to "Kick, guitars and snare presence",
        "Pop" to "Clear vocals and balanced beat",
        "Vocal" to "Forward voices, lighter lows and highs",
        "Acoustic" to "Warm strings and natural detail",
        "Jazz" to "Warm instruments, rounded cymbals",
        "Classical" to "Gentle shaping and airy detail",
        "Bangla Folk" to "Warm vocals and acoustic instruments",
        "Treble Boost" to "Brighter upper frequencies"
    )

    val bands = MutableStateFlow(List(10) { 0f })
    val enabled = MutableStateFlow(false)
    // Separate switches preserve the last intensity when turned off or bypassed.
    val boom = MutableStateFlow(false)
    val spatial = MutableStateFlow(false)
    val bass = MutableStateFlow(350)
    val virtualizer = MutableStateFlow(300)
    data class FxStatus(
        val ready: Boolean = false,
        val equalizerAvailable: Boolean = false,
        val equalizerActive: Boolean = false,
        val bassAvailable: Boolean = false,
        val spatialAvailable: Boolean = false,
        val bassActive: Boolean = false,
        val spatialActive: Boolean = false,
        val bassAdjustable: Boolean = false,
        val spatialAdjustable: Boolean = false,
        val binauralActive: Boolean = false
    )
    val status = MutableStateFlow(FxStatus())
    val selectedPreset = MutableStateFlow("Flat")
    val customPresets = MutableStateFlow<Map<String, List<Float>>>(emptyMap())
    val spectrum = MutableStateFlow(FloatArray(32))

    private var prefs: SharedPreferences? = null
    private var eq: Equalizer? = null
    private var bb: BassBoost? = null
    private var virt: Virtualizer? = null
    private var viz: Visualizer? = null
    private var session = 0
    private var binauralActive = false
    private val smooth = FloatArray(32)

    fun init(ctx: Context) {
        if (prefs != null) return
        val p = ctx.applicationContext.getSharedPreferences("fx", Context.MODE_PRIVATE)
        prefs = p
        bands.value = p.getString("bands", null)?.split(",")?.mapNotNull { it.toFloatOrNull()?.takeIf { n -> n.isFinite() }?.coerceIn(-12f, 12f) }
            ?.takeIf { it.size == 10 } ?: List(10) { 0f }
        enabled.value = p.getBoolean("enabled", false)
        val oldBass = p.getInt("bass", 0).coerceIn(0, 1000)
        val oldVirt = p.getInt("virt", 0).coerceIn(0, 1000)
        boom.value = p.getBoolean("boom", oldBass > 0)
        spatial.value = p.getBoolean("spatial", oldVirt > 0)
        bass.value = if (p.contains("boom")) oldBass else oldBass.takeIf { it > 0 } ?: 350
        virtualizer.value = if (p.contains("spatial")) oldVirt else oldVirt.takeIf { it > 0 } ?: 300
        selectedPreset.value = p.getString("preset", "Flat") ?: "Flat"
        p.getString("custom", "")?.split(";")?.forEach { entry ->
            val parts = entry.split(":")
            if (parts.size == 2) {
                val v = parts[1].split(",").mapNotNull { it.toFloatOrNull()?.takeIf { n -> n.isFinite() }?.coerceIn(-12f, 12f) }
                if (v.size == 10) customPresets.value = customPresets.value + (parts[0] to v)
            }
        }
        // One-time clean-playback migration, including restores of old backups.
        // Keep a previously active custom curve as a named preset before flattening.
        if (p.getInt("sound_profile_revision", 0) < 2) {
            if (bands.value.any { it != 0f }) {
                var name = "Previous EQ"
                var suffix = 2
                while (name in customPresets.value) { name = "Previous EQ ${suffix++}" }
                customPresets.value = customPresets.value + (name to bands.value.toList())
            }
            bands.value = List(10) { 0f }
            selectedPreset.value = "Flat"
            enabled.value = false
            boom.value = false
            spatial.value = false
            bass.value = 350
            virtualizer.value = 300
            save()
        }
        // Refresh saved built-in profiles without discarding personal/custom bands.
        if (p.getInt("sound_profile_revision", 0) == 2) {
            builtinPresets[selectedPreset.value]?.let { bands.value = it }
            save()
        }
        OutputRoute.start(ctx) { applyAll() }
    }

    fun reload(ctx: Context) {
        prefs = null
        customPresets.value = emptyMap()
        init(ctx)
        applyAll()
    }

    private fun save() {
        prefs?.edit()
            ?.putString("bands", bands.value.joinToString(","))
            ?.putBoolean("enabled", enabled.value)
            ?.putBoolean("boom", boom.value)
            ?.putBoolean("spatial", spatial.value)
            ?.putInt("bass", bass.value)
            ?.putInt("virt", virtualizer.value)
            ?.remove("reverb")
            ?.putInt("sound_profile_revision", 3)
            ?.putString("preset", selectedPreset.value)
            ?.putString("custom", customPresets.value.entries.joinToString(";") { it.key + ":" + it.value.joinToString(",") })
            ?.apply()
    }

    @Synchronized
    fun attach(sessionId: Int) {
        if (sessionId <= 0) { release(); return }
        if (sessionId == session && (eq != null || bb != null || virt != null || viz != null)) { applyAll(); return }
        release()
        session = sessionId
        try { eq = Equalizer(0, sessionId) } catch (_: Throwable) {}
        try { bb = BassBoost(0, sessionId) } catch (_: Throwable) {}
        try { virt = Virtualizer(0, sessionId) } catch (_: Throwable) {}
        applyAll()
        try {
            val v = Visualizer(sessionId)
            viz = v
            v.captureSize = Visualizer.getCaptureSizeRange()[1].coerceAtMost(1024)
            v.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                override fun onWaveFormDataCapture(visualizer: Visualizer?, waveform: ByteArray?, samplingRate: Int) {}
                override fun onFftDataCapture(visualizer: Visualizer?, fft: ByteArray?, samplingRate: Int) {
                    if (fft != null) processFft(fft)
                }
            }, Visualizer.getMaxCaptureRate() / 2, false, true)
            v.enabled = true
            viz = v
        } catch (_: Throwable) {
            try { viz?.release() } catch (_: Throwable) {}
            viz = null // RECORD_AUDIO not granted yet
        }
    }

    private fun processFft(fft: ByteArray) {
        val n = fft.size / 2
        if (n < 3) return
        val out = FloatArray(32)
        for (b in 0 until 32) {
            val start = ((b / 32.0).pow(2.0) * (n - 2)).toInt() + 1
            val end = max(start + 1, (((b + 1) / 32.0).pow(2.0) * (n - 2)).toInt() + 1).coerceAtMost(n - 1)
            var sum = 0f
            var cnt = 0
            for (k in start..end) {
                val re = fft[2 * k].toInt().toFloat()
                val im = fft[2 * k + 1].toInt().toFloat()
                sum += hypot(re, im)
                cnt++
            }
            val mag = if (cnt > 0) sum / cnt / 90f else 0f
            val v = sqrt(mag.coerceIn(0f, 1f))
            smooth[b] = max(v, smooth[b] * 0.82f)
            out[b] = smooth[b]
        }
        spectrum.value = out
    }

    @Synchronized
    fun release() {
        try { viz?.enabled = false } catch (_: Throwable) {}
        try { viz?.release() } catch (_: Throwable) {}
        try { eq?.release() } catch (_: Throwable) {}
        try { bb?.release() } catch (_: Throwable) {}
        try { virt?.release() } catch (_: Throwable) {}
        viz = null; eq = null; bb = null; virt = null; session = 0
        smooth.fill(0f); spectrum.value = FloatArray(32)
        binauralActive = false
        status.value = FxStatus()
    }

    private fun applyAll() {
        // Disable an old native fallback before enabling a controllable EQ.
        // Never deliberately stack two bass processors.
        if (enabled.value && runCatching { eq?.hasControl() == true }.getOrDefault(false)) {
            runCatching { bb?.let { if (it.enabled && it.hasControl()) it.enabled = false } }
        }
        val eqActive = applyEq()
        val eqOccupied = eqActive || runCatching { eq?.enabled == true }.getOrDefault(true)
        // On devices without working EQ, use only a conservative adjustable fallback.
        val bassActive = applyBass(eqOccupied)
        val spatialActive = applyVirt()
        status.value = FxStatus(
            ready = session > 0,
            equalizerAvailable = runCatching { eq?.hasControl() == true }.getOrDefault(false),
            equalizerActive = eqActive,
            bassAvailable = runCatching { bb?.hasControl() == true }.getOrDefault(false),
            spatialAvailable = runCatching { virt?.hasControl() == true }.getOrDefault(false),
            bassActive = enabled.value && boom.value && bass.value > 0 && (eqActive || bassActive),
            spatialActive = spatialActive,
            bassAdjustable = eqActive || runCatching { bb?.strengthSupported == true }.getOrDefault(false),
            spatialAdjustable = runCatching { virt?.strengthSupported == true }.getOrDefault(false),
            binauralActive = binauralActive
        )
    }

    private fun applyEq(): Boolean {
        val e = eq ?: return false
        return try {
            val boost = enabled.value && boom.value && bass.value > 0
            val custom = bands.value.any { it != 0f }
            val nativeOccupied = if (boost) runCatching { bb?.enabled == true }.getOrDefault(true) else false
            if (!enabled.value || (!boost && !custom) || nativeOccupied) {
                e.enabled = false
                return false
            }
            if (!e.hasControl() || e.numberOfBands.toInt() <= 0) return false
            val lo = e.bandLevelRange[0].toInt()
            val hi = e.bandLevelRange[1].toInt()
            if (lo > 0 || hi < 0 || lo > hi) return false
            val requested = FloatArray(e.numberOfBands.toInt()) { i ->
                val f = e.getCenterFreq(i.toShort()) / 1000f
                SoundProfile.requestedDb(f, bands.value, if (boost) bass.value else 0)
            }
            val gains = SoundProfile.withHeadroom(requested, if (boost) bass.value else 0,
                minimumDb = lo / 100f,
                spatialStrength = if (spatial.value && !OutputRoute.state.value.systemSpatial) virtualizer.value else 0)
            for (i in gains.indices) {
                e.setBandLevel(i.toShort(), (gains[i] * 100).roundToInt().coerceIn(lo, hi).toShort())
            }
            e.enabled = true
            e.enabled && e.hasControl()
        } catch (_: Throwable) {
            runCatching { if (e.hasControl()) e.enabled = false }
            false
        }
    }

    private fun applyBass(eqActive: Boolean): Boolean {
        val e = bb ?: return false
        return try {
            val requested = enabled.value && boom.value && bass.value > 0
            val active = SoundProfile.useNativeBass(requested, eqActive, e.strengthSupported)
            if (active) e.setStrength(SoundProfile.nativeBassStrength(bass.value))
            e.enabled = active
            active && e.enabled && e.hasControl()
        } catch (_: Throwable) { false }
    }

    private fun applyVirt(): Boolean {
        binauralActive = false
        val e = virt ?: return false
        return try {
            val route = OutputRoute.state.value
            // Do not stack app virtualizer on top of an available, enabled system spatializer.
            val active = enabled.value && spatial.value && virtualizer.value > 0 &&
                e.strengthSupported && !route.systemSpatial
            if (!active) {
                e.enabled = false
                runCatching { e.forceVirtualizationMode(Virtualizer.VIRTUALIZATION_MODE_AUTO) }
                return false
            }
            e.setStrength(SoundProfile.nativeSpatialStrength(virtualizer.value))
            val useBinaural = route.headphoneRoute &&
                runCatching { e.canVirtualize(AudioFormat.CHANNEL_OUT_STEREO, Virtualizer.VIRTUALIZATION_MODE_BINAURAL) }.getOrDefault(false)
            val forced = if (useBinaural) runCatching { e.forceVirtualizationMode(Virtualizer.VIRTUALIZATION_MODE_BINAURAL) }.getOrDefault(false) else false
            if (!forced) runCatching { e.forceVirtualizationMode(Virtualizer.VIRTUALIZATION_MODE_AUTO) }
            e.enabled = true
            val applied = e.enabled && e.hasControl()
            binauralActive = applied && runCatching { e.virtualizationMode == Virtualizer.VIRTUALIZATION_MODE_BINAURAL }.getOrDefault(false)
            applied
        } catch (_: Throwable) {
            runCatching { if (e.hasControl()) e.enabled = false }
            false
        }
    }

    fun setBand(i: Int, db: Float) {
        if (i !in 0..9 || !db.isFinite()) return
        bands.value = bands.value.toMutableList().also { it[i] = db.coerceIn(-12f, 12f) }
        selectedPreset.value = "Custom"
        enabled.value = true
        applyAll(); save()
    }

    fun applyPreset(name: String) {
        if (name == "Comfort") { setComfort(); return }
        val v = builtinPresets[name] ?: customPresets.value[name] ?: return
        bands.value = v
        selectedPreset.value = name
        enabled.value = true
        applyAll(); save()
    }

    fun saveCustom(name: String) {
        if (name.isBlank()) return
        customPresets.value = customPresets.value + (name.trim().replace(Regex("[:;,]"), " ") to bands.value)
        selectedPreset.value = name.trim().replace(Regex("[:;,]"), " ")
        save()
    }

    fun deleteCustom(name: String) {
        customPresets.value = customPresets.value - name
        save()
    }

    fun setEnabled(on: Boolean) { enabled.value = on; applyAll(); save() }
    fun setBoom(on: Boolean) {
        boom.value = on
        if (on) { enabled.value = true; if (bass.value == 0) bass.value = 350 }
        applyAll(); save()
    }
    fun setSpatial(on: Boolean) {
        spatial.value = on
        if (on) { enabled.value = true; if (virtualizer.value == 0) virtualizer.value = 300 }
        applyAll(); save()
    }
    fun setBass(v: Int) { bass.value = v.coerceIn(0, 1000); applyAll(); save() }
    fun setVirtualizer(v: Int) { virtualizer.value = v.coerceIn(0, 1000); applyAll(); save() }
    fun setComfort() {
        enabled.value = true
        boom.value = false
        spatial.value = false
        bands.value = builtinPresets.getValue("Comfort")
        selectedPreset.value = "Comfort"
        applyAll(); save()
    }
}
