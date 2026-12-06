package com.bitchat.android.torrent

import com.bitchat.android.util.toHexString
import java.util.concurrent.ConcurrentHashMap

/**
 * In-memory stand-in for the Mainline DHT, for JVM tests only.
 *
 * Registration stands in for DHT announce state (an engine that has
 * started is "in the swarm"), rendezvous membership is computed from
 * the registered identities' signing keys — which is exactly the
 * information a real DHT lookup would resolve — and frames are
 * delivered synchronously to the destination engine's listener, so
 * tests never sleep and never flake. Nothing here touches a network.
 */
class LoopbackSwarmHub {

    private val engines = ConcurrentHashMap<String, LoopbackTorrentEngine>()
    private val announced = ConcurrentHashMap<String, MutableSet<String>>()
    private val items = ConcurrentHashMap<String, ByteArray>()

    internal fun register(engine: LoopbackTorrentEngine, identity: TorrentIdentity) {
        engines[identity.signingPublicKey.toHexString()] = engine
        engines.values.forEach { other ->
            if (other !== engine) {
                other.notifyReachability(identity.signingPublicKey, reachable = true)
            }
        }
    }

    internal fun unregister(identity: TorrentIdentity) {
        engines.remove(identity.signingPublicKey.toHexString())
        announced.values.forEach { it.remove(identity.signingPublicKey.toHexString()) }
        engines.values.forEach { other ->
            other.notifyReachability(identity.signingPublicKey, reachable = false)
        }
    }

    internal fun announce(identity: TorrentIdentity, rendezvousHash: ByteArray) {
        announced.computeIfAbsent(rendezvousHash.toHexString()) {
            ConcurrentHashMap.newKeySet()
        }.add(identity.signingPublicKey.toHexString())
    }

    internal fun lookup(requester: TorrentIdentity, rendezvousHash: ByteArray): List<SwarmEndpoint> {
        val members = announced[rendezvousHash.toHexString()] ?: return emptyList()
        return members
            .filter { it != requester.signingPublicKey.toHexString() }
            .filter { engines.containsKey(it) }
            .map { hex ->
                val engine = engines.getValue(hex)
                SwarmEndpoint(engine.identity!!.signingPublicKey)
            }
    }

    internal fun deliver(from: TorrentIdentity, to: SwarmEndpoint, frame: ByteArray): Boolean {
        val target = engines[to.signingPublicKey.toHexString()] ?: return false
        if (!target.isRunning) return false
        target.receiveFrame(SwarmEndpoint(from.signingPublicKey), frame)
        return true
    }

    internal fun putItem(target: ByteArray, value: ByteArray) {
        items[target.toHexString()] = value.copyOf()
    }

    internal fun getItem(target: ByteArray): ByteArray? =
        items[target.toHexString()]?.copyOf()
}

/**
 * A [TorrentEngine] connected to a [LoopbackSwarmHub]. Two instances
 * sharing one hub behave as two swarm peers: they can announce, look
 * each other up, exchange frames, and leave BEP 44 items for each
 * other — deterministically, in-process.
 */
class LoopbackTorrentEngine(
    private val hub: LoopbackSwarmHub
) : TorrentEngine {

    override var listener: TorrentEngine.Listener? = null

    internal var identity: TorrentIdentity? = null
        private set

    override val isRunning: Boolean
        get() = identity != null

    override fun start(identity: TorrentIdentity) {
        check(this.identity == null) { "loopback engine already started" }
        this.identity = identity
        hub.register(this, identity)
    }

    override fun stop() {
        val current = identity ?: return
        identity = null
        hub.unregister(current)
    }

    override fun announce(rendezvousHash: ByteArray) {
        val current = identity ?: return
        hub.announce(current, rendezvousHash)
    }

    override fun lookup(rendezvousHash: ByteArray): List<SwarmEndpoint> {
        val current = identity ?: return emptyList()
        return hub.lookup(current, rendezvousHash)
    }

    override fun sendFrame(to: SwarmEndpoint, frame: ByteArray): Boolean {
        val current = identity ?: return false
        return hub.deliver(current, to, frame)
    }

    override fun putMutableItem(target: ByteArray, value: ByteArray, sequence: Long): Boolean {
        if (identity == null) return false
        hub.putItem(target, value)
        return true
    }

    override fun getMutableItem(target: ByteArray): ByteArray? {
        if (identity == null) return null
        return hub.getItem(target)
    }

    internal fun receiveFrame(from: SwarmEndpoint, frame: ByteArray) {
        listener?.onFrame(from, frame)
    }

    internal fun notifyReachability(signingPublicKey: ByteArray, reachable: Boolean) {
        listener?.onPeerReachability(signingPublicKey, reachable)
    }
}
