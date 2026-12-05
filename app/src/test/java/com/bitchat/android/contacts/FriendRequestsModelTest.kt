package com.bitchat.android.contacts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Requests screen's list logic: what each list shows, in which
 * order, and what its buttons do to the gate. Driven through a real
 * [FriendGate] over the in-memory store, with a hand-turned clock so
 * the ordering rules are exercised exactly.
 */
class FriendRequestsModelTest {

    private class Fixture {
        var now = 1_000L
        val gate = FriendGate(
            InMemoryFriendStore(),
            ownHandle = { "mina7" },
            clock = { now }
        )
        val model = FriendRequestsModel(gate)
    }

    @Test
    fun `incoming shows only waiting requests, newest first`() {
        val f = Fixture()
        f.gate.receiveRequest("rafi2")
        f.now = 2_000L
        f.gate.receiveRequest("tania3")
        f.now = 3_000L
        f.gate.receiveRequest("kamal4")
        // A friend and a sent request are not incoming requests.
        f.gate.sendRequest("nila8")
        f.gate.receiveRequest("zara5")
        f.gate.acceptRequest("zara5")

        assertEquals(
            listOf("kamal4", "tania3", "rafi2"),
            f.model.incoming().map { it.handle }
        )
        assertEquals(3, f.model.incomingCount())
    }

    @Test
    fun `incoming order is stable on equal timestamps`() {
        val f = Fixture()
        // Same clock for both: the handle breaks the tie, so the order
        // never depends on the store's iteration order.
        f.gate.receiveRequest("tania3")
        f.gate.receiveRequest("kamal4")

        assertEquals(
            listOf("kamal4", "tania3"),
            f.model.incoming().map { it.handle }
        )
    }

    @Test
    fun `outgoing shows only unanswered sent requests, newest first`() {
        val f = Fixture()
        f.gate.sendRequest("rafi2")
        f.now = 2_000L
        f.gate.sendRequest("tania3")
        // An answered request and an incoming one are not outgoing.
        f.gate.sendRequest("kamal4")
        f.gate.receiveAcceptance("kamal4")
        f.gate.receiveRequest("nila8")

        assertEquals(
            listOf("tania3", "rafi2"),
            f.model.outgoing().map { it.handle }
        )
    }

    @Test
    fun `accept moves the relation to friends and off the incoming list`() {
        val f = Fixture()
        f.gate.receiveRequest("rafi2")

        assertTrue(f.model.accept("rafi2"))
        assertEquals(FriendRelation.State.FRIENDS, f.gate.stateFor("rafi2"))
        assertTrue(f.gate.canMessage("rafi2"))
        assertTrue(f.model.incoming().isEmpty())
        assertEquals(0, f.model.incomingCount())
    }

    @Test
    fun `decline removes the request silently - no relation remains`() {
        val f = Fixture()
        f.gate.receiveRequest("rafi2")

        assertTrue(f.model.decline("rafi2"))
        // Back to no relation, gate closed, and nothing waiting.
        assertEquals(FriendRelation.State.NONE, f.gate.stateFor("rafi2"))
        assertFalse(f.gate.canMessage("rafi2"))
        assertTrue(f.model.incoming().isEmpty())

        // A second decline finds nothing to do.
        assertFalse(f.model.decline("rafi2"))
    }

    @Test
    fun `blocked senders never reach the incoming list`() {
        val f = Fixture()
        f.gate.block("spammer9")
        f.gate.receiveRequest("spammer9")

        assertTrue(f.model.incoming().isEmpty())
        assertEquals(0, f.model.incomingCount())
    }
}
