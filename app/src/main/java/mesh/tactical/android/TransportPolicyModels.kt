package mesh.tactical.android

enum class MeshTransportMode {
    NEARBY_DIRECT,
    WIFI_DIRECT_SOCKET,
    LOCAL_ROUTER_LAN,
    BLUETOOTH_FALLBACK,
    STORE_AND_FORWARD,
}

enum class WifiBand {
    UNKNOWN,
    TWO_GHZ,
    FIVE_GHZ,
    SIX_GHZ,
}

data class WifiChannelSnapshot(
    val connected: Boolean,
    val frequencyMhz: Int?,
    val band: WifiBand,
    val recommendation: String,
)

data class AutoTransportSnapshot(
    val selected: MeshTransportMode,
    val orderedCandidates: List<MeshTransportMode>,
    val recommendation: String,
    val channel: WifiChannelSnapshot,
)

fun wifiBandFromFrequencyMhz(frequencyMhz: Int?): WifiBand = when (frequencyMhz ?: 0) {
    in 2_400..2_500 -> WifiBand.TWO_GHZ
    in 4_900..5_900 -> WifiBand.FIVE_GHZ
    in 5_925..7_125 -> WifiBand.SIX_GHZ
    else -> WifiBand.UNKNOWN
}

fun buildWifiChannelSnapshot(connected: Boolean, frequencyMhz: Int?): WifiChannelSnapshot {
    val band = wifiBandFromFrequencyMhz(frequencyMhz)
    val normalizedConnected = connected && band != WifiBand.UNKNOWN
    val recommendation = when {
        !normalizedConnected -> "Локальний Wi‑Fi router/hotspot не визначено. Використовуйте Nearby або Wi‑Fi Direct."
        band == WifiBand.TWO_GHZ -> "2.4 GHz краще тримає дальність і перешкоди, але дає нижчу швидкість. Підходить для тексту, тривог і короткої рації."
        band == WifiBand.FIVE_GHZ -> "5 GHz краще для швидкості й меншого шуму на короткій дистанції. Якщо зв’язок нестабільний, спробуйте 2.4 GHz."
        band == WifiBand.SIX_GHZ -> "6 GHz швидкий і чистий, але має коротшу дальність та нижчу сумісність. Для стенду перевірте всі телефони."
        else -> "Діапазон Wi‑Fi не визначено. Перевірте підключення до локального router/hotspot у системних налаштуваннях."
    }
    return WifiChannelSnapshot(
        connected = normalizedConnected,
        frequencyMhz = frequencyMhz?.takeIf { it > 0 },
        band = band,
        recommendation = recommendation,
    )
}

fun selectAutoTransportPolicy(
    activeNearbyLinks: Int,
    wifiDirectStatus: WifiDirectStatus,
    wifiDirectServicePeers: Int,
    wifiConnected: Boolean,
    pendingQueueCount: Int,
    channel: WifiChannelSnapshot,
): AutoTransportSnapshot {
    val wifiDirectReady = wifiDirectStatus in setOf(
        WifiDirectStatus.CONNECTED,
        WifiDirectStatus.GROUP_READY,
        WifiDirectStatus.SOCKET_READY,
    ) || wifiDirectServicePeers > 0
    val candidates = buildList {
        if (activeNearbyLinks > 0) add(MeshTransportMode.NEARBY_DIRECT)
        if (wifiDirectReady) add(MeshTransportMode.WIFI_DIRECT_SOCKET)
        if (wifiConnected) add(MeshTransportMode.LOCAL_ROUTER_LAN)
        if (activeNearbyLinks <= 0) add(MeshTransportMode.NEARBY_DIRECT)
        if (!wifiDirectReady) add(MeshTransportMode.WIFI_DIRECT_SOCKET)
        add(MeshTransportMode.BLUETOOTH_FALLBACK)
        add(MeshTransportMode.STORE_AND_FORWARD)
    }.distinct()
    val selected = when {
        activeNearbyLinks > 0 -> MeshTransportMode.NEARBY_DIRECT
        wifiDirectReady -> MeshTransportMode.WIFI_DIRECT_SOCKET
        wifiConnected -> MeshTransportMode.LOCAL_ROUTER_LAN
        else -> MeshTransportMode.STORE_AND_FORWARD
    }
    val queueHint = if (pendingQueueCount > 0) " У черзі $pendingQueueCount payload; store-and-forward лишається страховкою." else ""
    val recommendation = when (selected) {
        MeshTransportMode.NEARBY_DIRECT -> "Основний шлях — Nearby direct: є активний локальний mesh link.$queueHint"
        MeshTransportMode.WIFI_DIRECT_SOCKET -> "Основний кандидат — Wi‑Fi Direct socket pilot: є P2P group/service, payload передавати тільки через encrypted envelope path.$queueHint"
        MeshTransportMode.LOCAL_ROUTER_LAN -> "Є локальний Wi‑Fi router/hotspot. LAN socket — кандидат для наступного adapter, зараз використовуйте як стабільний спільний канал поруч з Nearby/Wi‑Fi Direct.$queueHint"
        MeshTransportMode.BLUETOOTH_FALLBACK -> "Bluetooth fallback лишається резервним transport-кандидатом після Nearby/Wi‑Fi."
        MeshTransportMode.STORE_AND_FORWARD -> "Активного local link немає. Payload лишається у bounded store-and-forward черзі до появи сусіда.$queueHint"
    }
    return AutoTransportSnapshot(
        selected = selected,
        orderedCandidates = candidates,
        recommendation = recommendation,
        channel = channel,
    )
}
