package com.bitchat.android.identity

import android.content.Context
import com.bitchat.android.contacts.FileFriendStore
import com.bitchat.android.contacts.FriendGate
import java.io.File

/**
 * The one app-level [FriendGate]: built once per process, beside
 * [HandleClaimManager] in the identity layer, and shared by every screen
 * that touches friend requests.
 *
 * The gate is backed by a [FileFriendStore] over [FRIENDS_FILE_NAME] in
 * the app's private files directory — the same storage area the identity
 * layer lives in — so the friend list survives restarts, and the panic
 * wipe removes it together with the identity it belongs to (see
 * [clearOnPanic], which the panic flow in ChatViewModel calls as one of
 * its wipe stages).
 *
 * The gate's own-handle check reads the *live* handle claim through a
 * [HandleClaimManager] over the same identity storage, so claiming or
 * releasing a handle later needs no rewiring here: the next check sees
 * the new claim.
 */
object FriendGateProvider {

    /** The friends file, inside the app's private files directory. */
    const val FRIENDS_FILE_NAME = "bitsmsg_friends_v1.txt"

    private val lock = Any()

    @Volatile
    private var gate: FriendGate? = null

    @Volatile
    private var store: FileFriendStore? = null

    /** The file the production gate persists to. */
    fun friendsFile(context: Context): File =
        File(context.applicationContext.filesDir, FRIENDS_FILE_NAME)

    /** The shared gate, constructed on first use. */
    fun get(context: Context): FriendGate {
        gate?.let { return it }
        return synchronized(lock) {
            gate ?: build(context.applicationContext).also { built -> gate = built }
        }
    }

    private fun build(context: Context): FriendGate {
        val fileStore = FileFriendStore(friendsFile(context))
        store = fileStore
        val claimManager = HandleClaimManager(SecureIdentityStateManager(context))
        return FriendGate(
            store = fileStore,
            ownHandle = { claimManager.currentClaim()?.handle }
        )
    }

    /**
     * Panic wipe: the friend list dies with the identity.
     *
     * The live store is cleared in place first (its in-memory state is
     * emptied and its file deleted), so even a caller still holding the
     * old gate sees an empty list and can never write the wiped
     * relations back. The singleton is then dropped, so the next [get]
     * builds a fresh gate over the now-absent file. When no gate was
     * ever built in this process, the file is deleted directly.
     *
     * Returns true only when the friends file is actually gone.
     */
    fun clearOnPanic(context: Context): Boolean {
        val file = friendsFile(context)
        return synchronized(lock) {
            val liveStore = store
            val cleared = if (liveStore != null) {
                liveStore.clear()
            } else {
                deleteFriendsFile(file)
            }
            gate = null
            store = null
            cleared && !file.exists()
        }
    }

    /** Delete the friends file (and any temp sibling) without a store. */
    private fun deleteFriendsFile(file: File): Boolean {
        // The temp name mirrors FileFriendStore's TEMP_SUFFIX (".tmp"):
        // a half-written copy of the list must not survive the wipe.
        try {
            File(file.parentFile, file.name + ".tmp").delete()
        } catch (_: Exception) {
            // The existence check below is the verdict that matters.
        }
        return try {
            !file.exists() || file.delete()
        } catch (_: Exception) {
            false
        }
    }
}
