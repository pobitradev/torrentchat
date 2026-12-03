package com.bitchat.android.contacts

import com.bitchat.android.identity.HandleRules

/**
 * The BitsMsg friend-request gate — the Keet model, locked by the
 * product owner (2026-12-01/02):
 *
 * - NO cold messages. A person is found by their exact @handle, asked,
 *   and only after they accept can any message flow.
 * - There is no directory: nothing here enumerates or searches handles,
 *   so there is nothing to harvest.
 * - Block is local and silent: the blocked side is never told, and
 *   their requests are dropped without even a local record.
 *
 * The state machine per remote handle:
 *
 *   NONE --sendRequest--> REQUEST_SENT --(they accept / ask back)--> FRIENDS
 *   NONE --receiveRequest--> REQUEST_RECEIVED --accept--> FRIENDS
 *   REQUEST_RECEIVED --decline--> NONE
 *   REQUEST_SENT --cancel--> NONE
 *   FRIENDS --removeFriend--> NONE
 *   any state --block--> NONE + blocked (their requests silently dropped)
 *
 * Pure Kotlin with no Android dependencies: the own handle arrives
 * through [ownHandle] (wired to the device's handle claim in a later
 * slice) and persistence through [FriendStore], so every rule is
 * unit-testable on the JVM today.
 */
class FriendGate(
    private val store: FriendStore,
    private val ownHandle: () -> String?,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {

    sealed interface SendResult {
        /** Request recorded; we are now waiting for their answer. */
        data object Sent : SendResult

        /** They had already asked us — sending back is the acceptance. */
        data object AcceptedMutual : SendResult

        /** A request to this handle is already outstanding. */
        data object AlreadySent : SendResult

        data object AlreadyFriends : SendResult

        /** The handle breaks the @handle rules; nothing was recorded. */
        data class Invalid(val error: HandleRules.Error) : SendResult

        /** You cannot send a friend request to your own handle. */
        data object OwnHandle : SendResult

        /** I have blocked this handle; unblock before asking them. */
        data object BlockedByMe : SendResult
    }

    sealed interface ReceiveResult {
        /** Their request is recorded; it is now waiting for my answer. */
        data object Recorded : ReceiveResult

        /** I had already asked them — their request is the acceptance. */
        data object AcceptedMutual : ReceiveResult

        /** The same request was already waiting for my answer. */
        data object AlreadyPending : ReceiveResult

        data object AlreadyFriends : ReceiveResult

        /**
         * Dropped without a trace — the sender is blocked here, or the
         * "request" names this device itself or a handle that breaks
         * the rules. Nothing is recorded and nothing is signalled back:
         * silence is the whole point.
         */
        data object SilentlyIgnored : ReceiveResult
    }

    /** The current relation with [rawHandle] (NONE when never recorded). */
    fun relationFor(rawHandle: String): FriendRelation {
        val handle = HandleRules.normalize(rawHandle)
        return store.get(handle) ?: FriendRelation.none(handle, clock())
    }

    fun stateFor(rawHandle: String): FriendRelation.State = relationFor(rawHandle).state

    fun isBlocked(rawHandle: String): Boolean = relationFor(rawHandle).blocked

    /**
     * The messaging gate: messages may flow only with an accepted
     * friend who is not blocked. Every other state — unknown, asked,
     * asking, declined, blocked — is closed, with no exceptions.
     */
    fun canMessage(rawHandle: String): Boolean {
        val relation = relationFor(rawHandle)
        return relation.state == FriendRelation.State.FRIENDS && !relation.blocked
    }

    /** Ask [rawHandle] to be friends. See [SendResult] for the outcomes. */
    fun sendRequest(rawHandle: String): SendResult {
        val handle = HandleRules.normalize(rawHandle)
        HandleRules.errorFor(handle)?.let { return SendResult.Invalid(it) }
        if (isOwn(handle)) return SendResult.OwnHandle

        val current = relationFor(handle)
        if (current.blocked) return SendResult.BlockedByMe
        return when (current.state) {
            FriendRelation.State.NONE -> {
                save(current, FriendRelation.State.REQUEST_SENT)
                SendResult.Sent
            }
            FriendRelation.State.REQUEST_SENT -> SendResult.AlreadySent
            FriendRelation.State.REQUEST_RECEIVED -> {
                // They already asked me: asking back accepts, both ways at once.
                save(current, FriendRelation.State.FRIENDS)
                SendResult.AcceptedMutual
            }
            FriendRelation.State.FRIENDS -> SendResult.AlreadyFriends
        }
    }

    /**
     * Record a friend request arriving from [rawHandle]. Transport is a
     * later slice; this is the entry point it will call. A blocked (or
     * malformed, or self) sender is dropped silently — [ReceiveResult.SilentlyIgnored]
     * and no record is created.
     */
    fun receiveRequest(rawHandle: String): ReceiveResult {
        val handle = HandleRules.normalize(rawHandle)
        if (HandleRules.errorFor(handle) != null) return ReceiveResult.SilentlyIgnored
        if (isOwn(handle)) return ReceiveResult.SilentlyIgnored

        val current = store.get(handle)
        if (current?.blocked == true) return ReceiveResult.SilentlyIgnored
        val relation = current ?: FriendRelation.none(handle, clock())
        return when (relation.state) {
            FriendRelation.State.NONE -> {
                save(relation, FriendRelation.State.REQUEST_RECEIVED)
                ReceiveResult.Recorded
            }
            FriendRelation.State.REQUEST_SENT -> {
                // I already asked them: their request answers mine.
                save(relation, FriendRelation.State.FRIENDS)
                ReceiveResult.AcceptedMutual
            }
            FriendRelation.State.REQUEST_RECEIVED -> ReceiveResult.AlreadyPending
            FriendRelation.State.FRIENDS -> ReceiveResult.AlreadyFriends
        }
    }

    /**
     * Record the other side accepting my outstanding request:
     * REQUEST_SENT becomes FRIENDS. This is the only way a sent request
     * completes — a decline is never signalled (silence again), so a
     * request nobody answers simply stays outstanding until cancelled.
     */
    fun receiveAcceptance(rawHandle: String): Boolean {
        val current = relationFor(rawHandle)
        if (current.blocked) return false
        if (current.state != FriendRelation.State.REQUEST_SENT) return false
        save(current, FriendRelation.State.FRIENDS)
        return true
    }

    /** Accept a waiting incoming request. False when there is none to accept. */
    fun acceptRequest(rawHandle: String): Boolean {
        val current = relationFor(rawHandle)
        if (current.blocked) return false
        if (current.state != FriendRelation.State.REQUEST_RECEIVED) return false
        save(current, FriendRelation.State.FRIENDS)
        return true
    }

    /** Decline a waiting incoming request, back to no relation. */
    fun declineRequest(rawHandle: String): Boolean {
        val current = relationFor(rawHandle)
        if (current.state != FriendRelation.State.REQUEST_RECEIVED) return false
        save(current, FriendRelation.State.NONE)
        return true
    }

    /** Withdraw my own outstanding request. */
    fun cancelRequest(rawHandle: String): Boolean {
        val current = relationFor(rawHandle)
        if (current.state != FriendRelation.State.REQUEST_SENT) return false
        save(current, FriendRelation.State.NONE)
        return true
    }

    /** End a friendship. Local act; nothing here notifies the other side. */
    fun removeFriend(rawHandle: String): Boolean {
        val current = relationFor(rawHandle)
        if (current.state != FriendRelation.State.FRIENDS) return false
        save(current, FriendRelation.State.NONE)
        return true
    }

    /**
     * Block [rawHandle]: any pending request or friendship ends, and
     * their future requests are silently dropped. Entirely local — the
     * other side sees nothing change and is told nothing.
     */
    fun block(rawHandle: String) {
        val handle = HandleRules.normalize(rawHandle)
        if (HandleRules.errorFor(handle) != null || isOwn(handle)) return
        val current = relationFor(handle)
        store.put(
            current.copy(
                state = FriendRelation.State.NONE,
                blocked = true,
                updatedAtMillis = clock()
            )
        )
    }

    /** Lift a block. The relation stays NONE — unblocking restores nothing. */
    fun unblock(rawHandle: String) {
        val handle = HandleRules.normalize(rawHandle)
        val current = store.get(handle) ?: return
        if (!current.blocked) return
        store.put(current.copy(blocked = false, updatedAtMillis = clock()))
    }

    fun friends(): List<FriendRelation> =
        store.all().filter { it.state == FriendRelation.State.FRIENDS && !it.blocked }

    fun incomingRequests(): List<FriendRelation> =
        store.all().filter { it.state == FriendRelation.State.REQUEST_RECEIVED && !it.blocked }

    fun outgoingRequests(): List<FriendRelation> =
        store.all().filter { it.state == FriendRelation.State.REQUEST_SENT && !it.blocked }

    private fun isOwn(normalizedHandle: String): Boolean =
        ownHandle()?.let { HandleRules.normalize(it) == normalizedHandle } == true

    private fun save(current: FriendRelation, newState: FriendRelation.State) {
        store.put(current.copy(state = newState, updatedAtMillis = clock()))
    }
}
