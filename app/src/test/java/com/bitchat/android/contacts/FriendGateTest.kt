package com.bitchat.android.contacts

import com.bitchat.android.identity.HandleRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FriendGateTest {

    private fun gate(own: String, store: FriendStore = InMemoryFriendStore()): FriendGate =
        FriendGate(store, ownHandle = { own }, clock = { 1_000L })

    @Test
    fun `happy path - request, accept, friends, messaging opens`() {
        val mina = gate("mina7")
        val rafi = gate("rafi2")

        // No relation: the messaging gate is closed, both ways.
        assertEquals(FriendRelation.State.NONE, mina.stateFor("rafi2"))
        assertFalse(mina.canMessage("rafi2"))
        assertFalse(rafi.canMessage("mina7"))

        // Mina asks. Her side waits; nothing is open yet.
        assertEquals(FriendGate.SendResult.Sent, mina.sendRequest("rafi2"))
        assertEquals(FriendRelation.State.REQUEST_SENT, mina.stateFor("rafi2"))
        assertFalse(mina.canMessage("rafi2"))

        // The request arrives with Rafi. His side waits for his answer.
        assertEquals(FriendGate.ReceiveResult.Recorded, rafi.receiveRequest("mina7"))
        assertEquals(FriendRelation.State.REQUEST_RECEIVED, rafi.stateFor("mina7"))
        assertEquals(listOf("mina7"), rafi.incomingRequests().map { it.handle })
        assertFalse(rafi.canMessage("mina7"))

        // Rafi accepts: his side is friends, and the acceptance reaching
        // Mina completes her side too.
        assertTrue(rafi.acceptRequest("mina7"))
        assertEquals(FriendRelation.State.FRIENDS, rafi.stateFor("mina7"))
        assertTrue(mina.receiveAcceptance("rafi2"))
        assertEquals(FriendRelation.State.FRIENDS, mina.stateFor("rafi2"))

        // Only now may messages flow.
        assertTrue(mina.canMessage("rafi2"))
        assertTrue(rafi.canMessage("mina7"))
        assertEquals(listOf("rafi2"), mina.friends().map { it.handle })
    }

    @Test
    fun `decline returns to no relation and the gate stays closed`() {
        val rafi = gate("rafi2")
        assertEquals(FriendGate.ReceiveResult.Recorded, rafi.receiveRequest("mina7"))

        assertTrue(rafi.declineRequest("mina7"))
        assertEquals(FriendRelation.State.NONE, rafi.stateFor("mina7"))
        assertFalse(rafi.canMessage("mina7"))
        assertTrue(rafi.incomingRequests().isEmpty())

        // Nothing left to accept or decline a second time.
        assertFalse(rafi.acceptRequest("mina7"))
        assertFalse(rafi.declineRequest("mina7"))
    }

    @Test
    fun `a request to my own handle is rejected`() {
        val mina = gate("mina7")
        assertEquals(FriendGate.SendResult.OwnHandle, mina.sendRequest("mina7"))
        // Normalization applies first: case and "@" do not sneak past.
        assertEquals(FriendGate.SendResult.OwnHandle, mina.sendRequest("@Mina7"))
        assertEquals(FriendRelation.State.NONE, mina.stateFor("mina7"))
        // And a "request" arriving from myself is dropped silently.
        assertEquals(FriendGate.ReceiveResult.SilentlyIgnored, mina.receiveRequest("mina7"))
    }

    @Test
    fun `an invalid handle is rejected and records nothing`() {
        val mina = gate("mina7")
        assertEquals(
            FriendGate.SendResult.Invalid(HandleRules.Error.NO_NUMBER),
            mina.sendRequest("pobitra")
        )
        assertEquals(
            FriendGate.SendResult.Invalid(HandleRules.Error.INVALID_CHARACTERS),
            mina.sendRequest("bad handle!")
        )
        assertEquals(FriendRelation.State.NONE, mina.stateFor("pobitra"))
        assertTrue(mina.outgoingRequests().isEmpty())
        // A malformed incoming request is dropped silently too.
        assertEquals(FriendGate.ReceiveResult.SilentlyIgnored, mina.receiveRequest("bad handle!"))
    }

    @Test
    fun `a blocked sender's request is silently ignored`() {
        val rafi = gate("rafi2")
        rafi.block("mina7")

        assertEquals(FriendGate.ReceiveResult.SilentlyIgnored, rafi.receiveRequest("mina7"))
        // No pending request, no relation — as if it never arrived.
        assertEquals(FriendRelation.State.NONE, rafi.stateFor("mina7"))
        assertTrue(rafi.incomingRequests().isEmpty())
        assertFalse(rafi.canMessage("mina7"))
        // The block itself is of course still in force locally.
        assertTrue(rafi.isBlocked("mina7"))
    }

    @Test
    fun `blocking a friend ends the friendship silently`() {
        val mina = gate("mina7")
        val rafi = gate("rafi2")
        mina.sendRequest("rafi2")
        rafi.receiveRequest("mina7")
        rafi.acceptRequest("mina7")
        mina.receiveAcceptance("rafi2")
        assertTrue(mina.canMessage("rafi2"))

        mina.block("rafi2")
        assertEquals(FriendRelation.State.NONE, mina.stateFor("rafi2"))
        assertFalse(mina.canMessage("rafi2"))
        assertTrue(mina.isBlocked("rafi2"))

        // Unblocking restores nothing — the friendship is gone, and an
        // acceptance arriving late cannot resurrect it.
        mina.unblock("rafi2")
        assertFalse(mina.isBlocked("rafi2"))
        assertEquals(FriendRelation.State.NONE, mina.stateFor("rafi2"))
        assertFalse(mina.receiveAcceptance("rafi2"))
    }

    @Test
    fun `sending to someone I blocked is refused until I unblock`() {
        val mina = gate("mina7")
        mina.block("rafi2")
        assertEquals(FriendGate.SendResult.BlockedByMe, mina.sendRequest("rafi2"))
        mina.unblock("rafi2")
        assertEquals(FriendGate.SendResult.Sent, mina.sendRequest("rafi2"))
    }

    @Test
    fun `duplicate requests are idempotent on both sides`() {
        val mina = gate("mina7")
        assertEquals(FriendGate.SendResult.Sent, mina.sendRequest("rafi2"))
        assertEquals(FriendGate.SendResult.AlreadySent, mina.sendRequest("rafi2"))
        assertEquals(FriendRelation.State.REQUEST_SENT, mina.stateFor("rafi2"))

        val rafi = gate("rafi2")
        assertEquals(FriendGate.ReceiveResult.Recorded, rafi.receiveRequest("mina7"))
        assertEquals(FriendGate.ReceiveResult.AlreadyPending, rafi.receiveRequest("mina7"))
        assertEquals(1, rafi.incomingRequests().size)
    }

    @Test
    fun `asking each other at the same time makes both sides friends`() {
        val mina = gate("mina7")
        val rafi = gate("rafi2")
        mina.sendRequest("rafi2")
        rafi.sendRequest("mina7")

        // Each side's outstanding request meets the other's incoming one.
        assertEquals(FriendGate.ReceiveResult.AcceptedMutual, mina.receiveRequest("rafi2"))
        assertEquals(FriendGate.ReceiveResult.AcceptedMutual, rafi.receiveRequest("mina7"))
        assertTrue(mina.canMessage("rafi2"))
        assertTrue(rafi.canMessage("mina7"))
    }

    @Test
    fun `sending back to a waiting request accepts it`() {
        val rafi = gate("rafi2")
        rafi.receiveRequest("mina7")
        assertEquals(FriendGate.SendResult.AcceptedMutual, rafi.sendRequest("mina7"))
        assertEquals(FriendRelation.State.FRIENDS, rafi.stateFor("mina7"))
        assertTrue(rafi.canMessage("mina7"))
    }

    @Test
    fun `an outstanding request can be cancelled`() {
        val mina = gate("mina7")
        mina.sendRequest("rafi2")
        assertTrue(mina.cancelRequest("rafi2"))
        assertEquals(FriendRelation.State.NONE, mina.stateFor("rafi2"))
        assertTrue(mina.outgoingRequests().isEmpty())
        assertFalse(mina.cancelRequest("rafi2"))
        // A late acceptance for a cancelled request does nothing.
        assertFalse(mina.receiveAcceptance("rafi2"))
    }

    @Test
    fun `messaging gate is closed in every state except friends`() {
        val mina = gate("mina7")
        assertFalse(mina.canMessage("rafi2")) // NONE

        mina.sendRequest("rafi2")
        assertFalse(mina.canMessage("rafi2")) // REQUEST_SENT

        val rafi = gate("rafi2")
        rafi.receiveRequest("mina7")
        assertFalse(rafi.canMessage("mina7")) // REQUEST_RECEIVED

        rafi.acceptRequest("mina7")
        mina.receiveAcceptance("rafi2")
        assertTrue(mina.canMessage("rafi2")) // FRIENDS

        assertTrue(mina.removeFriend("rafi2"))
        assertFalse(mina.canMessage("rafi2")) // back to NONE
    }
}
