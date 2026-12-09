package com.mymusic3d.audio

import android.content.Context
import android.content.SharedPreferences
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.PresetReverb
import android.media.audiofx.Virtualizer
import android.media.audiofx.Visualizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/** 10-band equalizer UI mapped onto the device's hardware EQ, plus bass/virtualizer/reverb and FFT visualizer. */
object AudioFx {
    val freqLabels = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")
    val reverbNames = listOf("None", "Small Room", "Medium Room", "Large Room", "Medium Hall", "Large Hall", "Plate")

    val builtinPresets: Map<String, List<Float>> = linkedMapOf(
        "Flat" to List(10) { 0f },
        "Bass Boost" to listOf(6f, 5.5f, 4.5f, 3f, 1.5f, 0f, 0f, 0f, 0f, 0f),
        "Treble Boost" to listOf(0f, 0f, 0f, 0f, 0f, 1.5f, 3f, 4.5f, 5.5f, 6f),
        "Rock" to listOf(5f, 4f, 3f, 1f, -1f, -1f, 1f, 3f, 4f, 5f),
        "Pop" to listOf(-1f, 1f, 3f, 4f, 3f, 0f, -1f, -1f, 1f, 2f),
        "Jazz" to listOf(3f, 2f, 1f, 2f, -2f, -2f, 0f, 1f, 2f, 3f),
        "Classical" to listOf(4f, 3f, 2f, 1f, -1f, -1f, 0f, 2f, 3f, 4f),
        "Vocal" to listOf(-2f, -2f, -1f, 1f, 4f, 4f, 3f, 1f, 0f, -1f),
        "Electronic" to listOf(5f, 4f, 1f, 0f, -2f, 2f, 1f, 3f, 4f, 5f)
    )

    val bands = MutableStateFlow(List(10) { 0f })
    val enabled = MutableStateFlow(true)
    val bass = MutableStateFlow(0)
    val virtualizer = MutableStateFlow(0)
    val reverb = MutableStateFlow(0)
    val selectedPreset = MutableStateFlow("Flat")
    val customPresets = MutableStateFlow<Map<String, List<Float>>>(emptyMap())
    val spectrum = MutableStateFlow(FloatArray(32))

    private var prefs: SharedPreferences? = null
    private var eq: Equalizer? = null
    private var bb: BassBoost? = null
    private var virt: Virtualizer? = null
    private var rev: PresetReverb? = null
    private var viz: Visualizer? = null
    private var session = 0
    private val smooth = FloatArray(32)

    fun init(ctx: Context) {
        if (prefs != null) return
        val p = ctx.applicationContext.getSharedPreferences("fx", Context.MODE_PRIVATE)
        prefs = p
        p.getString("bands", null)?.split(",")?.mapNotNull { it.toFloatOrNull() }?.takeIf { it.size == 10 }?.let { bands.value = it }
        enabled.value = p.getBoolean("enabled", true)
        bass.value = p.getInt("bass", 0)
        virtualizer.value = p.getInt("virt", 0)
        reverb.value = p.getInt("reverb", 0)
        selectedPreset.value = p.getString("preset", "Flat") ?: "Flat"
        p.getString("custom", "")?.split(";")?.forEach { entry ->
            val parts = entry.split(":")
            if (parts.size == 2) {
                val v = parts[1].split(",").mapNotNull { it.toFloatOrNull() }
                if (v.size == 10) customPresets.value = customPresets.value + (parts[0] to v)
            }
        }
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
            ?.putInt("bass", bass.value)
            ?.putInt("virt", virtualizer.value)
            ?.putInt("reverb", reverb.value)
            ?.putString("preset", selectedPreset.value)
            ?.putString("custom", customPresets.value.entries.joinToString(";") { it.key + ":" + it.value.joinToString(",") })
            ?.apply()
    }

    @Synchronized
    fun attach(sessionId: Int) {
        if (sessionId == 0) return
        if (sessionId == session && eq != null) return
        release()
        session = sessionId
        try { eq = Equalizer(0, sessionId) } catch (_: Throwable) {}
        try { bb = BassBoost(0, sessionId) } catch (_: Throwable) {}
        try { virt = Virtualizer(0, sessionId) } catch (_: Throwable) {}
        try { rev = PresetReverb(0, sessionId) } catch (_: Throwable) {}
        applyAll()
        try {
            val v = Visualizer(sessionId)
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
            viz = null // RECORD_AUDIO not granted yet
        }
    }

    private fun processFft(fft: ByteArray) {
        val n = fft.size / 2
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
        try { viz?.enabled = false; viz?.release() } catch (_: Throwable) {}
        try { eq?.release() } catch (_: Throwable) {}
        try { bb?.release() } catch (_: Throwable) {}
        try { virt?.release() } catch (_: Throwable) {}
        try { rev?.release() } catch (_: Throwable) {}
        viz = null; eq = null; bb = null; virt = null; rev = null; session = 0
    }

    private fun applyAll() {
        applyEq(); applyBass(); applyVirt(); applyReverb()
    }

    private fun applyEq() {
        val e = eq ?: return
        try {
            e.enabled = enabled.value
            val lo = e.bandLevelRange[0].toInt()
            val hi = e.bandLevelRange[1].toInt()
            val b = bands.value
            for (i in 0 until e.numberOfBands.toInt()) {
                val f = e.getCenterFreq(i.toShort()) / 1000f
                val pos = (ln(f / 31.25f) / ln(2f)).coerceIn(0f, 9f)
                val i0 = pos.toInt().coerceAtMost(8)
                val frac = pos - i0
                val db = b[i0] * (1 - frac) + b[i0 + 1] * frac
                e.setBandLevel(i.toShort(), (db * 100).toInt().coerceIn(lo, hi).toShort())
            }
        } catch (_: Throwable) {}
    }

    private fun applyBass() {
        try { bb?.let { if (it.strengthSupported) { it.setStrength(bass.value.toShort()); it.enabled = enabled.value && bass.value > 0 } } } catch (_: Throwable) {}
    }

    private fun applyVirt() {
        try { virt?.let { if (it.strengthSupported) { it.setStrength(virtualizer.value.toShort()); it.enabled = enabled.value && virtualizer.value > 0 } } } catch (_: Throwable) {}
    }

    private fun applyReverb() {
        try { rev?.let { it.preset = reverb.value.toShort(); it.enabled = enabled.value && reverb.value != 0 } } catch (_: Throwable) {}
    }

    fun setBand(i: Int, db: Float) {
        bands.value = bands.value.toMutableList().also { it[i] = db }
        selectedPreset.value = "Custom"
        applyEq(); save()
    }

    fun applyPreset(name: String) {
        val v = builtinPresets[name] ?: customPresets.value[name] ?: return
        bands.value = v
        selectedPreset.value = name
        applyEq(); save()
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
    fun setBass(v: Int) { bass.value = v; applyBass(); save() }
    fun setVirtualizer(v: Int) { virtualizer.value = v; applyVirt(); save() }
    fun setReverb(i: Int) { reverb.value = i; applyReverb(); save() }
}
