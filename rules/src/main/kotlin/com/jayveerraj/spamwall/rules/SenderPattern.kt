package com.jayveerraj.spamwall.rules

import java.util.Locale

/** Sender names: the text some messages come from instead of a phone number, like `AD-HDFCBK`. */
object SenderId {
    /** True when [raw] is a sender name rather than a phone number, i.e. it contains a letter. */
    fun isName(raw: String?): Boolean = raw != null && raw.any { it.isLetter() }

    /** The form sender names are matched in: upper case, without spaces. */
    fun normalize(raw: String): String = raw.filterNot { it.isWhitespace() }.uppercase(Locale.ROOT)
}

/**
 * A pattern for a message's sender name, written in rules as `sender:` followed by the name.
 * Letters are matched case-insensitively and spaces are ignored.
 *
 * - `sender:AD-HDFCBK` — exactly this sender.
 * - `sender:*HDFCBK*` — `*` stands for any characters, `?` for exactly one.
 * - `sender:*-P` — in India, every promotional sender (business senders end in -P, -S, -T or -G).
 *
 * Sender patterns only match sender names, never phone numbers: calls always have a number.
 */
sealed class SenderPattern {
    data class Exact(val name: String) : SenderPattern()
    class Wildcard(val regex: Regex) : SenderPattern()

    /** [name] must already be [SenderId.normalize]d. */
    fun matches(name: String): Boolean = when (this) {
        is Exact -> name == this.name
        is Wildcard -> regex.matches(name)
    }

    companion object {
        const val PREFIX = "sender:"

        /** True when [text] is written as a sender pattern, valid or not. */
        fun isSenderPattern(text: String): Boolean = text.trim().startsWith(PREFIX, ignoreCase = true)

        /** Parses a `sender:` pattern; throws [IllegalArgumentException] with a user-readable message. */
        fun parse(text: String): SenderPattern {
            val trimmed = text.trim()
            require(isSenderPattern(trimmed)) { "Sender patterns start with $PREFIX" }
            val name = SenderId.normalize(trimmed.substring(PREFIX.length))
            require(name.isNotEmpty()) { "Sender name is empty" }
            if (name.none { it == '*' || it == '?' }) return Exact(name)
            val regex = name.map { c ->
                when (c) {
                    '*' -> ".*"
                    '?' -> "."
                    else -> Regex.escape(c.toString())
                }
            }.joinToString("")
            return Wildcard(Regex(regex))
        }
    }
}

/** Any pattern a rule can hold: a phone number pattern, or a sender name pattern with `sender:`. */
sealed class RulePattern {
    data class Number(val pattern: NumberPattern) : RulePattern()
    data class Sender(val pattern: SenderPattern) : RulePattern()

    companion object {
        /** Throws [IllegalArgumentException] with a user-readable message if [text] is not a valid pattern. */
        fun parse(text: String): RulePattern =
            if (SenderPattern.isSenderPattern(text)) Sender(SenderPattern.parse(text)) else Number(NumberPattern.parse(text))

        fun isValid(text: String): Boolean = runCatching { parse(text) }.isSuccess
    }
}
