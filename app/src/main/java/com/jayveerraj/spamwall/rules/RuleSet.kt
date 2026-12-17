package com.jayveerraj.spamwall.rules

/** A rule as the matcher sees it, independent of where it is stored. */
data class RuleSpec(
    val id: Long,
    val pattern: String,
    val action: RuleAction,
    val label: String = "",
    /** Name of the subscribed list the rule came from, or null for the user's own rules. */
    val source: String? = null,
)

/**
 * All enabled rules compiled for fast lookup during the 5 seconds Android gives a screening app.
 * Exact numbers and prefixes are hash lookups; only real patterns are tested one by one.
 *
 * When several rules match, the strongest action wins: [RuleAction.ALLOW] over [RuleAction.BLOCK]
 * over [RuleAction.SILENCE]. An allow rule is therefore always a safe way to rescue a number.
 */
class RuleSet private constructor(
    private val exact: Map<String, RuleSpec>,
    private val prefixes: Map<String, RuleSpec>,
    private val longestPrefix: Int,
    private val patterns: List<Pair<NumberPattern, RuleSpec>>,
    /** Number of rules compiled. */
    val size: Int,
    /** Rules skipped because their pattern is invalid. */
    val invalidCount: Int,
) {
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

    companion object {
        val EMPTY = compile(emptyList())

        private fun rank(action: RuleAction?): Int = when (action) {
            null -> 0
            RuleAction.SILENCE -> 1
            RuleAction.BLOCK -> 2
            RuleAction.ALLOW -> 3
        }

        fun compile(rules: Iterable<RuleSpec>): RuleSet {
            val exact = HashMap<String, RuleSpec>()
            val prefixes = HashMap<String, RuleSpec>()
            val patterns = ArrayList<Pair<NumberPattern, RuleSpec>>()
            var count = 0
            var invalid = 0

            fun MutableMap<String, RuleSpec>.putStrongest(key: String, rule: RuleSpec) {
                val existing = this[key]
                if (existing == null || rank(rule.action) > rank(existing.action)) this[key] = rule
            }

            for (rule in rules) {
                val pattern = try {
                    NumberPattern.parse(rule.pattern)
                } catch (_: IllegalArgumentException) {
                    invalid++
                    continue
                }
                count++
                when (pattern) {
                    is NumberPattern.Exact -> exact.putStrongest(pattern.digits, rule)
                    is NumberPattern.Prefix -> prefixes.putStrongest(pattern.digits, rule)
                    is NumberPattern.Pattern -> patterns += pattern to rule
                }
            }
            // Strongest first, so the loop in match() can stop at the first allow.
            patterns.sortByDescending { rank(it.second.action) }

            return RuleSet(
                exact = exact,
                prefixes = prefixes,
                longestPrefix = prefixes.keys.maxOfOrNull { it.length } ?: 0,
                patterns = patterns,
                size = count,
                invalidCount = invalid,
            )
        }
    }
}
