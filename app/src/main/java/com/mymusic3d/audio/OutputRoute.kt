package com.mymusic3d.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow

/** Reports anticipated media routing (API 33+) or connection information on older Android.
 * The OS negotiates Bluetooth transmission; this is deliberately not a codec/bit-perfect claim. */
object OutputRoute {
    data class Info(
        val label: String = "Output route not reported",
        val headphoneRoute: Boolean = false,
        val bluetooth: Boolean = false,
        val systemSpatial: Boolean = false
    )

    val state = MutableStateFlow(Info())
    private var manager: AudioManager? = null
    private var onChanged: (() -> Unit)? = null
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()
    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) { refresh() }
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) { refresh() }
    }

    fun start(context: Context, changed: () -> Unit) {
        if (manager != null) return
        val audio = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        manager = audio
        onChanged = changed
        runCatching { audio.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper())) }
        refresh()
    }

    fun refresh() {
        val audio = manager ?: return
        val routed = if (Build.VERSION.SDK_INT >= 33) {
            runCatching { audio.getAudioDevicesForAttributes(attributes) }.getOrNull().orEmpty()
        } else emptyList()
        val connected = runCatching { audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList() }.getOrDefault(emptyList())
        val types = (if (routed.isNotEmpty()) routed else connected).map { it.type }
        val bt = types.any { it == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            it == AudioDeviceInfo.TYPE_BLE_HEADSET || it == AudioDeviceInfo.TYPE_BLE_SPEAKER ||
            it == AudioDeviceInfo.TYPE_BLE_BROADCAST || it == AudioDeviceInfo.TYPE_HEARING_AID }
        val headphones = types.any { it == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            it == AudioDeviceInfo.TYPE_WIRED_HEADSET || it == AudioDeviceInfo.TYPE_USB_HEADSET ||
            it == AudioDeviceInfo.TYPE_BLE_HEADSET }
        val label = when {
            bt -> if (routed.isNotEmpty()) "Bluetooth media route · codec set by Android" else "Bluetooth audio connected · route/codec set by Android"
            headphones -> if (routed.isNotEmpty()) "Headphones · media route" else "Headphones connected"
            types.contains(AudioDeviceInfo.TYPE_USB_DEVICE) -> "USB audio available"
            routed.isNotEmpty() -> "Device media output"
            else -> "Output route not confirmed"
        }
        val systemSpatial = if (Build.VERSION.SDK_INT >= 32) {
            runCatching { audio.spatializer.isAvailable && audio.spatializer.isEnabled }.getOrDefault(false)
        } else false
        // A2DP can mean headphones or a speaker; do not force binaural mode unless the
        // device type identifies headphones. Let the virtualizer choose for generic BT.
        val next = Info(label, headphones && routed.isNotEmpty(), bt, systemSpatial)
        if (next != state.value) {
            state.value = next
            onChanged?.invoke()
        }
    }
}
