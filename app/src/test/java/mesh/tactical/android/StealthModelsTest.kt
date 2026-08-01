package mesh.tactical.android

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StealthModelsTest {
    @Test fun offKeepsFullOperatorControlledMesh() {
        val policy = stealthPolicy(StealthMode.OFF, operatorRelayEnabled = true, emergencyWakeActive = false)

        assertTrue(policy.advertisingAllowed)
        assertTrue(policy.discoveryAllowed)
        assertTrue(policy.newPairingAllowed)
        assertTrue(policy.relayAllowed)
    }

    @Test fun trustedOnlyBlocksNewPairingButKeepsTrustedMesh() {
        val policy = stealthPolicy(StealthMode.TRUSTED_ONLY, operatorRelayEnabled = true, emergencyWakeActive = false)

        assertTrue(policy.advertisingAllowed)
        assertTrue(policy.discoveryAllowed)
        assertFalse(policy.newPairingAllowed)
        assertTrue(policy.relayAllowed)
    }

    @Test fun passiveStopsRadioAndRelayUntilWakeWindow() {
        val sleeping = stealthPolicy(StealthMode.PASSIVE, operatorRelayEnabled = true, emergencyWakeActive = false)
        val awake = stealthPolicy(StealthMode.PASSIVE, operatorRelayEnabled = true, emergencyWakeActive = true)

        assertFalse(sleeping.advertisingAllowed)
        assertFalse(sleeping.discoveryAllowed)
        assertFalse(sleeping.relayAllowed)
        assertTrue(awake.advertisingAllowed)
        assertTrue(awake.discoveryAllowed)
        assertTrue(awake.relayAllowed)
    }

    @Test fun emergencyWakeIsOnlyNeededForPassiveMode() {
        assertFalse(shouldOpenEmergencyWake(StealthMode.OFF))
        assertFalse(shouldOpenEmergencyWake(StealthMode.QUIET))
        assertFalse(shouldOpenEmergencyWake(StealthMode.TRUSTED_ONLY))
        assertTrue(shouldOpenEmergencyWake(StealthMode.PASSIVE))
    }
}
