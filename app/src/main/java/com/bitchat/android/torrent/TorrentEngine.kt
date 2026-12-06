package com.bitchat.android.torrent

/**
 * The engine seam for the torrent lane (Phase 3, docs/PHASE3.md §2/§8).
 *
 * [TorrentLaneTransport] talks only to this interface. The production
 * implementation — libtorrent via jlibtorrent — lands in Slice 2
 * together with the dependency-locking and verification updates it
 * requires; until then the only production engine is
 * [UnavailableTorrentEngine], which refuses to start so the lane can
 * never report reachability it does not have. Tests drive the seam
 * through an in-memory loopback engine.
 *
 * The engine moves opaque frames between endpoints identified by
 * Ed25519 signing public key. It knows nothing about BitChat packets,
 * Noise, or presence: framing, encryption, and policy all live above
 * it, in code that already exists and is already tested.
 */

/** The local identity the lane presents to the swarm. */
class TorrentIdentity(
    /** Noise static public key; the peerID is derived from it (NOISE_PEER_ID_BINDING). */
    val noiseStaticPublicKey: ByteArray,
    /** Ed25519 signing public key; rendezvous and BEP 44 targets derive from it. */
    val signingPublicKey: ByteArray
) {
    init {
        require(noiseStaticPublicKey.size == 32) { "Noise static public key must be 32 bytes" }
        require(signingPublicKey.size == TorrentKeys.SIGNING_KEY_SIZE) {
            "signing public key must be ${TorrentKeys.SIGNING_KEY_SIZE} bytes"
        }
    }

    override fun equals(other: Any?): Boolean =
        other is TorrentIdentity &&
            noiseStaticPublicKey.contentEquals(other.noiseStaticPublicKey) &&
            signingPublicKey.contentEquals(other.signingPublicKey)

    override fun hashCode(): Int =
        31 * noiseStaticPublicKey.contentHashCode() + signingPublicKey.contentHashCode()
}

/**
 * One reachable swarm peer. In Slice 1 an endpoint is identified by the
 * peer's signing public key alone; the Slice 2 engine adds the network
 * address it resolved for that key. Equality is by key: an endpoint is
 * the peer, however it was reached.
 */
class SwarmEndpoint(
    val signingPublicKey: ByteArray,
    val address: String? = null
) {
    init {
        require(signingPublicKey.size == TorrentKeys.SIGNING_KEY_SIZE) {
            "signing public key must be ${TorrentKeys.SIGNING_KEY_SIZE} bytes"
        }
    }

    override fun equals(other: Any?): Boolean =
        other is SwarmEndpoint && signingPublicKey.contentEquals(other.signingPublicKey)

    override fun hashCode(): Int = signingPublicKey.contentHashCode()
}

/** Raised when an operation needs a running torrent engine and none exists. */
class TorrentEngineUnavailableException(message: String) : Exception(message)

interface TorrentEngine {

    /** Inbound events from the swarm. Set before [start]. */
    interface Listener {
        /** A complete frame arrived from [from]. Frames are opaque bytes. */
        fun onFrame(from: SwarmEndpoint, frame: ByteArray)

        /** A peer's swarm reachability changed (announced / expired). */
        fun onPeerReachability(signingPublicKey: ByteArray, reachable: Boolean)
    }

    var listener: Listener?

    /** True between a successful [start] and [stop]. */
    val isRunning: Boolean

    /**
     * Start the engine as [identity].
     * @throws TorrentEngineUnavailableException if this engine cannot run.
     */
    fun start(identity: TorrentIdentity)

    /** Stop the engine and withdraw its announces. Safe to call when stopped. */
    fun stop()

    /** Announce the local identity under a 20-byte rendezvous hash (BEP 5). */
    fun announce(rendezvousHash: ByteArray)

    /** Look up currently announced endpoints under a rendezvous hash. */
    fun lookup(rendezvousHash: ByteArray): List<SwarmEndpoint>

    /**
     * Send one frame to [to] over a direct stream.
     * Returns false — never throws for ordinary network failure — when
     * the frame was not accepted, so callers can fail closed.
     */
    fun sendFrame(to: SwarmEndpoint, frame: ByteArray): Boolean

    /**
     * Store a BEP 44 mutable item at [target] (20 bytes), signed by the
     * local signing key, at most 1000 bytes of [value]. [sequence] is
     * the caller's per-target monotonic counter.
     */
    fun putMutableItem(target: ByteArray, value: ByteArray, sequence: Long): Boolean

    /** Fetch the current value of the BEP 44 mutable item at [target], or null. */
    fun getMutableItem(target: ByteArray): ByteArray?
}
