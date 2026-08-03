package mesh.tactical.android

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper

class RadioAudioRouteManager(context: Context) {
    private val audioManager = context.applicationContext.getSystemService(AudioManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())

    fun snapshot(): RadioAudioRouteSnapshot {
        val routes = inputRoutes()
        val selected = selectPreferredRadioInputRoute(routes)
            ?: RadioAudioInputRoute(
                id = BUILTIN_FALLBACK_ID,
                type = AudioDeviceInfo.TYPE_BUILTIN_MIC,
                productName = "Вбудований мікрофон",
            )
        return RadioAudioRouteSnapshot(selected, routes.ifEmpty { listOf(selected) })
    }

    fun bestInputDevice(): AudioDeviceInfo? {
        val selected = selectPreferredRadioInputRoute(inputRoutes()) ?: return null
        return audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
            .firstOrNull { it.isSource && it.id == selected.id }
    }

    fun register(onChanged: () -> Unit): AudioDeviceCallback {
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<AudioDeviceInfo>) = onChanged()
            override fun onAudioDevicesRemoved(removedDevices: Array<AudioDeviceInfo>) = onChanged()
        }
        audioManager.registerAudioDeviceCallback(callback, mainHandler)
        return callback
    }

    fun unregister(callback: AudioDeviceCallback) {
        audioManager.unregisterAudioDeviceCallback(callback)
    }

    private fun inputRoutes(): List<RadioAudioInputRoute> =
        audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
            .filter { it.isSource }
            .map { device ->
                RadioAudioInputRoute(
                    id = device.id,
                    type = device.type,
                    productName = device.productName?.toString().orEmpty()
                        .ifBlank { "Аудіовхід ${device.id}" },
                )
            }

    private companion object {
        const val BUILTIN_FALLBACK_ID = -1
    }
}
