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
 *
 * The fingerprint fields are the handle's trust memory (see
 * docs/IDENTITY_PINNING.md): [pinnedFingerprint] is the key this handle
 * was pinned to when the friendship formed, [pendingFingerprint] is a
 * different key seen since that the user has not accepted, and
 * [lastSeenFingerprint] is the most recent key observed for the handle
 * in any state. They deliberately survive relation changes — removing a
 * friend or declining a request does not erase the pin, so a handle
 * that comes back wearing a different key is recognised as changed
 * instead of looking like a first contact. Only the panic wipe (which
 * deletes the whole store) forgets them.
 */
data class FriendRelation(
    /** Normalized remote handle (lowercase, no "@"). */
    val handle: String,
    val state: State,
    /** Local-only block flag. Never signalled to the other side. */
    val blocked: Boolean = false,
    /** Last change, epoch milliseconds. */
    val updatedAtMillis: Long,
    /** The fingerprint pinned to this handle, or null before first pin. */
    val pinnedFingerprint: String? = null,
    /**
     * A fingerprint that differs from the pin, seen but not accepted.
     * Non-null is the unacknowledged-change state: warn until the user
     * re-pins. Never written by an observation over the pin itself.
     */
    val pendingFingerprint: String? = null,
    /** The most recent fingerprint observed for this handle, any state. */
    val lastSeenFingerprint: String? = null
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
