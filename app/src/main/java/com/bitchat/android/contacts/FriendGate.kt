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
 *
 * Fingerprint pinning (trust on first use — docs/IDENTITY_PINNING.md)
 * rides on the same records: a handle is only a signed claim, so the
 * fingerprint seen when a friendship forms is pinned to the handle,
 * later sightings are compared against the pin, and a different
 * fingerprint is held as a pending change — never a silent re-pin —
 * until the user accepts it through [acceptChangedFingerprint].
 * Callers that know the peer's fingerprint pass it to the transition
 * methods; sightings at any other time go through [observeFingerprint].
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
    fun sendRequest(rawHandle: String, fingerprint: String? = null): SendResult {
        val handle = HandleRules.normalize(rawHandle)
        HandleRules.errorFor(handle)?.let { return SendResult.Invalid(it) }
        if (isOwn(handle)) return SendResult.OwnHandle

        val current = relationFor(handle)
        if (current.blocked) return SendResult.BlockedByMe
        val fp = Fingerprints.normalize(fingerprint)
        return when (current.state) {
            FriendRelation.State.NONE -> {
                save(current, FriendRelation.State.REQUEST_SENT)
                applyObservation(handle, fp)
                SendResult.Sent
            }
            FriendRelation.State.REQUEST_SENT -> SendResult.AlreadySent
            FriendRelation.State.REQUEST_RECEIVED -> {
                // They already asked me: asking back accepts, both ways at once.
                save(current, FriendRelation.State.FRIENDS)
                applyObservation(handle, fp)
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
    fun receiveRequest(rawHandle: String, fingerprint: String? = null): ReceiveResult {
        val handle = HandleRules.normalize(rawHandle)
        if (HandleRules.errorFor(handle) != null) return ReceiveResult.SilentlyIgnored
        if (isOwn(handle)) return ReceiveResult.SilentlyIgnored

        val current = store.get(handle)
        if (current?.blocked == true) return ReceiveResult.SilentlyIgnored
        val relation = current ?: FriendRelation.none(handle, clock())
        val fp = Fingerprints.normalize(fingerprint)
        return when (relation.state) {
            FriendRelation.State.NONE -> {
                save(relation, FriendRelation.State.REQUEST_RECEIVED)
                applyObservation(handle, fp)
                ReceiveResult.Recorded
            }
            FriendRelation.State.REQUEST_SENT -> {
                // I already asked them: their request answers mine.
                save(relation, FriendRelation.State.FRIENDS)
                applyObservation(handle, fp)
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
    fun receiveAcceptance(rawHandle: String, fingerprint: String? = null): Boolean {
        val current = relationFor(rawHandle)
        if (current.blocked) return false
        if (current.state != FriendRelation.State.REQUEST_SENT) return false
        save(current, FriendRelation.State.FRIENDS)
        applyObservation(
            current.handle,
            Fingerprints.normalize(fingerprint) ?: current.lastSeenFingerprint
        )
        return true
    }

    /** Accept a waiting incoming request. False when there is none to accept. */
    fun acceptRequest(rawHandle: String, fingerprint: String? = null): Boolean {
        val current = relationFor(rawHandle)
        if (current.blocked) return false
        if (current.state != FriendRelation.State.REQUEST_RECEIVED) return false
        save(current, FriendRelation.State.FRIENDS)
        applyObservation(
            current.handle,
            Fingerprints.normalize(fingerprint) ?: current.lastSeenFingerprint
        )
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

    // -- Fingerprint pinning (trust on first use) ----------------------

    /** True when any record exists for [rawHandle], in any state. */
    fun hasRecord(rawHandle: String): Boolean =
        store.get(HandleRules.normalize(rawHandle)) != null

    /** The fingerprint pinned to [rawHandle], or null before any pin. */
    fun pinnedFingerprint(rawHandle: String): String? =
        store.get(HandleRules.normalize(rawHandle))?.pinnedFingerprint

    /** The unaccepted differing fingerprint for [rawHandle], if any. */
    fun pendingFingerprint(rawHandle: String): String? =
        store.get(HandleRules.normalize(rawHandle))?.pendingFingerprint

    /**
     * The stored trust state for [rawHandle], read-only: an
     * unacknowledged change outranks everything, a pin reads
     * [FingerprintTrust.MATCH], a record without a pin reads
     * [FingerprintTrust.UNPINNED], and no record (or a blocked handle,
     * whose trust is moot) reads [FingerprintTrust.UNKNOWN].
     */
    fun fingerprintTrust(rawHandle: String): FingerprintTrust {
        val current = store.get(HandleRules.normalize(rawHandle))
            ?: return FingerprintTrust.UNKNOWN
        if (current.blocked) return FingerprintTrust.UNKNOWN
        if (current.pendingFingerprint != null) return FingerprintTrust.CHANGED
        return if (current.pinnedFingerprint != null) {
            FingerprintTrust.MATCH
        } else {
            FingerprintTrust.UNPINNED
        }
    }

    /**
     * The trust state when [observedFingerprint] is what is seen now —
     * a pure comparison against the stored record; nothing is recorded.
     * Surfaces that merely render state use this; surfaces that are
     * genuinely looking at the peer use [observeFingerprint] so the
     * sighting is remembered.
     */
    fun fingerprintTrust(rawHandle: String, observedFingerprint: String?): FingerprintTrust {
        val base = fingerprintTrust(rawHandle)
        if (base == FingerprintTrust.UNKNOWN || base == FingerprintTrust.CHANGED) return base
        val fp = Fingerprints.normalize(observedFingerprint) ?: return base
        val pin = pinnedFingerprint(rawHandle) ?: return FingerprintTrust.UNPINNED
        return if (fp == pin) FingerprintTrust.MATCH else FingerprintTrust.CHANGED
    }

    /**
     * Record a sighting of [rawHandle] presenting [fingerprint], and
     * return the trust state that results. The sighting updates the
     * last-seen fingerprint; for a friend with no pin yet it becomes
     * the pin (first use); against an existing pin, a match clears any
     * pending change and a difference is held as the pending change —
     * the pin itself never moves here. Unknown handles record nothing:
     * merely seeing a stranger nearby must not create records.
     */
    fun observeFingerprint(rawHandle: String, fingerprint: String?): FingerprintTrust {
        val handle = HandleRules.normalize(rawHandle)
        val current = store.get(handle) ?: return FingerprintTrust.UNKNOWN
        if (current.blocked) return FingerprintTrust.UNKNOWN
        applyObservation(handle, Fingerprints.normalize(fingerprint))
        return fingerprintTrust(handle)
    }

    /**
     * The user's verdict after verifying out-of-band: the pending
     * fingerprint becomes the pin. This is the ONLY way a pin changes
     * once set. False when there is no pending change to accept.
     */
    fun acceptChangedFingerprint(rawHandle: String): Boolean {
        val handle = HandleRules.normalize(rawHandle)
        val current = store.get(handle) ?: return false
        val pending = current.pendingFingerprint ?: return false
        store.put(
            current.copy(
                pinnedFingerprint = pending,
                pendingFingerprint = null,
                lastSeenFingerprint = pending
            )
        )
        return true
    }

    /**
     * Fold one normalized fingerprint sighting into the record for
     * [handle]: last-seen always follows; a friend with no pin is
     * pinned to the sighting; a sighting of the pinned key clears a
     * pending change; any other sighting becomes (or replaces) the
     * pending change. Writes only when something actually changed, and
     * never bumps the relation's updated-at — a sighting is not a
     * relation change, and the request lists sort by relation change.
     */
    private fun applyObservation(handle: String, normalizedFingerprint: String?) {
        val fp = normalizedFingerprint ?: return
        val current = store.get(handle) ?: return
        var updated = current
        if (updated.lastSeenFingerprint != fp) {
            updated = updated.copy(lastSeenFingerprint = fp)
        }
        val pin = updated.pinnedFingerprint
        when {
            pin == null -> {
                if (updated.state == FriendRelation.State.FRIENDS) {
                    updated = updated.copy(pinnedFingerprint = fp)
                }
            }
            fp == pin -> {
                if (updated.pendingFingerprint != null) {
                    updated = updated.copy(pendingFingerprint = null)
                }
            }
            else -> {
                if (updated.pendingFingerprint != fp) {
                    updated = updated.copy(pendingFingerprint = fp)
                }
            }
        }
        if (updated != current) store.put(updated)
    }

    private fun isOwn(normalizedHandle: String): Boolean =
        ownHandle()?.let { HandleRules.normalize(it) == normalizedHandle } == true

    private fun save(current: FriendRelation, newState: FriendRelation.State) {
        store.put(current.copy(state = newState, updatedAtMillis = clock()))
    }
}
