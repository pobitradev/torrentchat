package com.bitchat.android.contacts

import com.bitchat.android.identity.HandleRules
import java.io.File
import java.io.FileOutputStream

/**
 * Durable [FriendStore]: the friend-gate relations kept in one small
 * text file, so the gate's state survives process death and reboots.
 *
 * Pure Kotlin/JVM (java.io only, no Android dependencies) so the whole
 * persistence behaviour is unit-testable on the JVM. The Android wiring
 * slice decides which [file] this gets — it must be a file inside the
 * same storage the panic wipe clears (alongside the identity
 * preferences, as [FriendStore] describes), so wiping the identity
 * wipes the friend list with it.
 *
 * On-disk format — a version header, then one record per line, in the
 * same hand-rolled, strictly-validated style as the handle claim's
 * storage form (see HandleClaim):
 *
 * ```
 * bitsmsg-friends-v1
 * mina7|FRIENDS|0|1735689600000
 * rafi2|REQUEST_RECEIVED|0|1735689601000
 * spammer9|NONE|1|1735689602000
 * ```
 *
 * Fields are `handle|state|blocked|updatedAtMillis`, with blocked as
 * `1`/`0`. No escaping is needed or supported: a normalized handle is
 * `[a-z0-9_]` only (see HandleRules), so it can never contain the
 * separator or a newline.
 *
 * Durability: every mutation rewrites the whole file (a friend list is
 * tiny; a full rewrite is the simplest correct thing) through a sibling
 * temp file that is flushed, fsynced and renamed over the target, so a
 * crash mid-write leaves either the old file or the new one — never a
 * torn one. If a write still fails (storage gone), the in-memory state
 * is kept and the next successful mutation rewrites everything: the
 * store degrades like the identity layer does instead of taking the
 * caller down.
 *
 * Loading never crashes. A missing file is a first run: an empty store.
 * A file whose header is not this format's is not guessed at — the
 * store starts clean (a later mutation rewrites it in this format).
 * After a valid header, malformed lines are skipped and every readable
 * record is recovered, so one torn line cannot take the whole list
 * down. A repeated handle keeps its last line, matching [put].
 *
 * All operations are synchronized: the gate may be called from any
 * thread, and the in-memory map is the single source the file mirrors.
 */
class FileFriendStore(private val file: File) : FriendStore {

    private val lock = Any()
    private val relations = LinkedHashMap<String, FriendRelation>()

    init {
        load()
    }

    override fun get(handle: String): FriendRelation? = synchronized(lock) {
        relations[handle]
    }

    override fun put(relation: FriendRelation) {
        synchronized(lock) {
            relations[relation.handle] = relation
            persist()
        }
    }

    override fun remove(handle: String) {
        synchronized(lock) {
            if (relations.remove(handle) != null) persist()
        }
    }

    override fun all(): List<FriendRelation> = synchronized(lock) {
        relations.values.toList()
    }

    /**
     * Forget everything: the in-memory relations and the file itself.
     *
     * This is the panic wipe's handle on the friend list. After a clear,
     * this store behaves like a first-run store — a later mutation writes
     * a fresh file holding only post-clear relations, so a stale caller
     * still holding this store cannot resurrect what was wiped. The temp
     * file goes too, so no half-written copy of the list survives either.
     *
     * Returns true only when the file is actually gone. If the delete
     * fails, the in-memory state is still cleared, but the records remain
     * on disk and the caller is told so — a wipe that did not land must
     * never be reported as one that did.
     */
    fun clear(): Boolean = synchronized(lock) {
        relations.clear()
        try {
            File(file.parentFile, file.name + TEMP_SUFFIX).delete()
        } catch (_: Exception) {
            // A leftover temp file is removed below only if it is the
            // target itself; failing that, the existence check decides.
        }
        val deleted = try {
            !file.exists() || file.delete()
        } catch (_: Exception) {
            false
        }
        deleted && !file.exists()
    }

    private fun load() {
        val lines = try {
            if (!file.isFile) return
            file.readLines(Charsets.UTF_8)
        } catch (_: Exception) {
            // Unreadable storage behaves like a first run, never a crash.
            return
        }
        if (lines.firstOrNull() != HEADER) return
        synchronized(lock) {
            for (line in lines.drop(1)) {
                if (line.isBlank()) continue
                val relation = deserialize(line) ?: continue
                relations[relation.handle] = relation
            }
        }
    }

    /** Write the whole store through a temp file + rename. Never throws. */
    private fun persist() {
        val text = buildString {
            append(HEADER).append('\n')
            for (relation in relations.values) {
                append(serialize(relation)).append('\n')
            }
        }
        try {
            file.parentFile?.mkdirs()
            val temp = File(file.parentFile, file.name + TEMP_SUFFIX)
            FileOutputStream(temp).use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
                out.flush()
                out.fd.sync()
            }
            if (!temp.renameTo(file)) {
                // Rename refused (odd filesystems): fall back to writing
                // the target directly rather than losing the mutation.
                file.writeText(text, Charsets.UTF_8)
                temp.delete()
            }
        } catch (_: Exception) {
            // Kept in memory; the next successful mutation rewrites all.
        }
    }

    companion object {
        const val HEADER = "bitsmsg-friends-v1"
        private const val FIELD_SEPARATOR = "|"
        private const val TEMP_SUFFIX = ".tmp"

        /** One record as one storage line: `handle|STATE|blocked|millis`. */
        fun serialize(relation: FriendRelation): String = listOf(
            relation.handle,
            relation.state.name,
            if (relation.blocked) "1" else "0",
            relation.updatedAtMillis.toString()
        ).joinToString(FIELD_SEPARATOR)

        /** Parse one storage line; null on any malformed or out-of-rules field. */
        fun deserialize(line: String): FriendRelation? {
            val parts = line.split(FIELD_SEPARATOR)
            if (parts.size != 4) return null
            val handle = parts[0]
            if (!HandleRules.isValid(handle) || handle != HandleRules.normalize(handle)) return null
            val state = FriendRelation.State.values()
                .firstOrNull { it.name == parts[1] } ?: return null
            val blocked = when (parts[2]) {
                "0" -> false
                "1" -> true
                else -> return null
            }
            val updatedAt = parts[3].toLongOrNull() ?: return null
            if (updatedAt < 0) return null
            return FriendRelation(handle, state, blocked, updatedAt)
        }
    }
}
