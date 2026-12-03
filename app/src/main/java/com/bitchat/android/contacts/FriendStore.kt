package com.bitchat.android.contacts

/**
 * Persistence seam for friend-gate relations.
 *
 * The gate ([FriendGate]) only ever talks to this interface, so the
 * state machine is fully testable today against [InMemoryFriendStore]
 * while the real storage wiring (alongside the identity preferences,
 * cleared by the same panic wipe) lands in a later slice without the
 * gate changing.
 *
 * Keys are normalized handles; normalization is the gate's job, the
 * store trusts what it is given.
 */
interface FriendStore {
    fun get(handle: String): FriendRelation?
    fun put(relation: FriendRelation)
    fun remove(handle: String)
    fun all(): List<FriendRelation>
}

/** Plain in-memory [FriendStore] for tests and previews. Not durable. */
class InMemoryFriendStore : FriendStore {
    private val relations = LinkedHashMap<String, FriendRelation>()

    override fun get(handle: String): FriendRelation? = relations[handle]

    override fun put(relation: FriendRelation) {
        relations[relation.handle] = relation
    }

    override fun remove(handle: String) {
        relations.remove(handle)
    }

    override fun all(): List<FriendRelation> = relations.values.toList()
}
