package com.bitchat.android.contacts

/**
 * Fingerprint pinning — trust on first use (TOFU) for @handles.
 *
 * A handle is only a signed claim: any key can wear any handle, and two
 * installs of the same person (or one install and one impostor) can
 * present the same @handle under different keys. The fingerprint —
 * SHA-256 of the peer's Noise static public key, the same fingerprint
 * the rest of the app displays — is the real identity underneath.
 *
 * The model, in one paragraph: when a friendship forms, the fingerprint
 * seen at that moment is PINNED to the handle. Later sightings are
 * compared against the pin. A different fingerprint never replaces the
 * pin silently; it is recorded as a pending change and the handle's
 * trust reads [FingerprintTrust.CHANGED] until the user explicitly
 * accepts the new fingerprint (a re-pin) — or the pinned key is seen
 * again, which clears the pending change on its own. First contact is
 * unverifiable by design: before any pin exists, the fingerprint is
 * shown so the user can compare it out-of-band. See
 * docs/IDENTITY_PINNING.md.
 */
enum class FingerprintTrust {
    /** No relation is recorded for this handle at all. */
    UNKNOWN,

    /** A relation exists, but no fingerprint has been pinned yet. */
    UNPINNED,

    /** The pinned fingerprint stands (and matches, when one was observed). */
    MATCH,

    /**
     * A different fingerprint was seen for a pinned handle and the user
     * has not accepted it. Fail-closed: surfaces must warn, and the pin
     * must not move, until the user decides.
     */
    CHANGED
}

/**
 * The one place fingerprints are normalized and validated for pinning.
 *
 * A fingerprint is the lowercase hex SHA-256 of a Noise public key
 * (64 chars). Normalization is trim + lowercase; validation accepts
 * hex of 32–128 chars so a future hash change does not silently break
 * stored pins, and rejects everything else — a malformed fingerprint
 * is never pinned, never compared, never stored.
 */
object Fingerprints {

    private val HEX = Regex("^[0-9a-f]+$")

    /** The normalized fingerprint, or null when [raw] is not one. */
    fun normalize(raw: String?): String? {
        val candidate = raw?.trim()?.lowercase() ?: return null
        if (candidate.length !in 32..128) return null
        if (candidate.length % 2 != 0) return null
        return candidate.takeIf { HEX.matches(it) }
    }

    /** True when [raw] is already a normalized fingerprint. */
    fun isNormalized(raw: String?): Boolean = raw != null && normalize(raw) == raw

    /**
     * The short form the UI shows — the first 16 hex chars, the same
     * truncation the Profile screen uses for the owner's fingerprint.
     */
    fun shortForm(fingerprint: String): String = fingerprint.take(16)
}
