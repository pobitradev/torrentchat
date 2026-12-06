package com.bitchat.android.contacts

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fingerprint pinning (trust on first use — docs/IDENTITY_PINNING.md).
 *
 * The scenario these tests exist for: the same @handle shows up under
 * two different fingerprints — two installs of one person, or one
 * install and one impostor. A handle is only a signed claim, so the
 * gate pins the fingerprint a friendship formed under, and a later
 * difference is a warning state the user must resolve, never a silent
 * re-pin. All fingerprints here are synthetic hex, per project rules.
 */
class FingerprintPinningTest {

    private val fpA = "a1".repeat(32)
    private val fpB = "b2".repeat(32)
    private val fpC = "c3".repeat(32)

    private fun gate(
        own: String,
        store: FriendStore = InMemoryFriendStore()
    ): FriendGate = FriendGate(store, ownHandle = { own }, clock = { 1_000L })

    /** Mina and Rafi become friends, with Rafi's side pinning [fp]. */
    private fun friendsPinned(fp: String): FriendGate {
        val rafi = gate("rafi2")
        rafi.receiveRequest("mina7", fp)
        assertTrue(rafi.acceptRequest("mina7"))
        return rafi
    }

    @Test
    fun `accepting a request pins the fingerprint it arrived with`() {
        val rafi = gate("rafi2")
        assertEquals(
            FriendGate.ReceiveResult.Recorded,
            rafi.receiveRequest("mina7", fpA)
        )
        // Before acceptance the fingerprint is only remembered as seen:
        // visible on the request row, but nothing is pinned yet.
        assertEquals(fpA, rafi.relationFor("mina7").lastSeenFingerprint)
        assertNull(rafi.pinnedFingerprint("mina7"))
        assertEquals(FingerprintTrust.UNPINNED, rafi.fingerprintTrust("mina7"))

        assertTrue(rafi.acceptRequest("mina7"))
        assertEquals(fpA, rafi.pinnedFingerprint("mina7"))
        assertEquals(FingerprintTrust.MATCH, rafi.fingerprintTrust("mina7"))
    }

    @Test
    fun `accepting with an explicit fingerprint pins that one`() {
        val rafi = gate("rafi2")
        rafi.receiveRequest("mina7")
        assertTrue(rafi.acceptRequest("mina7", fpB))
        assertEquals(fpB, rafi.pinnedFingerprint("mina7"))
    }

    @Test
    fun `mutual acceptance pins on both paths`() {
        // Their request answers my outstanding request.
        val mina = gate("mina7")
        mina.sendRequest("rafi2")
        assertEquals(
            FriendGate.ReceiveResult.AcceptedMutual,
            mina.receiveRequest("rafi2", fpA)
        )
        assertEquals(fpA, mina.pinnedFingerprint("rafi2"))

        // Asking back at a waiting request accepts and pins.
        val rafi = gate("rafi2")
        rafi.receiveRequest("mina7")
        assertEquals(
            FriendGate.SendResult.AcceptedMutual,
            rafi.sendRequest("mina7", fpB)
        )
        assertEquals(fpB, rafi.pinnedFingerprint("mina7"))
    }

    @Test
    fun `an answered request pins the fingerprint it was sent under`() {
        val mina = gate("mina7")
        mina.sendRequest("rafi2", fpA)
        assertTrue(mina.receiveAcceptance("rafi2"))
        assertEquals(fpA, mina.pinnedFingerprint("rafi2"))
        assertEquals(FingerprintTrust.MATCH, mina.fingerprintTrust("rafi2"))
    }

    @Test
    fun `first observation of an unpinned friend pins it`() {
        val rafi = gate("rafi2")
        rafi.receiveRequest("mina7")
        assertTrue(rafi.acceptRequest("mina7"))
        assertEquals(FingerprintTrust.UNPINNED, rafi.fingerprintTrust("mina7"))

        // Trust on first use: the first key actually seen for a friend
        // becomes the pin.
        assertEquals(
            FingerprintTrust.MATCH,
            rafi.observeFingerprint("mina7", fpA)
        )
        assertEquals(fpA, rafi.pinnedFingerprint("mina7"))
    }

    @Test
    fun `observing a stranger records nothing`() {
        val store = InMemoryFriendStore()
        val rafi = gate("rafi2", store)
        assertEquals(
            FingerprintTrust.UNKNOWN,
            rafi.observeFingerprint("ghost9", fpA)
        )
        assertFalse(rafi.hasRecord("ghost9"))
        assertTrue(store.all().isEmpty())
    }

    @Test
    fun `a different fingerprint reads CHANGED and never moves the pin`() {
        val rafi = friendsPinned(fpA)

        assertEquals(
            FingerprintTrust.CHANGED,
            rafi.observeFingerprint("mina7", fpB)
        )
        // The pin stands; the difference is held as pending.
        assertEquals(fpA, rafi.pinnedFingerprint("mina7"))
        assertEquals(fpB, rafi.pendingFingerprint("mina7"))
        assertEquals(FingerprintTrust.CHANGED, rafi.fingerprintTrust("mina7"))

        // Seeing the new key again changes nothing — still unaccepted.
        assertEquals(
            FingerprintTrust.CHANGED,
            rafi.observeFingerprint("mina7", fpB)
        )
        assertEquals(fpA, rafi.pinnedFingerprint("mina7"))
    }

    @Test
    fun `seeing the pinned key again clears the pending change`() {
        val rafi = friendsPinned(fpA)
        rafi.observeFingerprint("mina7", fpB)
        assertEquals(FingerprintTrust.CHANGED, rafi.fingerprintTrust("mina7"))

        assertEquals(
            FingerprintTrust.MATCH,
            rafi.observeFingerprint("mina7", fpA)
        )
        assertNull(rafi.pendingFingerprint("mina7"))
    }

    @Test
    fun `accepting the changed fingerprint re-pins, and only then`() {
        val rafi = friendsPinned(fpA)
        assertFalse(rafi.acceptChangedFingerprint("mina7"))

        rafi.observeFingerprint("mina7", fpB)
        assertTrue(rafi.acceptChangedFingerprint("mina7"))
        assertEquals(fpB, rafi.pinnedFingerprint("mina7"))
        assertNull(rafi.pendingFingerprint("mina7"))
        assertEquals(FingerprintTrust.MATCH, rafi.fingerprintTrust("mina7"))
        assertEquals(
            FingerprintTrust.MATCH,
            rafi.observeFingerprint("mina7", fpB)
        )

        // Nothing pending anymore: a second acceptance is a no-op.
        assertFalse(rafi.acceptChangedFingerprint("mina7"))
    }

    @Test
    fun `the read-only trust check compares without recording`() {
        val rafi = friendsPinned(fpA)
        assertEquals(
            FingerprintTrust.CHANGED,
            rafi.fingerprintTrust("mina7", fpB)
        )
        // Nothing was recorded: the stored state is untouched.
        assertNull(rafi.pendingFingerprint("mina7"))
        assertEquals(FingerprintTrust.MATCH, rafi.fingerprintTrust("mina7"))
        assertEquals(
            FingerprintTrust.MATCH,
            rafi.fingerprintTrust("mina7", fpA)
        )
    }

    @Test
    fun `a removed friend who returns under a new key warns on the request`() {
        val rafi = friendsPinned(fpA)
        assertTrue(rafi.removeFriend("mina7"))

        // The pin survives removal: her new request, under a different
        // key, is recognised as a change — not a first contact.
        assertEquals(
            FriendGate.ReceiveResult.Recorded,
            rafi.receiveRequest("mina7", fpB)
        )
        assertEquals(FingerprintTrust.CHANGED, rafi.fingerprintTrust("mina7"))
        assertEquals(fpB, rafi.pendingFingerprint("mina7"))
        assertEquals(fpB, rafi.relationFor("mina7").lastSeenFingerprint)

        // Even accepting the request does not move the pin: friendship
        // resumes, the warning stands until an explicit re-pin.
        assertTrue(rafi.acceptRequest("mina7"))
        assertEquals(fpA, rafi.pinnedFingerprint("mina7"))
        assertEquals(FingerprintTrust.CHANGED, rafi.fingerprintTrust("mina7"))
        assertTrue(rafi.acceptChangedFingerprint("mina7"))
        assertEquals(FingerprintTrust.MATCH, rafi.fingerprintTrust("mina7"))
    }

    @Test
    fun `malformed fingerprints are never pinned, held, or stored`() {
        val rafi = gate("rafi2")
        rafi.receiveRequest("mina7", "not-a-fingerprint")
        assertNull(rafi.relationFor("mina7").lastSeenFingerprint)
        assertTrue(rafi.acceptRequest("mina7"))
        assertNull(rafi.pinnedFingerprint("mina7"))

        assertEquals(
            FingerprintTrust.UNPINNED,
            rafi.observeFingerprint("mina7", "zzzz")
        )
        assertEquals(
            FingerprintTrust.UNPINNED,
            rafi.observeFingerprint("mina7", null)
        )
        assertNull(rafi.relationFor("mina7").lastSeenFingerprint)
    }

    @Test
    fun `fingerprints normalize - case and padding do not make a new key`() {
        val rafi = gate("rafi2")
        rafi.receiveRequest("mina7", "  ${fpA.uppercase()}  ")
        assertEquals(fpA, rafi.relationFor("mina7").lastSeenFingerprint)
        assertTrue(rafi.acceptRequest("mina7"))
        assertEquals(fpA, rafi.pinnedFingerprint("mina7"))
        assertEquals(
            FingerprintTrust.MATCH,
            rafi.observeFingerprint("mina7", fpA.uppercase())
        )
    }

    @Test
    fun `a blocked handle reports no trust and takes no pin`() {
        val rafi = friendsPinned(fpA)
        rafi.block("mina7")
        assertEquals(FingerprintTrust.UNKNOWN, rafi.fingerprintTrust("mina7"))
        assertEquals(
            FingerprintTrust.UNKNOWN,
            rafi.observeFingerprint("mina7", fpC)
        )
    }

    // -- Persistence: the pin is only worth anything if it survives ---

    private fun tempStoreFile(): File {
        val dir = Files.createTempDirectory("bitsmsg-pins-test").toFile()
        dir.deleteOnExit()
        return File(dir, "friends.txt")
    }

    @Test
    fun `pins and pending changes survive a restart`() {
        val file = tempStoreFile()
        val gate1 = FriendGate(
            FileFriendStore(file), ownHandle = { "rafi2" }, clock = { 2_000L }
        )
        gate1.receiveRequest("mina7", fpA)
        gate1.acceptRequest("mina7")
        gate1.observeFingerprint("mina7", fpB)

        val gate2 = FriendGate(
            FileFriendStore(file), ownHandle = { "rafi2" }, clock = { 3_000L }
        )
        assertEquals(fpA, gate2.pinnedFingerprint("mina7"))
        assertEquals(fpB, gate2.pendingFingerprint("mina7"))
        assertEquals(fpB, gate2.relationFor("mina7").lastSeenFingerprint)
        assertEquals(FingerprintTrust.CHANGED, gate2.fingerprintTrust("mina7"))
    }

    @Test
    fun `a v1 friends file loads pin-free and upgrades on the next write`() {
        val file = tempStoreFile()
        file.writeText(
            FileFriendStore.LEGACY_HEADER + "\n" +
                "mina7|FRIENDS|0|111\n" +
                "rafi2|REQUEST_RECEIVED|0|222\n"
        )
        val store = FileFriendStore(file)
        assertEquals(listOf("mina7", "rafi2"), store.all().map { it.handle })
        assertNull(store.get("mina7")?.pinnedFingerprint)

        // The next mutation rewrites the file in the v2 format, records
        // intact, and a fresh load still reads everyone.
        store.put(
            FriendRelation("tonu3", FriendRelation.State.FRIENDS, updatedAtMillis = 333L)
        )
        assertTrue(file.readText().startsWith(FileFriendStore.HEADER))
        assertEquals(
            listOf("mina7", "rafi2", "tonu3"),
            FileFriendStore(file).all().map { it.handle }
        )
    }

    @Test
    fun `a malformed fingerprint field poisons only its own line`() {
        val file = tempStoreFile()
        file.writeText(
            listOf(
                FileFriendStore.HEADER,
                "mina7|FRIENDS|0|111|$fpA||$fpA",
                "bad4|FRIENDS|0|222|not-hex!||",
                "tonu3|NONE|1|333|||"
            ).joinToString("\n") + "\n"
        )
        val store = FileFriendStore(file)
        assertEquals(listOf("mina7", "tonu3"), store.all().map { it.handle })
        assertEquals(fpA, store.get("mina7")?.pinnedFingerprint)
    }

    @Test
    fun `serialize round-trips the pin fields`() {
        val relation = FriendRelation(
            handle = "mina7",
            state = FriendRelation.State.FRIENDS,
            blocked = false,
            updatedAtMillis = 444L,
            pinnedFingerprint = fpA,
            pendingFingerprint = fpB,
            lastSeenFingerprint = fpB
        )
        assertEquals(relation, FileFriendStore.deserialize(FileFriendStore.serialize(relation)))
    }
}
