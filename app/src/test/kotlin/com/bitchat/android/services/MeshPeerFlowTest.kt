package com.bitchat.android.services

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Simulates a fake BLE transport driving the process-wide peer store
 * exactly the way BluetoothMeshService's peer-list callback does
 * (setTransportPeers + setTransportDirectPeers under the "BLE" key),
 * through a full discovery lifecycle: nobody → first peer → second
 * peer → first peer leaves → transport stops. The Nearby room's peer
 * presence (and the foreground-service notifier) read this store, so
 * this is the seam where "discovered" must become "visible".
 */
class MeshPeerFlowTest {

    @Before
    fun setUp() {
        AppStateStore.resumePrivateConversationsAfterPanic()
        AppStateStore.clear()
    }

    @After
    fun tearDown() {
        AppStateStore.resumePrivateConversationsAfterPanic()
        AppStateStore.clear()
    }

    private fun fakeBlePeerUpdate(peers: List<String>, direct: Collection<String>) {
        AppStateStore.setTransportPeers("BLE", peers)
        AppStateStore.setTransportDirectPeers("BLE", direct)
    }

    @Test
    fun `discovery lifecycle lands in the peer store step by step`() {
        // Transport starts, nobody found yet.
        fakeBlePeerUpdate(emptyList(), emptyList())
        assertTrue(AppStateStore.peers.value.isEmpty())
        assertTrue(AppStateStore.getDirectPeers().isEmpty())

        // First phone discovered and connected.
        fakeBlePeerUpdate(listOf("peer-one"), listOf("peer-one"))
        assertEquals(listOf("peer-one"), AppStateStore.peers.value)
        assertEquals(setOf("peer-one"), AppStateStore.getDirectPeers())

        // Second phone joins.
        fakeBlePeerUpdate(listOf("peer-one", "peer-two"), listOf("peer-one", "peer-two"))
        assertEquals(listOf("peer-one", "peer-two"), AppStateStore.peers.value)
        assertEquals(setOf("peer-one", "peer-two"), AppStateStore.getDirectPeers())

        // First phone walks away: the transport reports the replacement
        // set, not a delta.
        fakeBlePeerUpdate(listOf("peer-two"), listOf("peer-two"))
        assertEquals(listOf("peer-two"), AppStateStore.peers.value)
        assertEquals(setOf("peer-two"), AppStateStore.getDirectPeers())

        // Transport stops (Bluetooth off / services stopped): its peers
        // must disappear rather than linger as ghosts.
        AppStateStore.clearTransportPeers("BLE")
        AppStateStore.clearTransportDirectPeers("BLE")
        assertTrue(AppStateStore.peers.value.isEmpty())
        assertTrue(AppStateStore.getDirectPeers().isEmpty())
    }

    @Test
    fun `ble peers survive an unrelated transport reporting nobody`() {
        fakeBlePeerUpdate(listOf("peer-one"), listOf("peer-one"))
        AppStateStore.setTransportPeers("WIFI", emptyList())

        assertEquals(listOf("peer-one"), AppStateStore.peers.value)
        assertEquals(setOf("peer-one"), AppStateStore.getDirectPeers())
    }
}
