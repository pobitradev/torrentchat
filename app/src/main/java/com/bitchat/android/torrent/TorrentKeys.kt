package com.bitchat.android.torrent

import java.security.MessageDigest

/**
 * Key derivations for the torrent lane (Phase 3, docs/PHASE3.md §3/§4/§6).
 *
 * Every value here is a BitTorrent Mainline DHT target: 20 bytes of
 * SHA-1, exactly as BEP 5 / BEP 44 define. The inputs are identity keys
 * the two friends already hold about each other after FriendGate
 * acceptance — the peer's Ed25519 signing public key — plus fixed,
 * versioned labels. No derivation invents new cryptography; SHA-1 is
 * used because the DHT wire format mandates it, never for content
 * security.
 *
 * Pure Kotlin beside [com.bitchat.android.contacts.PresenceSharing],
 * so the derivations are JVM-unit-testable and golden-vector pinned.
 */
object TorrentKeys {

    /** Domain label for the pairwise rendezvous hash (BEP 5 announce target). */
    const val RENDEZVOUS_LABEL: String = "bitsmsg-rendezvous-v1"

    /** BEP 44 salt prefix for the per-friend presence item. */
    const val PRESENCE_SALT_PREFIX: String = "bitsmsg-presence-v1:"

    /** BEP 44 salt prefix for the per-friend mailbox item. */
    const val MAILBOX_SALT_PREFIX: String = "bitsmsg-mail-v1:"

    /** Ed25519 public keys are 32 bytes; anything else is not a signing key. */
    const val SIGNING_KEY_SIZE: Int = 32

    /** Mainline DHT targets are SHA-1 digests: 20 bytes. */
    const val TARGET_SIZE: Int = 20

    /**
     * The rendezvous hash two friends announce under and look each other
     * up by: `SHA-1(label || min(a, b) || max(a, b))` over the two
     * Ed25519 signing public keys, byte-ordered so both sides derive the
     * identical target from opposite ends. Only the two key holders can
     * compute it — the swarm cannot be enumerated for a third party.
     */
    fun rendezvousHash(signingKeyA: ByteArray, signingKeyB: ByteArray): ByteArray {
        require(signingKeyA.size == SIGNING_KEY_SIZE) { "signing key A must be $SIGNING_KEY_SIZE bytes" }
        require(signingKeyB.size == SIGNING_KEY_SIZE) { "signing key B must be $SIGNING_KEY_SIZE bytes" }
        val (first, second) =
            if (compareUnsigned(signingKeyA, signingKeyB) <= 0) {
                signingKeyA to signingKeyB
            } else {
                signingKeyB to signingKeyA
            }
        val digest = MessageDigest.getInstance("SHA-1")
        digest.update(RENDEZVOUS_LABEL.toByteArray(Charsets.UTF_8))
        digest.update(first)
        digest.update(second)
        return digest.digest()
    }

    /**
     * BEP 44 target of the owner's presence item for one friend:
     * `SHA-1(ownerSigningKey || salt)` with
     * `salt = "bitsmsg-presence-v1:" + friendPeerID`, as BEP 44 defines
     * mutable-item targets. Per-friend by construction: only that friend
     * knows to look here.
     */
    fun presenceTarget(ownerSigningKey: ByteArray, friendPeerID: String): ByteArray =
        bep44Target(ownerSigningKey, PRESENCE_SALT_PREFIX + friendPeerID)

    /**
     * BEP 44 target of the mailbox item one friend leaves for another:
     * `SHA-1(senderSigningKey || salt)` with
     * `salt = "bitsmsg-mail-v1:" + recipientPeerID`. The item is signed
     * by the sender's key, so authorship is verifiable by the recipient
     * and by storage nodes.
     */
    fun mailboxTarget(senderSigningKey: ByteArray, recipientPeerID: String): ByteArray =
        bep44Target(senderSigningKey, MAILBOX_SALT_PREFIX + recipientPeerID)

    private fun bep44Target(signingKey: ByteArray, salt: String): ByteArray {
        require(signingKey.size == SIGNING_KEY_SIZE) { "signing key must be $SIGNING_KEY_SIZE bytes" }
        require(salt.isNotEmpty()) { "salt must not be empty" }
        val digest = MessageDigest.getInstance("SHA-1")
        digest.update(signingKey)
        digest.update(salt.toByteArray(Charsets.UTF_8))
        return digest.digest()
    }

    /** Unsigned lexicographic byte comparison (Kotlin bytes are signed). */
    private fun compareUnsigned(a: ByteArray, b: ByteArray): Int {
        val n = minOf(a.size, b.size)
        for (i in 0 until n) {
            val diff = (a[i].toInt() and 0xFF) - (b[i].toInt() and 0xFF)
            if (diff != 0) return diff
        }
        return a.size - b.size
    }
}
