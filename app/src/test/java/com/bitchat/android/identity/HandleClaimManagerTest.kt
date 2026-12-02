package com.bitchat.android.identity

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.security.SecureRandom

@RunWith(RobolectricTestRunner::class)
class HandleClaimManagerTest {

    private lateinit var identity: SecureIdentityStateManager
    private lateinit var manager: HandleClaimManager
    private val signing = Ed25519Support.generateKeyPair()
    private val noise = Pair(
        ByteArray(32).also { SecureRandom().nextBytes(it) },
        ByteArray(32).also { SecureRandom().nextBytes(it) }
    )

    @Before
    fun setUp() {
        val app: Context = ApplicationProvider.getApplicationContext()
        val prefs = app.getSharedPreferences("handle_claim_manager_test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        identity = SecureIdentityStateManager(prefs, testOnly = true)
        manager = HandleClaimManager(identity)
    }

    private fun installIdentityKeys() {
        identity.saveSigningKey(signing.first, signing.second)
        identity.saveStaticKey(noise.first, noise.second)
    }

    @Test
    fun `claim without identity keys reports not ready`() {
        assertEquals(
            HandleClaimManager.ClaimResult.IdentityNotReady,
            manager.claim("pobitra6")
        )
        assertNull(manager.currentClaim())
    }

    @Test
    fun `invalid handles are rejected with their rule error`() {
        installIdentityKeys()
        val result = manager.claim("pobitra")
        assertTrue(result is HandleClaimManager.ClaimResult.Invalid)
        assertEquals(
            HandleRules.Error.NO_NUMBER,
            (result as HandleClaimManager.ClaimResult.Invalid).error
        )
        assertNull(manager.currentClaim())
    }

    @Test
    fun `a claimed handle is stored signed and reads back`() {
        installIdentityKeys()
        val result = manager.claim("  @Pobitra6 ")
        assertTrue(result is HandleClaimManager.ClaimResult.Success)
        val claim = (result as HandleClaimManager.ClaimResult.Success).claim
        assertEquals("pobitra6", claim.handle)
        assertTrue(claim.hasValidSignature())

        assertEquals(claim, manager.currentClaim())
        // A fresh manager over the same store sees the same claim.
        assertEquals(claim, HandleClaimManager(identity).currentClaim())
    }

    @Test
    fun `claim is orphaned when the identity keys change`() {
        installIdentityKeys()
        manager.claim("pobitra6")
        // Simulate a panic wipe + fresh identity: new keys, old claim record.
        val fresh = Ed25519Support.generateKeyPair()
        identity.saveSigningKey(fresh.first, fresh.second)
        assertNull(manager.currentClaim())
    }

    @Test
    fun `clearClaim drops the claim but keeps the keys`() {
        installIdentityKeys()
        manager.claim("pobitra6")
        manager.clearClaim()
        assertNull(manager.currentClaim())
        assertTrue(identity.hasIdentityData())
    }

    @Test
    fun `fingerprint matches the identity manager fingerprint of the noise key`() {
        installIdentityKeys()
        assertEquals(identity.generateFingerprint(noise.second), manager.myFingerprint())
    }
}
