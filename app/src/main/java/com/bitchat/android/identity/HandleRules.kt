package com.bitchat.android.identity

/**
 * BitsMsg @handle rules — the Keet model, locked by the product owner
 * (2026-12-01):
 *
 * - at least [MIN_LENGTH] characters
 * - at least one letter and at least one number (the owner's own Keet
 *   handle, @itspobitra6, is the reference shape)
 * - digits append directly to the name — no underscore requirement and no
 *   "-CODE" suffix; the cryptographic key, not the handle, is the identity
 * - letters, digits and underscore only, so a handle is always a single
 *   safe token in text, links and the future claim board
 *
 * Pure Kotlin with no Android dependencies, so the rules are unit-testable
 * on the JVM and reusable by the future public claim board checker.
 */
object HandleRules {

    const val MIN_LENGTH = 3
    const val MAX_LENGTH = 24

    enum class Error {
        EMPTY,
        TOO_SHORT,
        TOO_LONG,
        INVALID_CHARACTERS,
        NO_LETTER,
        NO_NUMBER
    }

    /**
     * Canonical form of a handle as typed by a user: surrounding space and
     * one leading "@" removed, lowercased. Handles are case-insensitive;
     * the lowercase form is what gets claimed, stored and compared.
     */
    fun normalize(raw: String): String =
        raw.trim().removePrefix("@").trim().lowercase()

    /** The first rule [handle] breaks, or null when the handle is valid. */
    fun errorFor(handle: String): Error? {
        val normalized = normalize(handle)
        if (normalized.isEmpty()) return Error.EMPTY
        if (normalized.length < MIN_LENGTH) return Error.TOO_SHORT
        if (normalized.length > MAX_LENGTH) return Error.TOO_LONG
        if (!normalized.all { it in 'a'..'z' || it in '0'..'9' || it == '_' }) {
            return Error.INVALID_CHARACTERS
        }
        if (normalized.none { it in 'a'..'z' }) return Error.NO_LETTER
        if (normalized.none { it in '0'..'9' }) return Error.NO_NUMBER
        return null
    }

    fun isValid(handle: String): Boolean = errorFor(handle) == null

    /**
     * Keet-style variants of [handle]: the letter stem with digits appended
     * directly (pobitra -> pobitra1, pobitra2, ...). Candidates that are
     * invalid, already in [taken], or equal to the input are skipped, so the
     * same function serves the local "ideas" row today and the claim board's
     * availability check later — the board just passes a bigger [taken] set.
     */
    fun suggestVariants(handle: String, taken: Set<String> = emptySet(), count: Int = 5): List<String> {
        if (count <= 0) return emptyList()
        val normalized = normalize(handle)
        val stem = normalized.trimEnd { it in '0'..'9' }
            .ifEmpty { normalized.filter { it in 'a'..'z' } }
        if (stem.isEmpty()) return emptyList()

        val blocked = taken.mapTo(mutableSetOf()) { normalize(it) }
        blocked += normalized

        val suggestions = LinkedHashSet<String>()
        var suffix = 1
        while (suggestions.size < count && suffix <= 9999) {
            val candidate = stem + suffix
            if (candidate.length <= MAX_LENGTH && isValid(candidate) && candidate !in blocked) {
                suggestions += candidate
            }
            suffix++
        }
        return suggestions.toList()
    }
}
