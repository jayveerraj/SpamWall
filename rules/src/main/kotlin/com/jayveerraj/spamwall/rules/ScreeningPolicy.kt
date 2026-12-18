package com.jayveerraj.spamwall.rules

data class ScreeningSettings(
    val enabled: Boolean = true,
    /** Block callers that hide their number. */
    val blockHidden: Boolean = false,
    /** Block calls whose caller ID the network flagged as spoofed (STIR/SHAKEN, Android 11+). */
    val blockUnverified: Boolean = false,
    /** Let a blocked number ring if it already called within the last few minutes: a real emergency calls back. */
    val allowRepeated: Boolean = false,
)

/** A call or message to screen. */
data class Incoming(
    /** Null when the caller hides their number, or when a message comes from a [sender] name. */
    val number: NormalizedNumber?,
    val channel: Channel = Channel.CALL,
    /** A message's sender name such as `AD-HDFCBK` ([SenderId.normalize]d); null when it has a [number]. */
    val sender: String? = null,
    /** Calls only: the network flagged the caller ID as spoofed. */
    val verificationFailed: Boolean = false,
    /** Calls only: the same number was screened a few minutes ago. */
    val calledRecently: Boolean = false,
) {
    companion object {
        /**
         * A message from [raw], its sender as delivered: a sender name when it contains letters,
         * otherwise a phone number, normalized with [toE164] (see [NormalizedNumber.from]).
         */
        fun message(raw: String?, toE164: (String) -> String?): Incoming =
            if (raw != null && SenderId.isName(raw)) Incoming(null, Channel.MESSAGE, sender = SenderId.normalize(raw))
            else Incoming(NormalizedNumber.from(raw, toE164), Channel.MESSAGE)
    }
}

/** [REPORTED]: decided by a connected app (e.g. a messaging app) and reported to SpamWall's history. */
enum class VerdictReason {
    DISABLED, NO_MATCH, RULE, HIDDEN, UNVERIFIED, REPEATED, REPORTED;

    companion object {
        fun parse(text: String?): VerdictReason? = entries.firstOrNull { it.name.equals(text?.trim(), ignoreCase = true) }
    }
}

data class Verdict(
    val action: RuleAction,
    val reason: VerdictReason,
    val rule: RuleSpec? = null,
)

object ScreeningPolicy {
    fun decide(incoming: Incoming, settings: ScreeningSettings, rules: RuleSets): Verdict {
        if (!settings.enabled) return Verdict(RuleAction.ALLOW, VerdictReason.DISABLED)

        val isCall = incoming.channel == Channel.CALL
        val channelRules = rules.forChannel(incoming.channel)
        val rule = when {
            incoming.sender != null -> channelRules.matchSender(incoming.sender)
            incoming.number != null -> channelRules.match(incoming.number.digits)
            isCall && settings.blockHidden -> return Verdict(RuleAction.BLOCK, VerdictReason.HIDDEN)
            else -> return Verdict(RuleAction.ALLOW, VerdictReason.NO_MATCH)
        }

        val verdict = when {
            rule != null -> Verdict(rule.action, VerdictReason.RULE, rule)
            isCall && incoming.verificationFailed && settings.blockUnverified -> Verdict(RuleAction.BLOCK, VerdictReason.UNVERIFIED)
            else -> return Verdict(RuleAction.ALLOW, VerdictReason.NO_MATCH)
        }

        if (verdict.action != RuleAction.ALLOW && isCall && settings.allowRepeated && incoming.calledRecently) {
            return Verdict(RuleAction.ALLOW, VerdictReason.REPEATED, rule)
        }
        return verdict
    }
}
