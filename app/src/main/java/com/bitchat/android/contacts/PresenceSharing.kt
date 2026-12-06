package com.bitchat.android.contacts

/**
 * Presence sharing — the BitsMsg transparency model, locked by the
 * product owner (2026-12-02/03):
 *
 * Presence has exactly two modes — Mesh and Internet — plus offline.
 * What varies is not the modes but how much of that fact a given person
 * may learn about you, and (reciprocally) how much of it you may see
 * about them:
 *
 * - [PresenceVisibility.FULL] — the default. Friends see the full detail
 *   (online, and which mode reaches you). Everyone else — strangers,
 *   people whose requests are still waiting, people you have never
 *   met — sees only that you are online or offline. No mode, ever:
 *   a stranger gets an anonymous online light, not a route map.
 * - [PresenceVisibility.ONLY_ONLINE] — nobody sees your mode, friends
 *   included; everyone sees online/offline only.
 * - [PresenceVisibility.HIDDEN] — you share nothing: you read as
 *   offline to everyone, friends included.
 *
 * Hiding is reciprocal: the same table decides what you may see of a
 * peer. If you will not show your mode, the app does not show you
 * theirs; if you hide completely, you see nobody's presence either.
 * One table, both directions — that symmetry is the whole point, so
 * [PresenceSharing.detailFor] is the only function and it is used for
 * both what leaves this device and what this device displays.
 *
 * The mode detail itself, when it is shared with a friend at all, is
 * shared only over the encrypted friend channel (the Noise session to
 * that friend's key) — never in a broadcast a stranger can read. This
 * object is the policy gate for that rule: anything that publishes or
 * renders presence resolves its detail through here first.
 *
 * Freshness: a presence fact is only worth sharing while it is fresh.
 * A snapshot older than [PresenceSharing.FRESH_WINDOW_MS] degrades to
 * offline before any detail decision — a stale "online via Internet"
 * is a lie in both directions, so it is never shared and never shown.
 *
 * Pure Kotlin with no Android dependencies, beside [FriendGate], so
 * every rule is unit-testable on the JVM and the wear mirror (which
 * compiles the contacts package) needs nothing extra.
 */

/** The owner's own presence-sharing choice: exactly three steps. */
enum class PresenceVisibility {
    /** Friends get the mode detail; everyone else gets online/offline. */
    FULL,

    /** Nobody gets the mode detail; everyone gets online/offline. */
    ONLY_ONLINE,

    /** Nobody gets anything; the owner reads as offline to everyone. */
    HIDDEN
}

/** How much presence detail one person may learn about another. */
enum class PresenceDetail {
    /** Online/offline AND the mode (Mesh / Internet). Friends only. */
    FULL,

    /** Online/offline only — the mode is never named. */
    ONLINE_ONLY,

    /** Nothing at all: the person reads as offline. */
    NONE
}

object PresenceSharing {

    /**
     * How old a presence snapshot may be before it stops counting as
     * presence at all. Two minutes: long enough for a mesh announce
     * cycle or a relay round-trip, short enough that "online" still
     * means "reachable now", which is the only claim presence makes.
     */
    const val FRESH_WINDOW_MS: Long = 120_000L

    /**
     * The one table. [otherIsFriend] is the *viewer's* relation to the
     * person whose presence it is, from the [FriendGate]: an accepted,
     * unblocked friend — every other relation (stranger, asked, asking,
     * blocked) is a stranger here, fail-closed.
     *
     * Used in both directions: what a viewer may learn about the owner
     * (pass the viewer's friendship with the owner), and what the owner
     * may see of a peer (pass the peer's friendship with the owner) —
     * reciprocity by construction, not by a second table drifting apart.
     */
    fun detailFor(otherIsFriend: Boolean, visibility: PresenceVisibility): PresenceDetail =
        when (visibility) {
            PresenceVisibility.FULL ->
                if (otherIsFriend) PresenceDetail.FULL else PresenceDetail.ONLINE_ONLY
            PresenceVisibility.ONLY_ONLINE -> PresenceDetail.ONLINE_ONLY
            PresenceVisibility.HIDDEN -> PresenceDetail.NONE
        }

    /** True while a presence snapshot taken at [updatedAtMillis] is still fresh at [nowMillis]. */
    fun isFresh(updatedAtMillis: Long, nowMillis: Long): Boolean =
        updatedAtMillis > 0L && nowMillis - updatedAtMillis in 0..FRESH_WINDOW_MS
}
