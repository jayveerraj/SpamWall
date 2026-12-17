package com.jayveerraj.spamwall.rules

/** What happens to a call whose number matches a rule. */
enum class RuleAction {
    /** Reject the call; the caller hears it end, the phone never rings. */
    BLOCK,

    /** Let the call through without ringing or vibrating; it still shows up on screen. */
    SILENCE,

    /** Always let the call ring, overriding any block or silence rule. */
    ALLOW;

    companion object {
        fun parse(text: String): RuleAction? = entries.firstOrNull { it.name.equals(text.trim(), ignoreCase = true) }
    }
}
