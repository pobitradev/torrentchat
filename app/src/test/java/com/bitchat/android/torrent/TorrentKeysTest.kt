package com.bitchat.android.torrent

import com.bitchat.android.util.dataFromHexString
import com.bitchat.android.util.toHexString
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * Golden vectors for the torrent lane's DHT target derivations
 * (docs/PHASE3.md §3/§4/§6). Keys are fixed synthetic byte patterns —
 * never real identity material. If a derivation changes, these vectors
 * must change with it, in the same commit, with the spec updated.
 */
class TorrentKeysTest {

    // Synthetic signing keys: A = 00..1f, B = 20..3f.
    private val keyA = ByteArray(32) { it.toByte() }
    private val keyB = ByteArray(32) { (0x20 + it).toByte() }

    @Test
    fun `rendezvous hash matches golden vector`() {
        val hash = TorrentKeys.rendezvousHash(keyA, keyB)
        assertEquals(TorrentKeys.TARGET_SIZE, hash.size)
        assertEquals(
            "786d1b4b2a7af83bab879826be193a14fb9b9c8c",
            hash.toHexString()
        )
    }

    @Test
    fun `rendezvous hash is symmetric - both friends derive the same target`() {
        assertArrayEquals(
            TorrentKeys.rendezvousHash(keyA, keyB),
            TorrentKeys.rendezvousHash(keyB, keyA)
        )
    }

    @Test
    fun `rendezvous hash differs for a different pair`() {
        val keyC = ByteArray(32) { (0x40 + it).toByte() }
        assertEquals(
            false,
            TorrentKeys.rendezvousHash(keyA, keyB)
                .contentEquals(TorrentKeys.rendezvousHash(keyA, keyC))
        )
    }

    @Test
    fun `presence target matches golden vector`() {
        val target = TorrentKeys.presenceTarget(keyA, "0123456789abcdef")
        assertEquals(TorrentKeys.TARGET_SIZE, target.size)
        assertEquals(
            "175c36b26d7f6fe4b9d3e46cb48d63f4e0c02ba3",
            target.toHexString()
        )
    }

    @Test
    fun `mailbox target matches golden vector`() {
        val target = TorrentKeys.mailboxTarget(keyA, "0123456789abcdef")
        assertEquals(TorrentKeys.TARGET_SIZE, target.size)
        assertEquals(
            "72048d48e06cd80f2b44cb40c1d44ddbbeb54afe",
            target.toHexString()
        )
    }

    @Test
    fun `presence and mailbox targets for the same friend differ`() {
        assertEquals(
            false,
            TorrentKeys.presenceTarget(keyA, "0123456789abcdef")
                .contentEquals(TorrentKeys.mailboxTarget(keyA, "0123456789abcdef"))
        )
    }

    @Test
    fun `derivations reject malformed signing keys`() {
        val short = ByteArray(16)
        assertThrows(IllegalArgumentException::class.java) {
            TorrentKeys.rendezvousHash(short, keyB)
        }
        assertThrows(IllegalArgumentException::class.java) {
            TorrentKeys.presenceTarget(short, "0123456789abcdef")
        }
        assertThrows(IllegalArgumentException::class.java) {
            TorrentKeys.mailboxTarget(short, "0123456789abcdef")
        }
    }

    @Test
    fun `golden vector inputs round trip through hex`() {
        // Guards the fixture itself: the vectors above are only meaningful
        // if keyA/keyB really are the byte patterns the spec describes.
        assertArrayEquals(keyA, "000102030405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f".dataFromHexString())
        assertArrayEquals(keyB, "202122232425262728292a2b2c2d2e2f303132333435363738393a3b3c3d3e3f".dataFromHexString())
    }
}
