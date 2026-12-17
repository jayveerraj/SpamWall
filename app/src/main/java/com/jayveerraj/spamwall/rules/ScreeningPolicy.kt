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

data class IncomingCall(
    /** Null when the caller hides their number. */
    val number: NormalizedNumber?,
    val verificationFailed: Boolean = false,
    /** The same number was screened by SpamWall a few minutes ago. */
    val calledRecently: Boolean = false,
)

enum class VerdictReason { DISABLED, NO_MATCH, RULE, HIDDEN, UNVERIFIED, REPEATED }

data class Verdict(
    val action: RuleAction,
    val reason: VerdictReason,
    val rule: RuleSpec? = null,
)

object ScreeningPolicy {
    fun decide(call: IncomingCall, settings: ScreeningSettings, rules: RuleSet): Verdict {
        if (!settings.enabled) return Verdict(RuleAction.ALLOW, VerdictReason.DISABLED)

        val number = call.number
            ?: return if (settings.blockHidden) Verdict(RuleAction.BLOCK, VerdictReason.HIDDEN)
            else Verdict(RuleAction.ALLOW, VerdictReason.NO_MATCH)

        val rule = rules.match(number.digits)
        val verdict = when {
            rule != null -> Verdict(rule.action, VerdictReason.RULE, rule)
            call.verificationFailed && settings.blockUnverified -> Verdict(RuleAction.BLOCK, VerdictReason.UNVERIFIED)
            else -> return Verdict(RuleAction.ALLOW, VerdictReason.NO_MATCH)
        }

        if (verdict.action != RuleAction.ALLOW && settings.allowRepeated && call.calledRecently) {
            return Verdict(RuleAction.ALLOW, VerdictReason.REPEATED, rule)
        }
        return verdict
    }
}
