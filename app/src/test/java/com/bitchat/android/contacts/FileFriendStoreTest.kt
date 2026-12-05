package com.bitchat.android.contacts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class FileFriendStoreTest {

    private fun tempStoreFile(): File {
        val dir = Files.createTempDirectory("bitsmsg-friends-test").toFile()
        dir.deleteOnExit()
        return File(dir, "friends.txt")
    }

    private fun relation(
        handle: String,
        state: FriendRelation.State,
        blocked: Boolean = false,
        updatedAt: Long = 1_735_689_600_000L
    ) = FriendRelation(handle, state, blocked, updatedAt)

    @Test
    fun `empty store on first run - no file yet`() {
        val file = tempStoreFile()
        assertFalse(file.exists())

        val store = FileFriendStore(file)
        assertTrue(store.all().isEmpty())
        assertNull(store.get("mina7"))

        // The first mutation creates the file.
        store.put(relation("mina7", FriendRelation.State.FRIENDS))
        assertTrue(file.isFile)
        assertEquals(listOf("mina7"), store.all().map { it.handle })
    }

    @Test
    fun `round trip - relations load back identical in a new store`() {
        val file = tempStoreFile()
        val original = listOf(
            relation("mina7", FriendRelation.State.FRIENDS, updatedAt = 111L),
            relation("rafi2", FriendRelation.State.REQUEST_RECEIVED, updatedAt = 222L),
            relation("tonu3", FriendRelation.State.REQUEST_SENT, updatedAt = 333L),
            relation("zara5", FriendRelation.State.NONE, updatedAt = 444L)
        )
        val store = FileFriendStore(file)
        original.forEach { store.put(it) }

        // A new instance over the same file = a process restart.
        val reloaded = FileFriendStore(file)
        assertEquals(original, reloaded.all())
        original.forEach { assertEquals(it, reloaded.get(it.handle)) }
    }

    @Test
    fun `blocked flag survives a restart and the gate stays shut`() {
        val file = tempStoreFile()
        val gate = FriendGate(FileFriendStore(file), ownHandle = { "mina7" }, clock = { 5_000L })
        gate.receiveRequest("rafi2")
        gate.block("rafi2")
        assertTrue(gate.isBlocked("rafi2"))

        // Restart: new store and gate over the same file.
        val gate2 = FriendGate(FileFriendStore(file), ownHandle = { "mina7" }, clock = { 6_000L })
        assertTrue(gate2.isBlocked("rafi2"))
        assertEquals(FriendRelation.State.NONE, gate2.stateFor("rafi2"))
        assertFalse(gate2.canMessage("rafi2"))
        // And a fresh request from the blocked handle is still dropped silently.
        assertEquals(FriendGate.ReceiveResult.SilentlyIgnored, gate2.receiveRequest("rafi2"))
    }

    @Test
    fun `relation transitions and removals are persisted`() {
        val file = tempStoreFile()
        val store = FileFriendStore(file)
        store.put(relation("mina7", FriendRelation.State.REQUEST_SENT, updatedAt = 100L))
        // Same handle, later state: the newer record replaces the older.
        store.put(relation("mina7", FriendRelation.State.FRIENDS, updatedAt = 200L))
        store.put(relation("rafi2", FriendRelation.State.FRIENDS, updatedAt = 300L))
        store.remove("rafi2")

        val reloaded = FileFriendStore(file)
        assertEquals(
            listOf(relation("mina7", FriendRelation.State.FRIENDS, updatedAt = 200L)),
            reloaded.all()
        )
        assertNull(reloaded.get("rafi2"))
    }

    @Test
    fun `gate transitions survive a restart mid-handshake`() {
        val file = tempStoreFile()
        val gate = FriendGate(FileFriendStore(file), ownHandle = { "mina7" }, clock = { 7_000L })
        assertEquals(FriendGate.SendResult.Sent, gate.sendRequest("rafi2"))

        // Restart before the answer arrives: the outstanding request is still there.
        val gate2 = FriendGate(FileFriendStore(file), ownHandle = { "mina7" }, clock = { 8_000L })
        assertEquals(FriendRelation.State.REQUEST_SENT, gate2.stateFor("rafi2"))
        assertEquals(listOf("rafi2"), gate2.outgoingRequests().map { it.handle })

        assertTrue(gate2.receiveAcceptance("rafi2"))
        val gate3 = FriendGate(FileFriendStore(file), ownHandle = { "mina7" }, clock = { 9_000L })
        assertEquals(FriendRelation.State.FRIENDS, gate3.stateFor("rafi2"))
        assertTrue(gate3.canMessage("rafi2"))
    }

    @Test
    fun `corrupt lines are skipped and readable records recovered`() {
        val file = tempStoreFile()
        file.writeText(
            listOf(
                FileFriendStore.HEADER,
                "mina7|FRIENDS|0|111",
                "garbage line with no fields",
                "rafi2|REQUEST_RECEIVED|0|222",
                "bad1|NOT_A_STATE|0|333",
                "bad2|FRIENDS|maybe|444",
                "bad3|FRIENDS|0|notanumber",
                "BAD HANDLE!|FRIENDS|0|555",
                "tonu3|NONE|1|666"
            ).joinToString("\n") + "\n"
        )

        // Recovery policy: valid records load, malformed lines are dropped,
        // and nothing throws.
        val store = FileFriendStore(file)
        assertEquals(listOf("mina7", "rafi2", "tonu3"), store.all().map { it.handle })
        assertEquals(FriendRelation.State.FRIENDS, store.get("mina7")?.state)
        assertTrue(store.get("tonu3")?.blocked == true)

        // The store stays writable, and the next load is clean.
        store.put(relation("nila8", FriendRelation.State.FRIENDS, updatedAt = 888L))
        val reloaded = FileFriendStore(file)
        assertEquals(listOf("mina7", "rafi2", "tonu3", "nila8"), reloaded.all().map { it.handle })
    }

    @Test
    fun `truncated last line is dropped, earlier records kept`() {
        val file = tempStoreFile()
        // Simulates a torn write: the file ends mid-record.
        file.writeText(FileFriendStore.HEADER + "\nmina7|FRIENDS|0|111\nrafi2|REQUEST_RE")

        val store = FileFriendStore(file)
        assertEquals(listOf("mina7"), store.all().map { it.handle })
    }

    @Test
    fun `file without this format's header starts clean and self-heals`() {
        val file = tempStoreFile()
        file.writeText("some other app's file\nmina7|FRIENDS|0|111\n")

        // Unknown format: nothing is guessed at, the store starts clean.
        val store = FileFriendStore(file)
        assertTrue(store.all().isEmpty())

        // The first mutation rewrites the file in this format.
        store.put(relation("mina7", FriendRelation.State.FRIENDS, updatedAt = 111L))
        assertTrue(file.readText().startsWith(FileFriendStore.HEADER))
        assertEquals(listOf("mina7"), FileFriendStore(file).all().map { it.handle })
    }

    @Test
    fun `unreadable storage never crashes construction or use`() {
        val dir = Files.createTempDirectory("bitsmsg-friends-test").toFile()
        dir.deleteOnExit()
        // The "file" is a directory: reads and writes both fail.
        val store = FileFriendStore(dir)
        assertTrue(store.all().isEmpty())
        store.put(relation("mina7", FriendRelation.State.FRIENDS))
        // In-memory the mutation still holds; disk simply could not take it.
        assertEquals(listOf("mina7"), store.all().map { it.handle })
    }

    @Test
    fun `clear empties the store and deletes the file`() {
        val file = tempStoreFile()
        val store = FileFriendStore(file)
        store.put(relation("mina7", FriendRelation.State.FRIENDS))
        store.put(relation("rafi2", FriendRelation.State.REQUEST_RECEIVED))
        assertTrue(file.isFile)

        assertTrue(store.clear())
        assertTrue(store.all().isEmpty())
        assertNull(store.get("mina7"))
        assertFalse(file.exists())

        // A fresh store over the same path is a first run, not a resurrection.
        assertTrue(FileFriendStore(file).all().isEmpty())
    }

    @Test
    fun `clear on a never-written store is harmless and true`() {
        val file = tempStoreFile()
        val store = FileFriendStore(file)

        assertTrue(store.clear())
        assertTrue(store.all().isEmpty())
        assertFalse(file.exists())
    }

    @Test
    fun `store stays usable after clear - only post-clear relations persist`() {
        val file = tempStoreFile()
        val store = FileFriendStore(file)
        store.put(relation("mina7", FriendRelation.State.FRIENDS))
        assertTrue(store.clear())

        // A caller still holding this store writes only what came after
        // the wipe: the cleared relations cannot come back.
        store.put(relation("nila8", FriendRelation.State.REQUEST_SENT, updatedAt = 999L))
        val reloaded = FileFriendStore(file)
        assertEquals(
            listOf(relation("nila8", FriendRelation.State.REQUEST_SENT, updatedAt = 999L)),
            reloaded.all()
        )
    }

    @Test
    fun `clear removes the temp file too`() {
        val file = tempStoreFile()
        val store = FileFriendStore(file)
        store.put(relation("mina7", FriendRelation.State.FRIENDS))
        // A leftover half-written copy from an interrupted persist.
        val temp = File(file.parentFile, file.name + ".tmp")
        temp.writeText("mina7|FRIENDS|0|1735689600000\n")
        assertTrue(temp.isFile)

        assertTrue(store.clear())
        assertFalse(file.exists())
        assertFalse(temp.exists())
    }
}
