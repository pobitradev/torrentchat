package com.bitchat.android.crypto

import android.security.keystore.KeyGenParameterSpec
import java.io.InputStream
import java.io.OutputStream
import java.security.InvalidAlgorithmParameterException
import java.security.Key
import java.security.KeyFactory
import java.security.KeyStore
import java.security.KeyStoreException
import java.security.KeyStoreSpi
import java.security.Provider
import java.security.SecureRandom
import java.security.Security
import java.security.cert.Certificate
import java.security.spec.AlgorithmParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Collections
import java.util.Date
import java.util.Enumeration
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.KeyGenerator
import javax.crypto.KeyGeneratorSpi
import javax.crypto.SecretKey
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/**
 * Test-only stand-in for Android's hardware-backed KeyStore.
 *
 * Robolectric (4.15) ships NO AndroidKeyStore support at all — there is no
 * ShadowKeyStore and no KeyStore shim anywhere in the 4.15 tree, on ANY SDK
 * level (verified against the published robolectric 4.15 sources). So
 * `KeyStore.getInstance("AndroidKeyStore")` throws NoSuchAlgorithmException in
 * every unit test, which breaks every code path that builds a MasterKey /
 * EncryptedSharedPreferences (EncryptionService, SecureIdentityStateManager,
 * NostrIdentityBridge.deriveIdentity, ...). This is a TEST-ENVIRONMENT gap,
 * NOT an app bug: on a real device the provider exists and these paths work.
 *
 * Workaround (the documented one for testing Jetpack Security under
 * Robolectric — Robolectric cannot shadow `java.*` classes, so a provider
 * must be registered instead): register a JCA Provider named
 * "AndroidKeyStore" backed by an in-memory map, plus an AES KeyGenerator
 * that honours KeyGenParameterSpec aliases (MasterKey's flow). BouncyCastle
 * is also registered: Tink's AES-SIV (used by EncryptedSharedPreferences
 * for key encryption) needs AES-CMAC, which the plain JVM does not provide
 * (on a device Android's own providers supply it).
 *
 * Install once per JVM; individual test classes opt in with
 * [AndroidKeyStoreTestRule]. No production code is touched.
 */
object AndroidKeyStoreTestSupport {

    private val installLock = Any()

    fun install() {
        synchronized(installLock) {
            if (Security.getProvider("AndroidKeyStore") == null) {
                Security.addProvider(AndroidKeyStoreTestProvider())
            }
            if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
                Security.addProvider(BouncyCastleProvider())
            }
        }
    }
}

/** JUnit rule that installs the test AndroidKeyStore before the test runs. */
class AndroidKeyStoreTestRule : TestRule {
    override fun apply(base: Statement, description: Description): Statement {
        return object : Statement() {
            override fun evaluate() {
                AndroidKeyStoreTestSupport.install()
                base.evaluate()
            }
        }
    }
}

private class AndroidKeyStoreTestProvider : Provider(
    "AndroidKeyStore",
    "1.0",
    "Test-only in-memory AndroidKeyStore for Robolectric unit tests"
) {
    init {
        put("KeyStore.AndroidKeyStore", InMemoryKeyStoreSpi::class.java.name)
        put("KeyGenerator.AES", AndroidKeyStoreAesKeyGeneratorSpi::class.java.name)
    }
}

/**
 * In-memory KeyStoreSpi. Entries live in one static map shared by every
 * KeyStore instance — MasterKey's KeyGenerator and its later KeyStore lookups
 * use different KeyStore objects, so the generated key must be visible across
 * them. `engineLoad` is deliberately a no-op: a second `load(null)` must NOT
 * wipe keys created through the first instance.
 *
 * Aliases are stored lower-cased: KeyStore aliases are case-insensitive.
 */
private class InMemoryKeyStoreSpi : KeyStoreSpi() {

    companion object {
        private val entries = ConcurrentHashMap<String, KeyStore.Entry>()
        private val creationDates = ConcurrentHashMap<String, Date>()

        fun storeEntry(alias: String, entry: KeyStore.Entry) {
            val key = alias.lowercase()
            entries[key] = entry
            creationDates[key] = Date()
        }
    }

    private fun lookup(alias: String): KeyStore.Entry? = entries[alias.lowercase()]

    override fun engineIsKeyEntry(alias: String): Boolean {
        val entry = lookup(alias)
        return entry is KeyStore.SecretKeyEntry || entry is KeyStore.PrivateKeyEntry
    }

    override fun engineIsCertificateEntry(alias: String): Boolean =
        lookup(alias) is KeyStore.TrustedCertificateEntry

    override fun engineGetCertificate(alias: String): Certificate? {
        return when (val entry = lookup(alias)) {
            is KeyStore.PrivateKeyEntry -> entry.certificate
            is KeyStore.TrustedCertificateEntry -> entry.trustedCertificate
            else -> null
        }
    }

    override fun engineGetCertificateAlias(cert: Certificate): String? {
        for ((alias, entry) in entries) {
            val entryCert = when (entry) {
                is KeyStore.PrivateKeyEntry -> entry.certificate
                is KeyStore.TrustedCertificateEntry -> entry.trustedCertificate
                else -> null
            }
            if (entryCert == cert) return alias
        }
        return null
    }

    override fun engineGetCertificateChain(alias: String): Array<Certificate>? =
        (lookup(alias) as? KeyStore.PrivateKeyEntry)?.certificateChain

    override fun engineGetCreationDate(alias: String): Date? =
        creationDates[alias.lowercase()]

    override fun engineSetKeyEntry(
        alias: String,
        key: Key,
        password: CharArray?,
        chain: Array<Certificate>?
    ) {
        val entry = when (key) {
            is SecretKey -> KeyStore.SecretKeyEntry(key)
            is java.security.PrivateKey -> KeyStore.PrivateKeyEntry(key, chain)
            else -> throw KeyStoreException("Unsupported key type: ${key.javaClass.name}")
        }
        storeEntry(alias, entry)
    }

    override fun engineSetKeyEntry(alias: String, key: ByteArray, chain: Array<Certificate>?) {
        // PKCS#8-encoded private key; try the common factories.
        val spec = PKCS8EncodedKeySpec(key)
        var lastError: Exception? = null
        for (algorithm in arrayOf("RSA", "EC", "Ed25519")) {
            try {
                val privateKey = KeyFactory.getInstance(algorithm).generatePrivate(spec)
                storeEntry(alias, KeyStore.PrivateKeyEntry(privateKey, chain))
                return
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw KeyStoreException("Cannot decode PKCS#8 key", lastError)
    }

    override fun engineSetCertificateEntry(alias: String, cert: Certificate) {
        storeEntry(alias, KeyStore.TrustedCertificateEntry(cert))
    }

    override fun engineDeleteEntry(alias: String) {
        val key = alias.lowercase()
        entries.remove(key)
        creationDates.remove(key)
    }

    override fun engineContainsAlias(alias: String): Boolean =
        entries.containsKey(alias.lowercase())

    override fun engineAliases(): Enumeration<String> =
        Collections.enumeration(entries.keys)

    override fun engineSize(): Int = entries.size

    override fun engineGetKey(alias: String, password: CharArray?): Key? {
        return when (val entry = lookup(alias)) {
            is KeyStore.SecretKeyEntry -> entry.secretKey
            is KeyStore.PrivateKeyEntry -> entry.privateKey
            else -> null
        }
    }

    override fun engineGetEntry(
        alias: String,
        protParam: KeyStore.ProtectionParameter?
    ): KeyStore.Entry? = lookup(alias)

    override fun engineSetEntry(
        alias: String,
        entry: KeyStore.Entry,
        protParam: KeyStore.ProtectionParameter?
    ) {
        storeEntry(alias, entry)
    }

    override fun engineEntryInstanceOf(
        alias: String,
        entryClass: Class<out KeyStore.Entry>
    ): Boolean {
        val entry = lookup(alias) ?: return false
        return entryClass.isInstance(entry)
    }

    override fun engineLoad(stream: InputStream?, password: CharArray?) {
        // No-op by design (see class doc): the store is shared and in-memory.
    }

    override fun engineStore(stream: OutputStream?, password: CharArray?) {
        // No-op: in-memory only, nothing to persist.
    }
}

/**
 * AES KeyGenerator honouring KeyGenParameterSpec: MasterKey generates its key
 * via `KeyGenerator.getInstance("AES", "AndroidKeyStore")` + a spec carrying
 * the keystore alias; the generated key must land in the keystore under that
 * alias so a later `KeyStore.getEntry(alias)` finds it.
 */
private class AndroidKeyStoreAesKeyGeneratorSpi : KeyGeneratorSpi() {
    private var alias: String? = null
    private var keySize: Int = 256

    override fun engineInit(random: SecureRandom?) {
        // No-arg init (KeyGeneratorSpi's fourth abstract method): keep the
        // default 256-bit size. The keystore alias only comes via
        // KeyGenParameterSpec, which MasterKey always supplies.
        keySize = 256
    }

    override fun engineInit(spec: AlgorithmParameterSpec?, random: SecureRandom?) {
        val keyGenSpec = spec as? KeyGenParameterSpec
            ?: throw InvalidAlgorithmParameterException(
                "AndroidKeyStore test KeyGenerator requires KeyGenParameterSpec"
            )
        alias = keyGenSpec.keystoreAlias
        keySize = keyGenSpec.keySize
    }

    override fun engineInit(keysize: Int, random: SecureRandom?) {
        keySize = keysize
    }

    override fun engineGenerateKey(): SecretKey {
        val alias = alias
            ?: throw IllegalStateException(
                "AndroidKeyStore test KeyGenerator not initialised with a KeyGenParameterSpec"
            )
        val size = if (keySize > 0) keySize else 256
        val key = KeyGenerator.getInstance("AES").apply { init(size) }.generateKey()
        InMemoryKeyStoreSpi.storeEntry(alias, KeyStore.SecretKeyEntry(key))
        return key
    }
}
