package com.bitchat.android.contacts

/**
 * The list logic behind the Requests screen: which relations each list
 * shows, in which order, and what its buttons do — kept off the
 * composable so the whole mapping is unit-testable on the JVM.
 *
 * Display order is newest first (the gate's records carry the last
 * change time), with the handle as a stable tie-break so the order
 * never depends on store iteration order.
 *
 * Accept and decline delegate straight to [FriendGate]. Decline is the
 * gate's silent kind: the relation returns to NONE locally and nothing
 * is signalled to the sender — the screen's copy must never promise
 * otherwise.
 */
class FriendRequestsModel(private val gate: FriendGate) {

    /** People waiting for my answer, newest first. */
    fun incoming(): List<FriendRelation> = gate.incomingRequests().sortedForDisplay()

    /** People I asked who have not answered yet, newest first. */
    fun outgoing(): List<FriendRelation> = gate.outgoingRequests().sortedForDisplay()

    /** How many people are waiting for my answer (the doorway badge). */
    fun incomingCount(): Int = gate.incomingRequests().size

    /** Accept a waiting request: the relation becomes FRIENDS. */
    fun accept(handle: String): Boolean = gate.acceptRequest(handle)

    /** Decline a waiting request: locally back to no relation, silently. */
    fun decline(handle: String): Boolean = gate.declineRequest(handle)

    private fun List<FriendRelation>.sortedForDisplay(): List<FriendRelation> =
        sortedWith(
            compareByDescending<FriendRelation> { it.updatedAtMillis }.thenBy { it.handle }
        )
}
