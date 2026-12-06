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
 * bitsmsg-friends-v2
 * mina7|FRIENDS|0|1735689600000|9f2c…|…|
 * rafi2|REQUEST_RECEIVED|0|1735689601000|||9f2c…
 * spammer9|NONE|1|1735689602000|||
 * ```
 *
 * Fields are `handle|state|blocked|updatedAtMillis|pinned|pending|lastSeen`,
 * with blocked as `1`/`0` and the three fingerprint fields empty when
 * unset (fingerprints are lowercase hex, so they can never contain the
 * separator or a newline; handles are `[a-z0-9_]` only, see
 * HandleRules). The v2 fields carry the fingerprint pins
 * (docs/IDENTITY_PINNING.md). Files written by v1 — header
 * `bitsmsg-friends-v1`, four fields per line — still load: their
 * records simply have no pins yet, and the next mutation rewrites the
 * file as v2. A line with a field count from neither format, or a
 * fingerprint field that is not a normalized fingerprint, is malformed
 * and skipped like any other corrupt line: a torn record is never
 * guessed at, and a corrupt pin must never become a wrong pin.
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
        if (lines.firstOrNull() != HEADER && lines.firstOrNull() != LEGACY_HEADER) return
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
        const val HEADER = "bitsmsg-friends-v2"

        /** The pre-pinning format; read for migration, never written. */
        const val LEGACY_HEADER = "bitsmsg-friends-v1"
        private const val FIELD_SEPARATOR = "|"
        private const val TEMP_SUFFIX = ".tmp"

        /**
         * One record as one storage line:
         * `handle|STATE|blocked|millis|pinned|pending|lastSeen`, the
         * fingerprint fields empty when unset.
         */
        fun serialize(relation: FriendRelation): String = listOf(
            relation.handle,
            relation.state.name,
            if (relation.blocked) "1" else "0",
            relation.updatedAtMillis.toString(),
            relation.pinnedFingerprint ?: "",
            relation.pendingFingerprint ?: "",
            relation.lastSeenFingerprint ?: ""
        ).joinToString(FIELD_SEPARATOR)

        /**
         * Parse one storage line; null on any malformed or out-of-rules
         * field. Accepts the v1 four-field shape (no fingerprint
         * fields) as well as the v2 seven-field shape, under either
         * header — recovery stays per-line, as the class doc promises.
         */
        fun deserialize(line: String): FriendRelation? {
            val parts = line.split(FIELD_SEPARATOR)
            if (parts.size != 4 && parts.size != 7) return null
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
            if (parts.size == 4) return FriendRelation(handle, state, blocked, updatedAt)
            val pinned = fingerprintField(parts[4]) ?: return null
            val pending = fingerprintField(parts[5]) ?: return null
            val lastSeen = fingerprintField(parts[6]) ?: return null
            return FriendRelation(
                handle = handle,
                state = state,
                blocked = blocked,
                updatedAtMillis = updatedAt,
                pinnedFingerprint = pinned.value,
                pendingFingerprint = pending.value,
                lastSeenFingerprint = lastSeen.value
            )
        }

        /** A present-but-invalid fingerprint field poisons the line. */
        private fun fingerprintField(raw: String): ValidatedFingerprint? = when {
            raw.isEmpty() -> ValidatedFingerprint(null)
            Fingerprints.isNormalized(raw) -> ValidatedFingerprint(raw)
            else -> null
        }

        private class ValidatedFingerprint(val value: String?)
    }
}
