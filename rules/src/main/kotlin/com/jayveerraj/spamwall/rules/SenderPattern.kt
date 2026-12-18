package com.jayveerraj.spamwall.rules

import java.util.Locale

/** Sender names: the text some messages come from instead of a phone number, like `AD-HDFCBK`. */
object SenderId {
    /** True when [raw] is a sender name rather than a phone number, i.e. it contains a letter. */
    fun isName(raw: String?): Boolean = raw != null && raw.any { it.isLetter() }

    /** The form sender names are matched in: upper case, without spaces. */
    fun normalize(raw: String): String = raw.filterNot { it.isWhitespace() }.uppercase(Locale.ROOT)
}

/** The type of an Indian business message, shown since 2025 as the last letter of its sender name. */
enum class MessageType(val suffix: Char) {
    PROMOTIONAL('P'),
    SERVICE('S'),
    TRANSACTIONAL('T'),
    GOVERNMENT('G');

    companion object {
        fun of(suffix: Char): MessageType? = entries.firstOrNull { it.suffix == suffix.uppercaseChar() }
    }
}

/**
 * An Indian business sender name such as `AD-HDFCBK-S`: the operator and region that delivered
 * the message (`AD`, which differs from one message to the next), the [header] the business
 * registered (`HDFCBK`) and, since 2025, the message [type] (`S`).
 */
data class IndianSender(val header: String, val type: MessageType?) {
    /** A sender pattern for this business's messages of the same type, whichever operator delivers them. */
    fun pattern(): String = pattern(header, type)

    companion object {
        private val NAME = Regex("[A-Z]{2}-([A-Z0-9]+)(?:-([A-Z]))?")
        private val TYPED = Regex("(?:[A-Z]{2}-)?([A-Z0-9]*)(?:-([PSTG]))?")
        private val PATTERN = Regex("""\?\?-([A-Z0-9]*)\*(?:-([PSTG]))?""")

        /** Reads a sender name as received, e.g. `VM-HDFCBK-P`; null when it isn't an Indian business name. */
        fun parse(name: String): IndianSender? = read(NAME, SenderId.normalize(name))

        /** Reads what someone typed: `HDFCBK`, `HDFCBK-S` or a whole name like `AD-HDFCBK-S`. */
        fun parseTyped(text: String): IndianSender? = read(TYPED, SenderId.normalize(text))

        /**
         * `sender:??-HDFCBK*-P`: messages from any operator whose header starts with [header]
         * (any header when empty), of [type] (any type when null).
         */
        fun pattern(header: String, type: MessageType?): String =
            SenderPattern.PREFIX + "??-" + header + "*" + (type?.let { "-${it.suffix}" } ?: "")

        /** Reads back a pattern written by [pattern]; null for any other sender pattern. */
        fun fromPattern(pattern: String): IndianSender? {
            if (!SenderPattern.isSenderPattern(pattern)) return null
            return read(PATTERN, SenderId.normalize(pattern.trim().substring(SenderPattern.PREFIX.length)))
        }

        private fun read(format: Regex, text: String): IndianSender? {
            val match = format.matchEntire(text) ?: return null
            val suffix = match.groupValues[2]
            val type = if (suffix.isEmpty()) null else MessageType.of(suffix[0]) ?: return null
            return IndianSender(match.groupValues[1], type)
        }
    }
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

        /**
         * The pattern for a rule about the sender [name] of a message. Indian business names
         * change their operator prefix from one message to the next (`AD-HDFCBK-P`,
         * `VM-HDFCBK-P`), so for them it matches the same business and message type through any
         * operator; any other name is matched exactly.
         */
        fun forSender(name: String): String = IndianSender.parse(name)?.pattern() ?: (PREFIX + SenderId.normalize(name))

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
