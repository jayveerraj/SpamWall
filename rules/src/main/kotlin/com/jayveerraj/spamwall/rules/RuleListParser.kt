package com.jayveerraj.spamwall.rules

data class ParsedRule(val pattern: String, val action: RuleAction, val label: String, val scope: RuleScope = RuleScope.BOTH)

data class ParseResult(
    val rules: List<ParsedRule>,
    /** Lines ignored because the pattern or action was invalid. */
    val skipped: Int,
    /** True when the list had more than the allowed number of rules and the rest was dropped. */
    val truncated: Boolean,
)

/**
 * Parses a rule list, as hosted for example in the `lists/` folder of the SpamWall repository:
 *
 * ```
 * # comments and blank lines are ignored
 * pattern,action,label,scope
 * +91 140*,silence,TRAI telemarketing series
 * "/^92\d{10}$/",block,"Pakistan mobiles, all"
 * sender:*-P,silence,Promotional senders,messages
 * +91 98765 43210
 * ```
 *
 * The header line is optional; without it the columns are `pattern,action,label,scope`. A missing
 * action means `block`; a missing scope means `both` (calls and messages), otherwise `calls` or
 * `messages`. A plain text file with one number per line is therefore a valid list too.
 * Fields containing commas are quoted CSV-style, with `""` for a literal quote.
 */
object RuleListParser {
    const val MAX_RULES = 200_000

    fun parse(lines: Sequence<String>, maxRules: Int = MAX_RULES): ParseResult {
        val rules = ArrayList<ParsedRule>()
        var skipped = 0
        var truncated = false
        var columns: Columns? = null

        for (rawLine in lines) {
            val line = rawLine.trim().removePrefix("\uFEFF")
            if (line.isEmpty() || line.startsWith('#')) continue

            val fields = splitCsvLine(line)
            if (columns == null) {
                columns = Columns.fromHeader(fields)
                if (columns != null) continue
                columns = Columns.DEFAULT
            }

            val pattern = fields.getOrNull(columns.pattern)?.trim().orEmpty()
            val actionText = columns.action?.let { fields.getOrNull(it) }?.trim().orEmpty()
            val action = if (actionText.isEmpty()) RuleAction.BLOCK else RuleAction.parse(actionText)
            val scope = RuleScope.parse(columns.scope?.let { fields.getOrNull(it) }.orEmpty())
            if (action == null || scope == null || !RulePattern.isValid(pattern)) {
                skipped++
                continue
            }
            if (rules.size >= maxRules) {
                truncated = true
                break
            }
            val label = columns.label?.let { fields.getOrNull(it) }?.trim().orEmpty()
            rules += ParsedRule(pattern, action, label, scope)
        }
        return ParseResult(rules, skipped, truncated)
    }

    internal fun splitCsvLine(line: String): List<String> {
        val fields = ArrayList<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                inQuotes && c == '"' && line.getOrNull(i + 1) == '"' -> {
                    current.append('"')
                    i++
                }
                c == '"' && (inQuotes || current.isBlank()) -> {
                    if (!inQuotes) current.clear()
                    inQuotes = !inQuotes
                }
                c == ',' && !inQuotes -> {
                    fields += current.toString()
                    current.clear()
                }
                else -> current.append(c)
            }
            i++
        }
        fields += current.toString()
        return fields
    }

    private class Columns(val pattern: Int, val action: Int?, val label: Int?, val scope: Int?) {
        companion object {
            val DEFAULT = Columns(0, 1, 2, 3)

            fun fromHeader(fields: List<String>): Columns? {
                val names = fields.map { it.trim().lowercase() }
                val pattern = names.indexOf("pattern").takeIf { it >= 0 } ?: return null
                val action = names.indexOf("action").takeIf { it >= 0 }
                val label = names.indexOfFirst { it == "label" || it == "description" }.takeIf { it >= 0 }
                val scope = names.indexOf("scope").takeIf { it >= 0 }
                return Columns(pattern, action, label, scope)
            }
        }
    }
}
