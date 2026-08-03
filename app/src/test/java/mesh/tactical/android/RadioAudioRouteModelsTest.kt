package mesh.tactical.android

import android.media.AudioDeviceInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioAudioRouteModelsTest {
    @Test
    fun mapsSupportedHeadsetDeviceTypes() {
        assertEquals(RadioAudioRouteKind.BLUETOOTH_HEADSET, radioAudioRouteKind(AudioDeviceInfo.TYPE_BLUETOOTH_SCO))
        assertEquals(RadioAudioRouteKind.BLUETOOTH_HEADSET, radioAudioRouteKind(AudioDeviceInfo.TYPE_BLE_HEADSET))
        assertEquals(RadioAudioRouteKind.BLUETOOTH_HEADSET, radioAudioRouteKind(AudioDeviceInfo.TYPE_HEARING_AID))
        assertEquals(RadioAudioRouteKind.WIRED_HEADSET, radioAudioRouteKind(AudioDeviceInfo.TYPE_WIRED_HEADSET))
        assertEquals(RadioAudioRouteKind.USB_HEADSET, radioAudioRouteKind(AudioDeviceInfo.TYPE_USB_HEADSET))
        assertEquals(RadioAudioRouteKind.USB_HEADSET, radioAudioRouteKind(AudioDeviceInfo.TYPE_USB_DEVICE))
        assertEquals(RadioAudioRouteKind.BUILTIN_MIC, radioAudioRouteKind(AudioDeviceInfo.TYPE_BUILTIN_MIC))
    }

    @Test
    fun prefersAvailableHeadsetOverBuiltinMicrophone() {
        val builtin = RadioAudioInputRoute(1, AudioDeviceInfo.TYPE_BUILTIN_MIC, "Phone mic")
        val wired = RadioAudioInputRoute(2, AudioDeviceInfo.TYPE_WIRED_HEADSET, "Wired")
        val bluetooth = RadioAudioInputRoute(3, AudioDeviceInfo.TYPE_BLUETOOTH_SCO, "Bluetooth")
        val usb = RadioAudioInputRoute(4, AudioDeviceInfo.TYPE_USB_HEADSET, "USB")

        assertEquals(bluetooth, selectPreferredRadioInputRoute(listOf(builtin, wired, bluetooth, usb)))
        assertEquals(wired, selectPreferredRadioInputRoute(listOf(builtin, wired, usb)))
        assertEquals(usb, selectPreferredRadioInputRoute(listOf(builtin, usb)))
    }

    @Test
    fun snapshotReportsWhetherRealHeadsetIsAvailable() {
        val builtin = RadioAudioInputRoute(1, AudioDeviceInfo.TYPE_BUILTIN_MIC, "Phone mic")
        val bluetooth = RadioAudioInputRoute(2, AudioDeviceInfo.TYPE_BLUETOOTH_SCO, "Bluetooth")

        assertFalse(RadioAudioRouteSnapshot(builtin, listOf(builtin)).headsetAvailable)
        assertTrue(RadioAudioRouteSnapshot(bluetooth, listOf(builtin, bluetooth)).headsetAvailable)
    }
}
