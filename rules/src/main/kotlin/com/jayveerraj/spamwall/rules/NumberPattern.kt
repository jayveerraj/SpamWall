package com.jayveerraj.spamwall.rules

/**
 * A phone-number pattern, matched against the number's digits in international form without the
 * leading `+` (e.g. `919876543210` for +91 98765 43210).
 *
 * Syntax:
 * - `+91 98765 43210` — exactly this number. Spaces, dashes, dots, brackets and the `+` are ignored.
 * - `+91 140*` — every number starting with these digits. `*` alone matches every number.
 * - `+91 98765 432??` — `?` stands for exactly one digit, `*` for any number of digits.
 * - `/^92\d{10}$/` — a regular expression between slashes, for anything the above can't express.
 *   It is searched within the digits, so use `^` and `$` to anchor it.
 */
sealed class NumberPattern {
    data class Exact(val digits: String) : NumberPattern()
    data class Prefix(val digits: String) : NumberPattern()
    class Pattern(val regex: Regex) : NumberPattern()

    fun matches(digits: String): Boolean = when (this) {
        is Exact -> digits == this.digits
        is Prefix -> digits.startsWith(this.digits)
        is Pattern -> regex.containsMatchIn(digits)
    }

    companion object {
        private val IGNORED = setOf(' ', '-', '.', '(', ')', '+', '\t')

        /** Throws [IllegalArgumentException] with a user-readable message if [text] is not a valid pattern. */
        fun parse(text: String): NumberPattern {
            val trimmed = text.trim()
            require(trimmed.isNotEmpty()) { "Pattern is empty" }

            if (trimmed.length > 2 && trimmed.startsWith('/') && trimmed.endsWith('/')) {
                val source = trimmed.substring(1, trimmed.length - 1)
                val regex = try {
                    Regex(source)
                } catch (e: Exception) {
                    throw IllegalArgumentException("Invalid regular expression: ${e.message?.lineSequence()?.first()}")
                }
                return Pattern(regex)
            }

            val cleaned = trimmed.filterNot { it in IGNORED }
            require(cleaned.isNotEmpty()) { "Pattern has no digits" }
            cleaned.firstOrNull { !it.isDigit() && it != '*' && it != '?' }?.let {
                throw IllegalArgumentException(
                    "Unexpected character '$it'. Use digits, * and ?, /regex/, or ${SenderPattern.PREFIX}NAME for a message sender"
                )
            }

            val firstWildcard = cleaned.indexOfFirst { it == '*' || it == '?' }
            return when {
                firstWildcard < 0 -> Exact(cleaned)
                firstWildcard == cleaned.length - 1 && cleaned.last() == '*' -> Prefix(cleaned.dropLast(1))
                else -> Pattern(Regex(cleaned.map { c ->
                    when (c) {
                        '*' -> "\\d*"
                        '?' -> "\\d"
                        else -> c.toString()
                    }
                }.joinToString("", prefix = "^", postfix = "$")))
            }
        }

        fun isValid(text: String): Boolean = runCatching { parse(text) }.isSuccess
    }
}
