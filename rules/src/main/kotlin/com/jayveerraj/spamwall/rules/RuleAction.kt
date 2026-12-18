package com.jayveerraj.spamwall.rules

/** What happens to a call or message whose sender matches a rule. */
enum class RuleAction {
    /** Reject the call, so the phone never rings; a connected messaging app keeps the message out of the inbox. */
    BLOCK,

    /** Let the call or message through without ringing, vibrating or notifying; it still shows up on screen. */
    SILENCE,

    /** Always let the call ring or the message notify, overriding any block or silence rule. */
    ALLOW;

    companion object {
        fun parse(text: String): RuleAction? = entries.firstOrNull { it.name.equals(text.trim(), ignoreCase = true) }
    }
}
