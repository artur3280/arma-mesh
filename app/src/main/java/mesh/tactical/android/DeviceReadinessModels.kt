package mesh.tactical.android

enum class DeviceReadinessStatus {
    READY,
    ACTION_REQUIRED,
    INFO,
}

enum class DeviceReadinessCheckId {
    ANDROID_VERSION,
    PLAY_SERVICES,
    RADIO_PERMISSIONS,
    NOTIFICATION_PERMISSION,
    CAMERA_PERMISSION,
    MICROPHONE_PERMISSION,
    BLUETOOTH_RADIO,
    WIFI_RADIO,
    LOCATION_SERVICES,
    BATTERY_OPTIMIZATION,
    STEALTH_POLICY,
    NEARBY_PORTS,
}

data class DeviceReadinessCheck(
    val id: DeviceReadinessCheckId,
    val status: DeviceReadinessStatus,
)

fun deviceReadinessActionCount(checks: List<DeviceReadinessCheck>): Int =
    checks.count { it.status == DeviceReadinessStatus.ACTION_REQUIRED }

fun deviceReadinessSummary(checks: List<DeviceReadinessCheck>): DeviceReadinessStatus =
    if (deviceReadinessActionCount(checks) == 0) DeviceReadinessStatus.READY else DeviceReadinessStatus.ACTION_REQUIRED

fun deviceReadinessStatusLabel(status: DeviceReadinessStatus): String =
    when (status) {
        DeviceReadinessStatus.READY -> "Готово"
        DeviceReadinessStatus.ACTION_REQUIRED -> "Потрібна дія"
        DeviceReadinessStatus.INFO -> "Інфо"
    }

fun androidAllowsSilentRadioConfiguration(): Boolean = false

fun nearbyConnectionsRequiresManualPortSetup(): Boolean = false
