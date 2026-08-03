package mesh.tactical.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class DeviceReadinessModelsTest {
    @Test
    fun summaryRequiresActionWhenAnyBlockingCheckFails() {
        val checks = listOf(
            DeviceReadinessCheck(DeviceReadinessCheckId.PLAY_SERVICES, DeviceReadinessStatus.READY),
            DeviceReadinessCheck(DeviceReadinessCheckId.RADIO_PERMISSIONS, DeviceReadinessStatus.ACTION_REQUIRED),
            DeviceReadinessCheck(DeviceReadinessCheckId.NEARBY_PORTS, DeviceReadinessStatus.INFO),
        )

        assertEquals(1, deviceReadinessActionCount(checks))
        assertEquals(DeviceReadinessStatus.ACTION_REQUIRED, deviceReadinessSummary(checks))
    }

    @Test
    fun summaryIsReadyWhenOnlyReadyOrInfoChecksRemain() {
        val checks = listOf(
            DeviceReadinessCheck(DeviceReadinessCheckId.ANDROID_VERSION, DeviceReadinessStatus.READY),
            DeviceReadinessCheck(DeviceReadinessCheckId.NEARBY_PORTS, DeviceReadinessStatus.INFO),
        )

        assertEquals(0, deviceReadinessActionCount(checks))
        assertEquals(DeviceReadinessStatus.READY, deviceReadinessSummary(checks))
    }

    @Test
    fun androidSystemRadioConfigurationIsNotSilent() {
        assertFalse(androidAllowsSilentRadioConfiguration())
        assertFalse(nearbyConnectionsRequiresManualPortSetup())
    }
}
