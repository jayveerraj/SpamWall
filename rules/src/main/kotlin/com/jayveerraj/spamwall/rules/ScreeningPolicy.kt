package com.jayveerraj.spamwall.rules

import java.time.Instant
import java.time.ZoneId

data class ScreeningSettings(
    val enabled: Boolean = true,
    /** Block callers that hide their number. */
    val blockHidden: Boolean = false,
    /** Block calls whose caller ID the network flagged as spoofed (STIR/SHAKEN, Android 11+). */
    val blockUnverified: Boolean = false,
    /** Let a blocked number ring if it already called within the last few minutes: a real emergency calls back. */
    val allowRepeated: Boolean = false,
    /**
     * What to do with calls from callers not in the contacts (hidden ones included) that no rule
     * allows: [RuleAction.ALLOW] lets them ring, [RuleAction.SILENCE] or [RuleAction.BLOCK] work
     * like a `*` rule. Only applies to an [Incoming.notInContacts] call.
     */
    val unknownCallers: RuleAction = RuleAction.ALLOW,
    /** Makes [unknownCallers] stricter at night or on demand. */
    val quietHours: QuietHours = QuietHours(),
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
    /**
     * Calls only: the caller is known not to be in the contacts, as for every call Android hands
     * to the screening service. Connected apps can't tell, so [ScreeningSettings.unknownCallers]
     * and [ScreeningSettings.quietHours] never apply to their checks.
     */
    val notInContacts: Boolean = false,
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

/**
 * [UNKNOWN]: silenced or blocked by [ScreeningSettings.unknownCallers].
 * [REPORTED]: decided by a connected app (e.g. a messaging app) and reported to SpamWall's history.
 * [QUIET_HOURS]: silenced or blocked by [ScreeningSettings.quietHours], stricter than [UNKNOWN] would be.
 * [OTHER]: never decided by SpamWall; what a connected app reads for a reason added in a newer
 * SpamWall than its own copy of this library knows.
 */
enum class VerdictReason {
    DISABLED, NO_MATCH, RULE, HIDDEN, UNVERIFIED, REPEATED, REPORTED, UNKNOWN, QUIET_HOURS, OTHER;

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
    /** [now] and [zone] tell whether [ScreeningSettings.quietHours] apply. */
    @JvmOverloads
    fun decide(
        incoming: Incoming,
        settings: ScreeningSettings,
        rules: RuleSets,
        now: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): Verdict {
        if (!settings.enabled) return Verdict(RuleAction.ALLOW, VerdictReason.DISABLED)

        val isCall = incoming.channel == Channel.CALL
        val unknown = if (isCall && incoming.notInContacts) unknownCallers(settings, now, zone) else null
        val channelRules = rules.forChannel(incoming.channel)
        val rule = when {
            incoming.sender != null -> channelRules.matchSender(incoming.sender)
            incoming.number != null -> channelRules.match(incoming.number.digits)
            isCall && settings.blockHidden -> return Verdict(RuleAction.BLOCK, VerdictReason.HIDDEN)
            else -> return unknown ?: Verdict(RuleAction.ALLOW, VerdictReason.NO_MATCH)
        }

        var verdict = when {
            rule != null -> Verdict(rule.action, VerdictReason.RULE, rule)
            isCall && incoming.verificationFailed && settings.blockUnverified -> Verdict(RuleAction.BLOCK, VerdictReason.UNVERIFIED)
            else -> null
        }
        // Like a `*` rule: the stronger action wins, so allow rules still let a number ring.
        if (unknown != null && RuleSet.rank(unknown.action) > RuleSet.rank(verdict?.action)) verdict = unknown
        if (verdict == null) return Verdict(RuleAction.ALLOW, VerdictReason.NO_MATCH)

        if (verdict.action != RuleAction.ALLOW && isCall && settings.allowRepeated && incoming.calledRecently) {
            return Verdict(RuleAction.ALLOW, VerdictReason.REPEATED, rule)
        }
        return verdict
    }

    /** The unknown-callers setting, or quiet hours while they apply and are stricter; null when unknown callers ring. */
    private fun unknownCallers(settings: ScreeningSettings, now: Instant, zone: ZoneId): Verdict? {
        val usual = settings.unknownCallers
        val quiet = settings.quietHours.action
        return when {
            strictness(quiet) > strictness(usual) && settings.quietHours.isActive(now, zone) -> Verdict(quiet, VerdictReason.QUIET_HOURS)
            usual != RuleAction.ALLOW -> Verdict(usual, VerdictReason.UNKNOWN)
            else -> null
        }
    }

    private fun strictness(action: RuleAction): Int = when (action) {
        RuleAction.ALLOW -> 0
        RuleAction.SILENCE -> 1
        RuleAction.BLOCK -> 2
    }
}
