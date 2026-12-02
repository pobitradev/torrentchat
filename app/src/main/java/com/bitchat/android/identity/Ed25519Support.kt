package com.bitchat.android.identity

import org.bouncycastle.crypto.generators.Ed25519KeyPairGenerator
import org.bouncycastle.crypto.params.Ed25519KeyGenerationParameters
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import java.security.SecureRandom

/**
 * Ed25519 signing for identity-layer records (handle claims), using the
 * exact BouncyCastle calls the engine's NoiseEncryptionService already
 * uses for packet signatures. This is not new cryptography — it is the
 * codebase's established Ed25519 path, exposed at identity scope so claim
 * code does not have to reach into the mesh service. Keys themselves are
 * never generated here for production use; they come from
 * [SecureIdentityStateManager], which owns the identity keypairs.
 */
internal object Ed25519Support {

    /** Sign [data] with a 32-byte Ed25519 private key; returns the 64-byte signature. */
    fun sign(data: ByteArray, privateKey: ByteArray): ByteArray {
        val signer = Ed25519Signer()
        signer.init(true, Ed25519PrivateKeyParameters(privateKey, 0))
        signer.update(data, 0, data.size)
        return signer.generateSignature()
    }

    /** Verify a 64-byte Ed25519 [signature] over [data] against a 32-byte public key. */
    fun verify(signature: ByteArray, data: ByteArray, publicKey: ByteArray): Boolean {
        return try {
            val verifier = Ed25519Signer()
            verifier.init(false, Ed25519PublicKeyParameters(publicKey, 0))
            verifier.update(data, 0, data.size)
            verifier.verifySignature(signature)
        } catch (_: Exception) {
            false
        }
    }

    /** A fresh (private, public) Ed25519 key pair as 32-byte arrays. Used by tests. */
    fun generateKeyPair(): Pair<ByteArray, ByteArray> {
        val keyGen = Ed25519KeyPairGenerator()
        keyGen.init(Ed25519KeyGenerationParameters(SecureRandom()))
        val keyPair = keyGen.generateKeyPair()
        val privateKey = (keyPair.private as Ed25519PrivateKeyParameters).encoded
        val publicKey = (keyPair.public as Ed25519PublicKeyParameters).encoded
        return Pair(privateKey, publicKey)
    }
}
