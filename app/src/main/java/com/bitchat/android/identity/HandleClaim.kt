package com.bitchat.android.identity

import com.bitchat.android.util.dataFromHexString
import com.bitchat.android.util.hexEncodedString

/**
 * A BitsMsg handle claim: the signed statement that binds one @handle to
 * one identity. The handle is only a name — the keys are the identity —
 * so the claim carries both public keys (the Ed25519 signing key that
 * signs the claim, and the Noise static key the mesh knows this device
 * by) and is signed with the signing key. Anyone holding the claim can
 * verify offline that the handle's owner controls the identity keys.
 *
 * Local-first by design: this phase stores the claim on the device only.
 * The record is deliberately self-contained and serializable so the later
 * public claim board (Nostr/DHT, earliest claim wins) can publish and
 * check exactly this structure without a format change.
 */
data class HandleClaim(
    /** Normalized handle (lowercase, no "@"), per [HandleRules]. */
    val handle: String,
    /** Ed25519 signing public key, lowercase hex (64 chars). */
    val signingPublicKeyHex: String,
    /** Noise static public key, lowercase hex (64 chars). */
    val noisePublicKeyHex: String,
    /** When the claim was made, epoch milliseconds. */
    val claimedAtMillis: Long,
    /** Ed25519 signature over [payloadBytes], lowercase hex (128 chars). */
    val signatureHex: String
) {
    /**
     * The canonical bytes that are signed. A domain-separation header and
     * one field per line, so a claim signature can never be replayed as a
     * signature over some other BitsMsg record.
     */
    fun payloadBytes(): ByteArray = buildString {
        append(PAYLOAD_HEADER).append('\n')
        append(handle).append('\n')
        append(signingPublicKeyHex).append('\n')
        append(noisePublicKeyHex).append('\n')
        append(claimedAtMillis)
    }.toByteArray(Charsets.UTF_8)

    /** Single-line storage form: v1|handle|signingHex|noiseHex|millis|signatureHex */
    fun serialize(): String = listOf(
        FORMAT_VERSION,
        handle,
        signingPublicKeyHex,
        noisePublicKeyHex,
        claimedAtMillis.toString(),
        signatureHex
    ).joinToString(FIELD_SEPARATOR)

    /** True when [signatureHex] is a valid signature by the claimed signing key. */
    fun hasValidSignature(): Boolean {
        val signature = signatureHex.dataFromHexString() ?: return false
        val publicKey = signingPublicKeyHex.dataFromHexString() ?: return false
        if (signature.size != 64 || publicKey.size != 32) return false
        return Ed25519Support.verify(signature, payloadBytes(), publicKey)
    }

    companion object {
        const val PAYLOAD_HEADER = "bitsmsg-handle-claim-v1"
        private const val FORMAT_VERSION = "1"
        private const val FIELD_SEPARATOR = "|"

        /** Parse the storage form; null on any malformed or out-of-rules field. */
        fun deserialize(serialized: String): HandleClaim? {
            val parts = serialized.split(FIELD_SEPARATOR)
            if (parts.size != 6 || parts[0] != FORMAT_VERSION) return null
            val handle = parts[1]
            if (!HandleRules.isValid(handle) || handle != HandleRules.normalize(handle)) return null
            val signingHex = parts[2]
            val noiseHex = parts[3]
            if (!isHex(signingHex, 64) || !isHex(noiseHex, 64)) return null
            val claimedAt = parts[4].toLongOrNull() ?: return null
            if (claimedAt <= 0) return null
            val signatureHex = parts[5]
            if (!isHex(signatureHex, 128)) return null
            return HandleClaim(handle, signingHex, noiseHex, claimedAt, signatureHex)
        }

        private fun isHex(value: String, length: Int): Boolean =
            value.length == length && value.all {
                it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F'
            }
    }
}

/** Build an unsigned claim (empty signature) for [HandleClaimManager] to sign. */
internal fun unsignedClaim(
    handle: String,
    signingPublicKey: ByteArray,
    noisePublicKey: ByteArray,
    claimedAtMillis: Long
): HandleClaim = HandleClaim(
    handle = handle,
    signingPublicKeyHex = signingPublicKey.hexEncodedString(),
    noisePublicKeyHex = noisePublicKey.hexEncodedString(),
    claimedAtMillis = claimedAtMillis,
    signatureHex = ""
)
