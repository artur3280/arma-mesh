package mesh.tactical.android

import android.media.AudioDeviceInfo

enum class RadioAudioRouteKind {
    BLUETOOTH_HEADSET,
    WIRED_HEADSET,
    USB_HEADSET,
    BUILTIN_MIC,
    OTHER,
}

data class RadioAudioInputRoute(
    val id: Int,
    val type: Int,
    val productName: String,
    val kind: RadioAudioRouteKind = radioAudioRouteKind(type),
)

data class RadioAudioRouteSnapshot(
    val selected: RadioAudioInputRoute,
    val routes: List<RadioAudioInputRoute>,
) {
    val headsetAvailable: Boolean =
        routes.any { it.kind != RadioAudioRouteKind.BUILTIN_MIC && it.kind != RadioAudioRouteKind.OTHER }
}

fun radioAudioRouteKind(type: Int): RadioAudioRouteKind = when (type) {
    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
    AudioDeviceInfo.TYPE_HEARING_AID,
    AudioDeviceInfo.TYPE_BLE_HEADSET -> RadioAudioRouteKind.BLUETOOTH_HEADSET
    AudioDeviceInfo.TYPE_WIRED_HEADSET -> RadioAudioRouteKind.WIRED_HEADSET
    AudioDeviceInfo.TYPE_USB_HEADSET,
    AudioDeviceInfo.TYPE_USB_DEVICE -> RadioAudioRouteKind.USB_HEADSET
    AudioDeviceInfo.TYPE_BUILTIN_MIC -> RadioAudioRouteKind.BUILTIN_MIC
    else -> RadioAudioRouteKind.OTHER
}

fun radioAudioRoutePriority(kind: RadioAudioRouteKind): Int = when (kind) {
    RadioAudioRouteKind.BLUETOOTH_HEADSET -> 400
    RadioAudioRouteKind.WIRED_HEADSET -> 350
    RadioAudioRouteKind.USB_HEADSET -> 325
    RadioAudioRouteKind.BUILTIN_MIC -> 100
    RadioAudioRouteKind.OTHER -> 50
}

fun selectPreferredRadioInputRoute(routes: List<RadioAudioInputRoute>): RadioAudioInputRoute? =
    routes.maxWithOrNull(
        compareBy<RadioAudioInputRoute> { radioAudioRoutePriority(it.kind) }
            .thenByDescending { it.productName }
            .thenByDescending { it.id }
    )
