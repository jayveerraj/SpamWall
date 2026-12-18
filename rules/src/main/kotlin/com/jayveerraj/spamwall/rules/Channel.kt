package com.jayveerraj.spamwall.rules

/** What is being screened: a phone call or a text message. */
enum class Channel {
    CALL,
    MESSAGE;

    companion object {
        fun parse(text: String?): Channel? = when (text?.trim()?.lowercase()) {
            "call", "calls" -> CALL
            "message", "messages", "sms" -> MESSAGE
            else -> null
        }
    }
}

/** Which [Channel]s a rule applies to. */
enum class RuleScope {
    BOTH,
    CALLS,
    MESSAGES;

    fun covers(channel: Channel): Boolean = when (this) {
        BOTH -> true
        CALLS -> channel == Channel.CALL
        MESSAGES -> channel == Channel.MESSAGE
    }

    companion object {
        /** Reads a scope as written in rule lists; empty means [BOTH]. */
        fun parse(text: String): RuleScope? = when (text.trim().lowercase()) {
            "", "both", "all" -> BOTH
            "call", "calls" -> CALLS
            "message", "messages", "sms" -> MESSAGES
            else -> null
        }
    }
}
