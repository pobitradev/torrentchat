package com.bitchat.android.torrent

import com.bitchat.android.mesh.MeshTransport
import com.bitchat.android.model.RoutedPacket
import com.bitchat.android.protocol.BitchatPacket
import com.bitchat.android.util.toHexString
import java.util.concurrent.ConcurrentHashMap

/**
 * Resolves mesh peerIDs to the identity keys the torrent lane needs.
 * Production wiring (Slice 2) backs this with the FriendGate's accepted
 * friends and the peer fingerprint store; the lane itself only ever
 * learns keys for peers the directory vouches for, and fails closed
 * for everyone else.
 */
interface TorrentPeerDirectory {

    /** Accepted friends the lane may announce to and look up. */
    fun friendPeerIDs(): Set<String>

    /** The peer's Ed25519 signing public key, or null if not a known friend. */
    fun signingPublicKeyFor(peerID: String): ByteArray?
}

/**
 * The torrent lane as a [MeshTransport] (Phase 3, docs/PHASE3.md).
 *
 * Unicast-only by design: the lane exists to reach one friend over the
 * internet, so [broadcastPacket] always declines — gossip and announce
 * traffic stay on the mesh and Nostr lanes, and nothing about the
 * owner leaks to the swarm beyond the pairwise announces in [start].
 *
 * The lane carries ordinary [BitchatPacket] binaries and nothing else.
 * Noise handshakes and encrypted payloads flow through it exactly as
 * they do over BLE and Wi-Fi Aware, because MeshCore cannot tell the
 * difference — which is the point of the seam. Inbound packets are
 * handed to [inboundSink]; production wiring (Slice 2) points it at
 * `MeshCore.processIncoming`.
 *
 * Fail-closed throughout: unknown peer, engine down, no announced
 * endpoint, or an unencodable packet all return false.
 */
class TorrentLaneTransport(
    private val engine: TorrentEngine,
    private val localIdentity: TorrentIdentity,
    private val directory: TorrentPeerDirectory
) : MeshTransport {

    companion object {
        /** Transport id, as registered with AppStateStore / TransportBridgeService. */
        const val TRANSPORT_ID: String = "TORRENT"
    }

    override val id: String = TRANSPORT_ID

    /**
     * Where decoded inbound packets go. Set before [start]; packets
     * arriving with no sink set are dropped (and counted in debug info).
     */
    @Volatile
    var inboundSink: ((packet: BitchatPacket, senderPeerID: String) -> Unit)? = null

    /** peerID -> endpoint, for peers resolved or heard from this session. */
    private val reachableEndpoints = ConcurrentHashMap<String, SwarmEndpoint>()

    /** signing-key hex -> peerID, so engine reachability events can be named. */
    private val peerIDBySigningKey = ConcurrentHashMap<String, String>()

    @Volatile
    private var droppedNoSink: Int = 0

    private val engineListener = object : TorrentEngine.Listener {
        override fun onFrame(from: SwarmEndpoint, frame: ByteArray) {
            val packet = BitchatPacket.fromBinaryData(frame) ?: return
            val senderPeerID = packet.senderID.toHexString()
            // A frame from this peer is reachability evidence for it.
            reachableEndpoints[senderPeerID] = from
            peerIDBySigningKey[from.signingPublicKey.toHexString()] = senderPeerID
            val sink = inboundSink
            if (sink == null) {
                droppedNoSink++
                return
            }
            sink(packet, senderPeerID)
        }

        override fun onPeerReachability(signingPublicKey: ByteArray, reachable: Boolean) {
            val peerID = peerIDBySigningKey[signingPublicKey.toHexString()] ?: return
            if (reachable) {
                reachableEndpoints.putIfAbsent(peerID, SwarmEndpoint(signingPublicKey))
            } else {
                reachableEndpoints.remove(peerID)
            }
        }
    }

    /**
     * Start the engine and announce under every accepted friend's
     * rendezvous hash, so friends who start later can find us.
     * @throws TorrentEngineUnavailableException if the engine cannot run.
     */
    fun start() {
        engine.listener = engineListener
        engine.start(localIdentity)
        directory.friendPeerIDs().forEach { peerID ->
            directory.signingPublicKeyFor(peerID)?.let { signingKey ->
                peerIDBySigningKey[signingKey.toHexString()] = peerID
                engine.announce(
                    TorrentKeys.rendezvousHash(localIdentity.signingPublicKey, signingKey)
                )
            }
        }
    }

    /** Stop the engine and forget this session's reachability. */
    fun stop() {
        engine.stop()
        reachableEndpoints.clear()
        peerIDBySigningKey.clear()
    }

    /** Peers the lane currently believes it can reach — presence evidence, nothing more. */
    fun reachablePeerIDs(): Set<String> = reachableEndpoints.keys.toSet()

    override fun broadcastPacket(routed: RoutedPacket): Boolean {
        // Unicast-only lane: broadcasts are declined, never faked.
        return false
    }

    override fun sendPacketToPeer(peerID: String, packet: BitchatPacket): Boolean {
        if (!engine.isRunning) return false
        val signingKey = directory.signingPublicKeyFor(peerID) ?: return false
        peerIDBySigningKey[signingKey.toHexString()] = peerID
        val endpoint = reachableEndpoints[peerID] ?: run {
            val rendezvous =
                TorrentKeys.rendezvousHash(localIdentity.signingPublicKey, signingKey)
            engine.announce(rendezvous)
            engine.lookup(rendezvous)
                .firstOrNull { it.signingPublicKey.contentEquals(signingKey) }
                ?.also { reachableEndpoints[peerID] = it }
                ?: return false
        }
        val data = packet.toBinaryData() ?: return false
        return engine.sendFrame(endpoint, data)
    }

    override fun getDeviceAddressForPeer(peerID: String): String? =
        reachableEndpoints[peerID]?.let { "torrent:${it.signingPublicKey.toHexString(8)}" }

    override fun getDeviceAddressToPeerMapping(): Map<String, String> =
        reachableEndpoints.entries.associate { (peerID, endpoint) ->
            peerID to "torrent:${endpoint.signingPublicKey.toHexString(8)}"
        }

    override fun getTransportDebugInfo(): String =
        "torrent lane running=${engine.isRunning} reachable=${reachableEndpoints.size} " +
            "droppedNoSink=$droppedNoSink"
}
