package com.bitchat.android.torrent

import com.bitchat.android.contacts.PresenceDetail
import com.bitchat.android.contacts.PresenceSharing
import com.bitchat.android.contacts.PresenceVisibility
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Presence over the torrent lane (Phase 3, docs/PHASE3.md §6).
 *
 * Two tiers, both pairwise, both decided by the Phase 2 policy gate —
 * this file contains no policy of its own:
 *
 * - The **swarm tier** is a BEP 44 presence item whose value is only a
 *   version and a timestamp (proof of liveness, encoded by
 *   [TorrentPresenceItem]). It carries no mode, so it may be published
 *   whenever the gate grants a friend at least online/offline — and
 *   never otherwise, and never for a non-friend (a non-friend has no
 *   pairwise target to look up in the first place).
 * - The **detail tier** is [TorrentPresenceRecord]: the mode itself,
 *   emitted only when the gate returns [PresenceDetail.FULL] for a
 *   fresh snapshot, and only ever sent inside an established Noise
 *   session. The record is a wire encoding, not a channel — nothing in
 *   this file can put it on the swarm.
 */

/** The mode half of a presence record. Wire values are part of the format. */
enum class TorrentPresenceMode(val wireValue: Int) {
    MESH(1),
    INTERNET(2);

    companion object {
        fun fromWireValue(value: Int): TorrentPresenceMode? =
            entries.firstOrNull { it.wireValue == value }
    }
}

/**
 * The in-band detail record: exactly 10 bytes —
 * `[version:1][mode:1][timestampMillis:8, big-endian]`.
 * Golden-vector pinned in TorrentPresenceTest.
 */
object TorrentPresenceRecord {

    const val VERSION: Byte = 1
    const val SIZE_BYTES: Int = 10

    fun encode(mode: TorrentPresenceMode, timestampMillis: Long): ByteArray {
        val buffer = ByteBuffer.allocate(SIZE_BYTES).order(ByteOrder.BIG_ENDIAN)
        buffer.put(VERSION)
        buffer.put(mode.wireValue.toByte())
        buffer.putLong(timestampMillis)
        return buffer.array()
    }

    /** Decode, or null on any malformed input — fail closed, never guess. */
    fun decode(data: ByteArray): Pair<TorrentPresenceMode, Long>? {
        if (data.size != SIZE_BYTES || data[0] != VERSION) return null
        val mode = TorrentPresenceMode.fromWireValue(data[1].toInt()) ?: return null
        val timestamp = ByteBuffer.wrap(data, 2, 8).order(ByteOrder.BIG_ENDIAN).long
        return mode to timestamp
    }
}

/**
 * The swarm-tier presence item value: exactly 9 bytes —
 * `[version:1][timestampMillis:8, big-endian]`. Deliberately contains
 * nothing else: no mode, no nickname, no endpoint. Anyone who can
 * compute the pairwise target already knows whose liveness this is;
 * everyone else learns nothing from the value.
 */
object TorrentPresenceItem {

    const val VERSION: Byte = 1
    const val SIZE_BYTES: Int = 9

    fun encode(timestampMillis: Long): ByteArray {
        val buffer = ByteBuffer.allocate(SIZE_BYTES).order(ByteOrder.BIG_ENDIAN)
        buffer.put(VERSION)
        buffer.putLong(timestampMillis)
        return buffer.array()
    }

    /** The item's timestamp, or null on any malformed input. */
    fun decodeTimestamp(data: ByteArray): Long? {
        if (data.size != SIZE_BYTES || data[0] != VERSION) return null
        return ByteBuffer.wrap(data, 1, 8).order(ByteOrder.BIG_ENDIAN).long
    }
}

/**
 * The gate between [PresenceSharing] and the lane. Every function
 * delegates to the Phase 2 table; this object exists so the lane has
 * exactly one place to ask, and so the answers are unit-testable
 * without a swarm.
 */
object TorrentPresenceGate {

    /**
     * May a presence item be published where [otherIsFriend] can read
     * it? Only for an accepted friend, and only when the owner's
     * setting grants that friend at least online/offline — under
     * [PresenceVisibility.HIDDEN] the gate returns
     * [PresenceDetail.NONE] and nothing is published.
     */
    fun mayPublishPresenceItem(
        otherIsFriend: Boolean,
        visibility: PresenceVisibility
    ): Boolean {
        if (!otherIsFriend) return false
        return PresenceSharing.detailFor(otherIsFriend, visibility) != PresenceDetail.NONE
    }

    /**
     * The detail record to send inside the Noise session, or null.
     * Emitted only when the gate grants [PresenceDetail.FULL] **and**
     * the snapshot is fresh — a stale mode is never shared, per the
     * Phase 2 freshness rule.
     */
    fun detailRecordFor(
        otherIsFriend: Boolean,
        visibility: PresenceVisibility,
        mode: TorrentPresenceMode,
        updatedAtMillis: Long,
        nowMillis: Long
    ): ByteArray? {
        if (PresenceSharing.detailFor(otherIsFriend, visibility) != PresenceDetail.FULL) {
            return null
        }
        if (!PresenceSharing.isFresh(updatedAtMillis, nowMillis)) {
            return null
        }
        return TorrentPresenceRecord.encode(mode, updatedAtMillis)
    }

    /**
     * May [timestampMillis] from a peer's presence item still count as
     * online at [nowMillis]? Freshness is the Phase 2 window, applied
     * before any display decision — a stale item degrades to offline.
     */
    fun isItemFresh(timestampMillis: Long, nowMillis: Long): Boolean =
        PresenceSharing.isFresh(timestampMillis, nowMillis)
}
