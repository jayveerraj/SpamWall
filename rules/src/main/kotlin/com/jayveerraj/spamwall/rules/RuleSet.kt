package com.jayveerraj.spamwall.rules

/** A rule as the matcher sees it, independent of where it is stored. */
data class RuleSpec(
    val id: Long,
    val pattern: String,
    val action: RuleAction,
    val label: String = "",
    /** Name of the subscribed list the rule came from, or null for the user's own rules. */
    val source: String? = null,
    val scope: RuleScope = RuleScope.BOTH,
)

/**
 * Enabled rules compiled for fast lookup during the 5 seconds Android gives a screening app.
 * Exact numbers, prefixes and exact sender names are hash lookups; only real patterns are tested
 * one by one.
 *
 * When several rules match, the strongest action wins: [RuleAction.ALLOW] over [RuleAction.BLOCK]
 * over [RuleAction.SILENCE]. An allow rule is therefore always a safe way to rescue a number.
 */
class RuleSet private constructor(
    private val exact: Map<String, RuleSpec>,
    private val prefixes: Map<String, RuleSpec>,
    private val longestPrefix: Int,
    private val patterns: List<Pair<NumberPattern, RuleSpec>>,
    private val senders: Map<String, RuleSpec>,
    private val senderPatterns: List<Pair<SenderPattern, RuleSpec>>,
    /** Number of rules compiled. */
    val size: Int,
    /** Rules skipped because their pattern is invalid. */
    val invalidCount: Int,
) {
    /** The strongest rule matching a phone number's [digits] (see [NormalizedNumber.digits]). */
    fun match(digits: String): RuleSpec? {
        var best: RuleSpec? = null
        fun consider(rule: RuleSpec) {
            if (rank(rule.action) > rank(best?.action)) best = rule
        }

        exact[digits]?.let(::consider)
        for (length in 0..minOf(digits.length, longestPrefix)) {
            prefixes[digits.substring(0, length)]?.let(::consider)
        }
        for ((pattern, rule) in patterns) {
            if (best?.action == RuleAction.ALLOW) break
            if (rank(rule.action) > rank(best?.action) && pattern.matches(digits)) consider(rule)
        }
        return best
    }

    /** The strongest rule matching a message's sender name, such as `AD-HDFCBK`. */
    fun matchSender(name: String): RuleSpec? {
        val normalized = SenderId.normalize(name)
        var best = senders[normalized]
        for ((pattern, rule) in senderPatterns) {
            if (best?.action == RuleAction.ALLOW) break
            if (rank(rule.action) > rank(best?.action) && pattern.matches(normalized)) best = rule
        }
        return best
    }

    companion object {
        val EMPTY = compile(emptyList())

        internal fun rank(action: RuleAction?): Int = when (action) {
            null -> 0
            RuleAction.SILENCE -> 1
            RuleAction.BLOCK -> 2
            RuleAction.ALLOW -> 3
        }

        /** Compiles the [rules] that apply to [channel], or all of them when [channel] is null. */
        fun compile(rules: Iterable<RuleSpec>, channel: Channel? = null): RuleSet = build(parse(rules), channel)

        internal class Parsed(val rules: List<Pair<RulePattern, RuleSpec>>, val invalid: Int)

        internal fun parse(rules: Iterable<RuleSpec>): Parsed {
            val parsed = ArrayList<Pair<RulePattern, RuleSpec>>()
            var invalid = 0
            for (rule in rules) {
                try {
                    parsed += RulePattern.parse(rule.pattern) to rule
                } catch (_: IllegalArgumentException) {
                    invalid++
                }
            }
            return Parsed(parsed, invalid)
        }

        internal fun build(parsed: Parsed, channel: Channel?): RuleSet {
            val exact = HashMap<String, RuleSpec>()
            val prefixes = HashMap<String, RuleSpec>()
            val patterns = ArrayList<Pair<NumberPattern, RuleSpec>>()
            val senders = HashMap<String, RuleSpec>()
            val senderPatterns = ArrayList<Pair<SenderPattern, RuleSpec>>()
            var count = 0

            fun MutableMap<String, RuleSpec>.putStrongest(key: String, rule: RuleSpec) {
                val existing = this[key]
                if (existing == null || rank(rule.action) > rank(existing.action)) this[key] = rule
            }

            for ((pattern, rule) in parsed.rules) {
                if (channel != null && !rule.scope.covers(channel)) continue
                count++
                when (pattern) {
                    is RulePattern.Number -> when (val number = pattern.pattern) {
                        is NumberPattern.Exact -> exact.putStrongest(number.digits, rule)
                        is NumberPattern.Prefix -> prefixes.putStrongest(number.digits, rule)
                        is NumberPattern.Pattern -> patterns += number to rule
                    }
                    is RulePattern.Sender -> when (val sender = pattern.pattern) {
                        is SenderPattern.Exact -> senders.putStrongest(sender.name, rule)
                        is SenderPattern.Wildcard -> senderPatterns += sender to rule
                    }
                }
            }
            // Strongest first, so the loops in match() and matchSender() can stop at the first allow.
            patterns.sortByDescending { rank(it.second.action) }
            senderPatterns.sortByDescending { rank(it.second.action) }

            return RuleSet(
                exact = exact,
                prefixes = prefixes,
                longestPrefix = prefixes.keys.maxOfOrNull { it.length } ?: 0,
                patterns = patterns,
                senders = senders,
                senderPatterns = senderPatterns,
                size = count,
                invalidCount = parsed.invalid,
            )
        }
    }
}

/** The rules compiled once per [Channel], since a rule may apply to calls only or to messages only. */
class RuleSets private constructor(
    val calls: RuleSet,
    val messages: RuleSet,
    /** Number of valid rules, whatever they apply to. */
    val size: Int,
    /** Rules skipped because their pattern is invalid. */
    val invalidCount: Int,
) {
    fun forChannel(channel: Channel): RuleSet = when (channel) {
        Channel.CALL -> calls
        Channel.MESSAGE -> messages
    }

    companion object {
        val EMPTY = compile(emptyList())

        fun compile(rules: Iterable<RuleSpec>): RuleSets {
            val parsed = RuleSet.parse(rules)
            return RuleSets(
                calls = RuleSet.build(parsed, Channel.CALL),
                messages = RuleSet.build(parsed, Channel.MESSAGE),
                size = parsed.rules.size,
                invalidCount = parsed.invalid,
            )
        }
    }
}
