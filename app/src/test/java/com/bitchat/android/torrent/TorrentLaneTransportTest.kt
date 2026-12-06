package com.bitchat.android.torrent

import com.bitchat.android.mesh.MeshPacketUtils
import com.bitchat.android.model.RoutedPacket
import com.bitchat.android.noise.NoisePeerIdentity
import com.bitchat.android.noise.NoiseSession
import com.bitchat.android.noise.southernstorm.protocol.Noise
import com.bitchat.android.protocol.BitchatPacket
import com.bitchat.android.protocol.MessageType
import org.bouncycastle.crypto.generators.Ed25519KeyPairGenerator
import org.bouncycastle.crypto.params.Ed25519KeyGenerationParameters
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.SecureRandom
import java.util.ArrayDeque

/**
 * The torrent lane seam, end to end (docs/PHASE3.md §8, Slice 1):
 * two [TorrentLaneTransport]s over a loopback swarm complete a real
 * Noise XX handshake and exchange an encrypted text message. The test
 * plays MeshCore's role — moving decoded packets between the lanes'
 * sinks and the sessions — exactly as production wiring will.
 *
 * All keys are generated fresh per test and are synthetic.
 */
class TorrentLaneTransportTest {

    private class Party(
        val peerID: String,
        val noisePrivate: ByteArray,
        val noisePublic: ByteArray,
        val signingPublic: ByteArray,
        val lane: TorrentLaneTransport,
        val inbox: ArrayDeque<BitchatPacket>
    )

    private fun newParty(hub: LoopbackSwarmHub, directory: TorrentPeerDirectory): Party {
        val dh = Noise.createDH("25519").apply { generateKeyPair() }
        val noisePrivate = ByteArray(32).also { dh.getPrivateKey(it, 0) }
        val noisePublic = ByteArray(32).also { dh.getPublicKey(it, 0) }
        val peerID = NoisePeerIdentity.derivePeerID(noisePublic)!!

        val keyGen = Ed25519KeyPairGenerator()
        keyGen.init(Ed25519KeyGenerationParameters(SecureRandom()))
        val signingPublic = (keyGen.generateKeyPair().public as Ed25519PublicKeyParameters).encoded

        val lane = TorrentLaneTransport(
            engine = LoopbackTorrentEngine(hub),
            localIdentity = TorrentIdentity(noisePublic, signingPublic),
            directory = directory
        )
        val inbox = ArrayDeque<BitchatPacket>()
        lane.inboundSink = { packet, _ -> inbox.addLast(packet) }
        return Party(peerID, noisePrivate, noisePublic, signingPublic, lane, inbox)
    }

    private fun directoryOf(vararg friends: Pair<String, ByteArray>): TorrentPeerDirectory {
        val map = friends.toMap()
        return object : TorrentPeerDirectory {
            override fun friendPeerIDs(): Set<String> = map.keys
            override fun signingPublicKeyFor(peerID: String): ByteArray? = map[peerID]
        }
    }

    private fun packet(type: MessageType, fromPeerID: String, toPeerID: String, payload: ByteArray) =
        BitchatPacket(
            version = 1u,
            type = type.value,
            senderID = MeshPacketUtils.hexStringToByteArray(fromPeerID),
            recipientID = MeshPacketUtils.hexStringToByteArray(toPeerID),
            timestamp = System.currentTimeMillis().toULong(),
            payload = payload,
            ttl = 7u
        )

    @Test
    fun `two lanes complete a Noise XX handshake and exchange an encrypted message`() {
        val hub = LoopbackSwarmHub()
        // Directories are built after both parties exist, so create the
        // parties against a placeholder and re-create with real ones:
        // simpler to construct lanes manually here.
        val dhA = Noise.createDH("25519").apply { generateKeyPair() }
        val privA = ByteArray(32).also { dhA.getPrivateKey(it, 0) }
        val pubA = ByteArray(32).also { dhA.getPublicKey(it, 0) }
        val peerIdA = NoisePeerIdentity.derivePeerID(pubA)!!

        val dhB = Noise.createDH("25519").apply { generateKeyPair() }
        val privB = ByteArray(32).also { dhB.getPrivateKey(it, 0) }
        val pubB = ByteArray(32).also { dhB.getPublicKey(it, 0) }
        val peerIdB = NoisePeerIdentity.derivePeerID(pubB)!!

        fun newSigningKey(): ByteArray {
            val gen = Ed25519KeyPairGenerator()
            gen.init(Ed25519KeyGenerationParameters(SecureRandom()))
            return (gen.generateKeyPair().public as Ed25519PublicKeyParameters).encoded
        }
        val signA = newSigningKey()
        val signB = newSigningKey()

        val laneA = TorrentLaneTransport(
            LoopbackTorrentEngine(hub),
            TorrentIdentity(pubA, signA),
            directoryOf(peerIdB to signB)
        )
        val laneB = TorrentLaneTransport(
            LoopbackTorrentEngine(hub),
            TorrentIdentity(pubB, signB),
            directoryOf(peerIdA to signA)
        )
        val inboxA = ArrayDeque<BitchatPacket>()
        val inboxB = ArrayDeque<BitchatPacket>()
        laneA.inboundSink = { packet, _ -> inboxA.addLast(packet) }
        laneB.inboundSink = { packet, _ -> inboxB.addLast(packet) }

        laneA.start()
        laneB.start()
        try {
            val initiator = NoiseSession(peerIdB, true, privA, pubA)
            val responder = NoiseSession(peerIdA, false, privB, pubB)
            try {
                // XX message 1: A -> B over the lane.
                val m1 = initiator.startHandshake()
                assertTrue(
                    laneA.sendPacketToPeer(
                        peerIdB,
                        packet(MessageType.NOISE_HANDSHAKE, peerIdA, peerIdB, m1)
                    )
                )
                val atB1 = inboxB.removeFirst()
                assertArrayEquals(m1, atB1.payload)

                // XX message 2: B -> A.
                val m2 = responder.processHandshakeMessage(atB1.payload)!!
                assertTrue(
                    laneB.sendPacketToPeer(
                        peerIdA,
                        packet(MessageType.NOISE_HANDSHAKE, peerIdB, peerIdA, m2)
                    )
                )
                val atA = inboxA.removeFirst()
                assertArrayEquals(m2, atA.payload)

                // XX message 3: A -> B. Both sides established.
                val m3 = initiator.processHandshakeMessage(atA.payload)!!
                assertTrue(
                    laneA.sendPacketToPeer(
                        peerIdB,
                        packet(MessageType.NOISE_HANDSHAKE, peerIdA, peerIdB, m3)
                    )
                )
                assertNull(responder.processHandshakeMessage(inboxB.removeFirst().payload))
                assertTrue(initiator.isEstablished() && responder.isEstablished())

                // One encrypted text message, A -> B.
                val text = "hello over the torrent lane"
                val ciphertext = initiator.encrypt(text.toByteArray(Charsets.UTF_8))
                assertTrue(
                    laneA.sendPacketToPeer(
                        peerIdB,
                        packet(MessageType.NOISE_ENCRYPTED, peerIdA, peerIdB, ciphertext)
                    )
                )
                val delivered = inboxB.removeFirst()
                assertEquals(
                    text,
                    String(responder.decrypt(delivered.payload), Charsets.UTF_8)
                )

                // The exchange is reachability evidence on both lanes.
                assertTrue(laneA.reachablePeerIDs().contains(peerIdB))
                assertTrue(laneB.reachablePeerIDs().contains(peerIdA))
                assertEquals("TORRENT", laneA.id)
            } finally {
                initiator.destroy()
                responder.destroy()
            }
        } finally {
            laneA.stop()
            laneB.stop()
        }
    }

    @Test
    fun `mailbox item stored under a target is readable back from the same target only`() {
        val hub = LoopbackSwarmHub()
        val engine = LoopbackTorrentEngine(hub)
        val identity = TorrentIdentity(
            noiseStaticPublicKey = ByteArray(32) { (0x40 + it).toByte() },
            signingPublicKey = ByteArray(32) { (0x20 + it).toByte() }
        )
        engine.start(identity)
        try {
            val target = TorrentKeys.mailboxTarget(identity.signingPublicKey, "0123456789abcdef")
            val otherTarget = TorrentKeys.mailboxTarget(identity.signingPublicKey, "fedcba9876543210")
            val value = byteArrayOf(1, 2, 3, 4)
            assertTrue(engine.putMutableItem(target, value, sequence = 1L))
            assertArrayEquals(value, engine.getMutableItem(target))
            assertNull(engine.getMutableItem(otherTarget))
        } finally {
            engine.stop()
        }
    }

    @Test
    fun `lane fails closed for unknown peers, broadcasts, and a stopped engine`() {
        val hub = LoopbackSwarmHub()
        val party = newParty(hub, directoryOf())
        val payload = byteArrayOf(42)

        // Engine not started yet.
        assertFalse(
            party.lane.sendPacketToPeer(
                "0123456789abcdef",
                packet(MessageType.NOISE_HANDSHAKE, party.peerID, "0123456789abcdef", payload)
            )
        )

        party.lane.start()
        try {
            // Unknown peer: the directory does not vouch for them.
            assertFalse(
                party.lane.sendPacketToPeer(
                    "0123456789abcdef",
                    packet(MessageType.NOISE_HANDSHAKE, party.peerID, "0123456789abcdef", payload)
                )
            )
            // Broadcasts are always declined on this unicast lane.
            assertFalse(
                party.lane.broadcastPacket(
                    RoutedPacket(
                        packet(MessageType.MESSAGE, party.peerID, "0123456789abcdef", payload)
                    )
                )
            )
        } finally {
            party.lane.stop()
        }
    }

    @Test
    fun `unavailable engine refuses to start and the lane built on it sends nothing`() {
        val engine = UnavailableTorrentEngine()
        assertThrows(TorrentEngineUnavailableException::class.java) {
            engine.start(TorrentIdentity(ByteArray(32), ByteArray(32)))
        }
        assertFalse(engine.isRunning)

        val lane = TorrentLaneTransport(
            engine,
            TorrentIdentity(ByteArray(32) { 1 }, ByteArray(32) { 2 }),
            directoryOf("0123456789abcdef" to ByteArray(32) { 3 })
        )
        assertThrows(TorrentEngineUnavailableException::class.java) { lane.start() }
        assertFalse(
            lane.sendPacketToPeer(
                "0123456789abcdef",
                packet(
                    MessageType.NOISE_HANDSHAKE,
                    "0123456789abcdef",
                    "0123456789abcdef",
                    byteArrayOf(1)
                )
            )
        )
        assertTrue(lane.reachablePeerIDs().isEmpty())
    }
}
