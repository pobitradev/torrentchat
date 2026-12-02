package com.bitchat.android.identity

import com.bitchat.android.util.hexEncodedString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HandleClaimTest {

    private val signing = Ed25519Support.generateKeyPair()
    private val noisePublic = ByteArray(32) { (it * 7 + 3).toByte() }

    private fun signedClaim(handle: String = "pobitra6", at: Long = 1_700_000_000_000L): HandleClaim {
        val unsigned = unsignedClaim(handle, signing.second, noisePublic, at)
        val signature = Ed25519Support.sign(unsigned.payloadBytes(), signing.first)
        return unsigned.copy(signatureHex = signature.hexEncodedString())
    }

    @Test
    fun `signature verifies against the claimed signing key`() {
        assertTrue(signedClaim().hasValidSignature())
    }

    @Test
    fun `tampering with any field breaks the signature`() {
        val claim = signedClaim()
        assertFalse(claim.copy(handle = "pobitra7").hasValidSignature())
        assertFalse(claim.copy(claimedAtMillis = claim.claimedAtMillis + 1).hasValidSignature())
        assertFalse(claim.copy(noisePublicKeyHex = ByteArray(32) { 9 }.hexEncodedString()).hasValidSignature())
    }

    @Test
    fun `a signature from a different key does not verify`() {
        val other = Ed25519Support.generateKeyPair()
        val unsigned = unsignedClaim("pobitra6", signing.second, noisePublic, 1_700_000_000_000L)
        val foreignSignature = Ed25519Support.sign(unsigned.payloadBytes(), other.first)
        val claim = unsigned.copy(signatureHex = foreignSignature.hexEncodedString())
        assertFalse(claim.hasValidSignature())
    }

    @Test
    fun `serialize deserialize round trip preserves the claim`() {
        val claim = signedClaim()
        val restored = HandleClaim.deserialize(claim.serialize())
        assertEquals(claim, restored)
        assertTrue(restored!!.hasValidSignature())
    }

    @Test
    fun `deserialize rejects malformed records`() {
        val claim = signedClaim()
        val good = claim.serialize()
        assertNull(HandleClaim.deserialize(""))
        assertNull(HandleClaim.deserialize("garbage"))
        assertNull(HandleClaim.deserialize(good.replaceFirst("1|", "2|")))
        assertNull(HandleClaim.deserialize(good.replace("pobitra6", "pobitra")))
        assertNull(HandleClaim.deserialize(good.dropLast(2)))
        assertNull(HandleClaim.deserialize(good.replace(claim.signatureHex, "zz" + claim.signatureHex.drop(2))))
    }

    @Test
    fun `payload carries the domain separation header`() {
        val payload = String(signedClaim().payloadBytes(), Charsets.UTF_8)
        assertTrue(payload.startsWith(HandleClaim.PAYLOAD_HEADER + "\n"))
        assertTrue(payload.contains("\npobitra6\n"))
    }
}
