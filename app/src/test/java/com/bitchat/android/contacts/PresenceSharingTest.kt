package com.bitchat.android.contacts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The presence-sharing table, locked by the product owner: friends see
 * the full detail by default, strangers only ever see online/offline,
 * and hiding is reciprocal — one table deciding both directions.
 */
class PresenceSharingTest {

    @Test
    fun fullVisibility_friendGetsFullDetail() {
        assertEquals(
            PresenceDetail.FULL,
            PresenceSharing.detailFor(otherIsFriend = true, PresenceVisibility.FULL)
        )
    }

    @Test
    fun fullVisibility_strangerGetsOnlineOnlyNeverTheMode() {
        assertEquals(
            PresenceDetail.ONLINE_ONLY,
            PresenceSharing.detailFor(otherIsFriend = false, PresenceVisibility.FULL)
        )
    }

    @Test
    fun onlyOnline_friendAndStrangerAlikeGetOnlineOnly() {
        assertEquals(
            PresenceDetail.ONLINE_ONLY,
            PresenceSharing.detailFor(otherIsFriend = true, PresenceVisibility.ONLY_ONLINE)
        )
        assertEquals(
            PresenceDetail.ONLINE_ONLY,
            PresenceSharing.detailFor(otherIsFriend = false, PresenceVisibility.ONLY_ONLINE)
        )
    }

    @Test
    fun hidden_nobodyGetsAnything() {
        assertEquals(
            PresenceDetail.NONE,
            PresenceSharing.detailFor(otherIsFriend = true, PresenceVisibility.HIDDEN)
        )
        assertEquals(
            PresenceDetail.NONE,
            PresenceSharing.detailFor(otherIsFriend = false, PresenceVisibility.HIDDEN)
        )
    }

    @Test
    fun freshness_windowEdges() {
        val t0 = 1_000_000L
        assertTrue(PresenceSharing.isFresh(t0, t0))
        assertTrue(PresenceSharing.isFresh(t0, t0 + PresenceSharing.FRESH_WINDOW_MS))
        assertFalse(PresenceSharing.isFresh(t0, t0 + PresenceSharing.FRESH_WINDOW_MS + 1))
    }

    @Test
    fun freshness_unknownOrFutureTimestampsAreNotFresh() {
        val t0 = 1_000_000L
        assertFalse(PresenceSharing.isFresh(0L, t0))
        assertFalse(PresenceSharing.isFresh(t0 + 1, t0))
    }
}
