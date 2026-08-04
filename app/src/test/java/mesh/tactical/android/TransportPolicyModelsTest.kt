package mesh.tactical.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TransportPolicyModelsTest {
    @Test
    fun wifiFrequencyMapsToBand() {
        assertEquals(WifiBand.TWO_GHZ, wifiBandFromFrequencyMhz(2_437))
        assertEquals(WifiBand.FIVE_GHZ, wifiBandFromFrequencyMhz(5_180))
        assertEquals(WifiBand.SIX_GHZ, wifiBandFromFrequencyMhz(6_105))
        assertEquals(WifiBand.UNKNOWN, wifiBandFromFrequencyMhz(null))
    }

    @Test
    fun nearbyActiveLinkWinsAsPrimaryTransport() {
        val snapshot = selectAutoTransportPolicy(
            activeNearbyLinks = 1,
            wifiDirectStatus = WifiDirectStatus.SOCKET_READY,
            wifiDirectServicePeers = 1,
            wifiConnected = true,
            pendingQueueCount = 0,
            channel = buildWifiChannelSnapshot(true, 5_180),
        )

        assertEquals(MeshTransportMode.NEARBY_DIRECT, snapshot.selected)
        assertEquals(MeshTransportMode.NEARBY_DIRECT, snapshot.orderedCandidates.first())
        assertTrue(snapshot.orderedCandidates.contains(MeshTransportMode.WIFI_DIRECT_SOCKET))
        assertTrue(snapshot.orderedCandidates.contains(MeshTransportMode.LOCAL_ROUTER_LAN))
    }

    @Test
    fun wifiDirectBecomesPrimaryWhenNearbyIsUnavailable() {
        val snapshot = selectAutoTransportPolicy(
            activeNearbyLinks = 0,
            wifiDirectStatus = WifiDirectStatus.DISCOVERING,
            wifiDirectServicePeers = 1,
            wifiConnected = false,
            pendingQueueCount = 3,
            channel = buildWifiChannelSnapshot(false, null),
        )

        assertEquals(MeshTransportMode.WIFI_DIRECT_SOCKET, snapshot.selected)
        assertTrue(snapshot.recommendation.contains("3 payload"))
    }

    @Test
    fun localRouterLanIsOnlyChosenWhenNoDirectP2pCandidateExists() {
        val snapshot = selectAutoTransportPolicy(
            activeNearbyLinks = 0,
            wifiDirectStatus = WifiDirectStatus.IDLE,
            wifiDirectServicePeers = 0,
            wifiConnected = true,
            pendingQueueCount = 0,
            channel = buildWifiChannelSnapshot(true, 2_462),
        )

        assertEquals(MeshTransportMode.LOCAL_ROUTER_LAN, snapshot.selected)
        assertEquals(WifiBand.TWO_GHZ, snapshot.channel.band)
    }

    @Test
    fun storeAndForwardIsPrimaryWhenNoLocalTransportIsAvailable() {
        val snapshot = selectAutoTransportPolicy(
            activeNearbyLinks = 0,
            wifiDirectStatus = WifiDirectStatus.IDLE,
            wifiDirectServicePeers = 0,
            wifiConnected = false,
            pendingQueueCount = 1,
            channel = buildWifiChannelSnapshot(false, null),
        )

        assertEquals(MeshTransportMode.STORE_AND_FORWARD, snapshot.selected)
        assertEquals(MeshTransportMode.STORE_AND_FORWARD, snapshot.orderedCandidates.last())
    }
}
