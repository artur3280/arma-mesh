package mesh.tactical.android

private const val STEALTH_EMERGENCY_WAKE_MS = 60_000L

enum class StealthMode {
    OFF,
    QUIET,
    TRUSTED_ONLY,
    PASSIVE,
}

data class StealthPolicy(
    val mode: StealthMode,
    val advertisingAllowed: Boolean,
    val discoveryAllowed: Boolean,
    val newPairingAllowed: Boolean,
    val relayAllowed: Boolean,
    val emergencyWakeActive: Boolean,
    val emergencyWakeDurationMs: Long = STEALTH_EMERGENCY_WAKE_MS,
)

internal fun stealthPolicy(
    mode: StealthMode,
    operatorRelayEnabled: Boolean,
    emergencyWakeActive: Boolean,
): StealthPolicy {
    val radioAllowed = mode != StealthMode.PASSIVE || emergencyWakeActive
    return StealthPolicy(
        mode = mode,
        advertisingAllowed = radioAllowed,
        discoveryAllowed = radioAllowed,
        newPairingAllowed = mode == StealthMode.OFF || mode == StealthMode.QUIET,
        relayAllowed = operatorRelayEnabled && (mode != StealthMode.PASSIVE || emergencyWakeActive),
        emergencyWakeActive = emergencyWakeActive,
    )
}

internal fun shouldOpenEmergencyWake(mode: StealthMode): Boolean = mode == StealthMode.PASSIVE
