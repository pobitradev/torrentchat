package com.bitchat.android.torrent

import com.bitchat.android.contacts.PresenceSharing
import com.bitchat.android.contacts.PresenceVisibility
import com.bitchat.android.util.dataFromHexString
import com.bitchat.android.util.toHexString
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The torrent lane's presence gate (docs/PHASE3.md §6) must be exactly
 * the Phase 2 policy table (docs/PRESENCE_SHARING.md) — no more detail
 * to anyone, ever — and the wire encodings are golden-vector pinned.
 */
class TorrentPresenceTest {

    private val now = 1_000_000L
    private val freshAt = now - 30_000L
    private val staleAt = now - PresenceSharing.FRESH_WINDOW_MS - 1L

    // MARK: - Wire encodings

    @Test
    fun `presence record encoding matches golden vector`() {
        val record = TorrentPresenceRecord.encode(TorrentPresenceMode.INTERNET, 1000L)
        assertEquals(TorrentPresenceRecord.SIZE_BYTES, record.size)
        assertEquals("010200000000000003e8", record.toHexString())
    }

    @Test
    fun `presence record round trips`() {
        val encoded = TorrentPresenceRecord.encode(TorrentPresenceMode.MESH, 123456789L)
        val (mode, timestamp) = TorrentPresenceRecord.decode(encoded)!!
        assertEquals(TorrentPresenceMode.MESH, mode)
        assertEquals(123456789L, timestamp)
    }

    @Test
    fun `presence record decode fails closed on malformed input`() {
        assertNull(TorrentPresenceRecord.decode(ByteArray(0)))
        assertNull(TorrentPresenceRecord.decode(ByteArray(9)))
        assertNull(TorrentPresenceRecord.decode(ByteArray(11)))
        // Unknown version.
        assertNull(TorrentPresenceRecord.decode(requireNotNull("020200000000000003e8".dataFromHexString()) { "golden-vector hex must parse" }))
        // Unknown mode byte.
        assertNull(TorrentPresenceRecord.decode(requireNotNull("010900000000000003e8".dataFromHexString()) { "golden-vector hex must parse" }))
    }

    @Test
    fun `presence item encoding matches golden vector and carries no mode`() {
        val item = TorrentPresenceItem.encode(1000L)
        assertEquals(TorrentPresenceItem.SIZE_BYTES, item.size)
        assertEquals("0100000000000003e8", item.toHexString())
        assertEquals(1000L, TorrentPresenceItem.decodeTimestamp(item))
        assertNull(TorrentPresenceItem.decodeTimestamp(ByteArray(9)))
        assertNull(TorrentPresenceItem.decodeTimestamp(requireNotNull("0200000000000003e8".dataFromHexString()) { "golden-vector hex must parse" }))
    }

    // MARK: - Publication gate (swarm tier)

    @Test
    fun `friend may be published a presence item under Full and Only Online`() {
        assertTrue(TorrentPresenceGate.mayPublishPresenceItem(true, PresenceVisibility.FULL))
        assertTrue(TorrentPresenceGate.mayPublishPresenceItem(true, PresenceVisibility.ONLY_ONLINE))
    }

    @Test
    fun `nothing is published under Hidden - for anyone`() {
        assertFalse(TorrentPresenceGate.mayPublishPresenceItem(true, PresenceVisibility.HIDDEN))
        assertFalse(TorrentPresenceGate.mayPublishPresenceItem(false, PresenceVisibility.HIDDEN))
    }

    @Test
    fun `nothing is ever published for a non-friend`() {
        assertFalse(TorrentPresenceGate.mayPublishPresenceItem(false, PresenceVisibility.FULL))
        assertFalse(TorrentPresenceGate.mayPublishPresenceItem(false, PresenceVisibility.ONLY_ONLINE))
    }

    // MARK: - Detail gate (in-band tier)

    @Test
    fun `friend under Full gets a detail record while fresh`() {
        val record = TorrentPresenceGate.detailRecordFor(
            otherIsFriend = true,
            visibility = PresenceVisibility.FULL,
            mode = TorrentPresenceMode.INTERNET,
            updatedAtMillis = freshAt,
            nowMillis = now
        )
        assertArrayEquals(
            TorrentPresenceRecord.encode(TorrentPresenceMode.INTERNET, freshAt),
            record
        )
    }

    @Test
    fun `detail record is withheld under Only Online even for friends`() {
        assertNull(
            TorrentPresenceGate.detailRecordFor(
                otherIsFriend = true,
                visibility = PresenceVisibility.ONLY_ONLINE,
                mode = TorrentPresenceMode.MESH,
                updatedAtMillis = freshAt,
                nowMillis = now
            )
        )
    }

    @Test
    fun `detail record is withheld from non-friends under every setting`() {
        for (visibility in PresenceVisibility.entries) {
            assertNull(
                TorrentPresenceGate.detailRecordFor(
                    otherIsFriend = false,
                    visibility = visibility,
                    mode = TorrentPresenceMode.INTERNET,
                    updatedAtMillis = freshAt,
                    nowMillis = now
                )
            )
        }
    }

    @Test
    fun `stale presence produces no detail record even for a friend under Full`() {
        assertNull(
            TorrentPresenceGate.detailRecordFor(
                otherIsFriend = true,
                visibility = PresenceVisibility.FULL,
                mode = TorrentPresenceMode.INTERNET,
                updatedAtMillis = staleAt,
                nowMillis = now
            )
        )
    }

    @Test
    fun `item freshness follows the Phase 2 window`() {
        assertTrue(TorrentPresenceGate.isItemFresh(freshAt, now))
        assertFalse(TorrentPresenceGate.isItemFresh(staleAt, now))
        assertFalse(TorrentPresenceGate.isItemFresh(0L, now))
    }
}
