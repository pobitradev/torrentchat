package com.bitchat.android.identity

import android.content.Context
import com.bitchat.android.util.hexEncodedString

/**
 * Owns this device's BitsMsg handle claim: creating it, storing it, and
 * reading it back — always bound to the identity keypairs that
 * [SecureIdentityStateManager] already persists (the Ed25519 signing key
 * signs; the Noise static key is the mesh identity the claim points to).
 *
 * Storage is a single value inside the same encrypted identity
 * preferences as the keys themselves (via the manager's secure-value
 * accessors), so the panic wipe clears the claim together with the keys
 * it is bound to.
 *
 * A stored claim is only honoured while it still matches the keys this
 * device holds and its signature verifies: if the identity is wiped and
 * regenerated, the old claim is orphaned and [currentClaim] returns null
 * instead of presenting a handle the device can no longer prove.
 */
class HandleClaimManager(private val identity: SecureIdentityStateManager) {

    constructor(context: Context) : this(SecureIdentityStateManager(context.applicationContext))

    sealed interface ClaimResult {
        data class Success(val claim: HandleClaim) : ClaimResult
        data class Invalid(val error: HandleRules.Error) : ClaimResult

        /** Identity keys do not exist yet (engine still starting) — retry later. */
        data object IdentityNotReady : ClaimResult
    }

    /** The device's current claim, or null when none is held or it no longer verifies. */
    fun currentClaim(): HandleClaim? {
        return try {
            readCurrentClaim()
        } catch (_: Exception) {
            // Identity storage unavailable (e.g. keystore not ready): behave
            // as unclaimed rather than taking the caller down.
            null
        }
    }

    private fun readCurrentClaim(): HandleClaim? {
        val stored = identity.getSecureValue(KEY_HANDLE_CLAIM) ?: return null
        val claim = HandleClaim.deserialize(stored) ?: return null

        val signingPublicKey = identity.loadSigningKey()?.second ?: return null
        val noisePublicKey = identity.loadStaticKey()?.second ?: return null
        if (claim.signingPublicKeyHex != signingPublicKey.hexEncodedString()) return null
        if (claim.noisePublicKeyHex != noisePublicKey.hexEncodedString()) return null
        if (!claim.hasValidSignature()) return null
        return claim
    }

    /**
     * Claim [rawHandle] for this device's identity: normalize + validate
     * by [HandleRules], sign with the identity signing key, store locally.
     * Replaces any previous claim (the board phase will add the public
     * earliest-claim-wins check before a replacement is published).
     */
    fun claim(rawHandle: String, nowMillis: Long = System.currentTimeMillis()): ClaimResult {
        val handle = HandleRules.normalize(rawHandle)
        HandleRules.errorFor(handle)?.let { return ClaimResult.Invalid(it) }

        return try {
            val signingKey = identity.loadSigningKey() ?: return ClaimResult.IdentityNotReady
            val noiseKey = identity.loadStaticKey() ?: return ClaimResult.IdentityNotReady

            val unsigned = unsignedClaim(handle, signingKey.second, noiseKey.second, nowMillis)
            val signature = Ed25519Support.sign(unsigned.payloadBytes(), signingKey.first)
            val claim = unsigned.copy(signatureHex = signature.hexEncodedString())
            identity.storeSecureValue(KEY_HANDLE_CLAIM, claim.serialize())
            ClaimResult.Success(claim)
        } catch (_: Exception) {
            ClaimResult.IdentityNotReady
        }
    }

    /** Drop the local claim (the keys, and everything else, stay). */
    fun clearClaim() {
        identity.removeSecureValue(KEY_HANDLE_CLAIM)
    }

    /**
     * This device's verification fingerprint — SHA-256 of the Noise static
     * public key, the same fingerprint the rest of the app displays
     * (peer IDs and the verification sheet derive from it).
     */
    fun myFingerprint(): String? = try {
        identity.loadStaticKey()?.let { identity.generateFingerprint(it.second) }
    } catch (_: Exception) {
        null
    }

    companion object {
        const val KEY_HANDLE_CLAIM = "bitsmsg_handle_claim_v1"
    }
}
