package com.bitchat.android.contacts

/**
 * One local friend-gate relation: where this device stands with one
 * remote @handle.
 *
 * The relation is keyed by the normalized @handle (see HandleRules) —
 * the handle is the address the user typed; the cryptographic keys stay
 * the real identity underneath, exactly as with the handle claim.
 *
 * [blocked] is deliberately a separate flag, not a state: blocking is a
 * purely local, silent act (the Keet model). The other side is never
 * told, their requests are dropped without a trace, and unblocking does
 * not resurrect whatever the relation was before the block.
 */
data class FriendRelation(
    /** Normalized remote handle (lowercase, no "@"). */
    val handle: String,
    val state: State,
    /** Local-only block flag. Never signalled to the other side. */
    val blocked: Boolean = false,
    /** Last change, epoch milliseconds. */
    val updatedAtMillis: Long
) {
    enum class State {
        /** No relation: never asked, declined, cancelled, removed, or blocked away. */
        NONE,

        /** I sent a friend request and am waiting for their answer. */
        REQUEST_SENT,

        /** They sent a friend request and are waiting for my answer. */
        REQUEST_RECEIVED,

        /** Both sides agreed. The only state in which messages may flow. */
        FRIENDS
    }

    companion object {
        /** The relation for a handle this device has never recorded. */
        fun none(handle: String, nowMillis: Long): FriendRelation =
            FriendRelation(handle, State.NONE, blocked = false, updatedAtMillis = nowMillis)
    }
}
