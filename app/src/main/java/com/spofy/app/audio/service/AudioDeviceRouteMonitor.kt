package com.spofy.app.audio.service

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class OutputRouteInfo(
    val deviceKey: String,
    val displayName: String,
    val isBluetooth: Boolean,
    val maxSampleRateHz: Int
)

class AudioDeviceRouteMonitor(context: Context) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _currentRoute = MutableStateFlow(readCurrentRoute())
    val currentRoute: StateFlow<OutputRouteInfo> = _currentRoute.asStateFlow()

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            _currentRoute.value = readCurrentRoute()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            _currentRoute.value = readCurrentRoute()
        }
    }

    init {
        audioManager.registerAudioDeviceCallback(callback, null)
    }

    fun release() {
        runCatching { audioManager.unregisterAudioDeviceCallback(callback) }
    }

    fun refresh() {
        _currentRoute.value = readCurrentRoute()
    }

    private fun readCurrentRoute(): OutputRouteInfo {
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val priorityOrder = listOf(
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
        )

        val chosen = outputs.firstOrNull { d ->
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                (d.type == AudioDeviceInfo.TYPE_BLE_HEADSET || d.type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
        } ?: priorityOrder.firstNotNullOfOrNull { targetType ->
            outputs.firstOrNull { it.type == targetType }
        } ?: outputs.firstOrNull()

        if (chosen == null) {
            return OutputRouteInfo("speaker", "Device Speaker", false, 48_000)
        }

        val isBt = chosen.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                (chosen.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                    chosen.type == AudioDeviceInfo.TYPE_BLE_SPEAKER))

        val label = when {
            chosen.type == AudioDeviceInfo.TYPE_USB_DEVICE || chosen.type == AudioDeviceInfo.TYPE_USB_HEADSET ->
                "USB-C DAC (${chosen.productName})"
            chosen.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || chosen.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ->
                "Wired Audio (${chosen.productName})"
            isBt -> "Bluetooth (${chosen.productName})"
            else -> "Device Speaker"
        }

        val maxRate = chosen.sampleRates.maxOrNull() ?: 48_000
        val key = if (isBt) {
            "bt:${chosen.productName}:${chosen.type}"
        } else {
            "dev:${chosen.type}"
        }
        return OutputRouteInfo(key, label, isBt, maxRate)
    }
}
