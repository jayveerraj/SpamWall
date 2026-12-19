package com.jayveerraj.spamwall.screening

import android.content.Context
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import com.jayveerraj.spamwall.data.ScreeningEvent
import com.jayveerraj.spamwall.data.SettingsStore
import com.jayveerraj.spamwall.data.SpamWallDatabase
import com.jayveerraj.spamwall.rules.Channel
import com.jayveerraj.spamwall.rules.Incoming
import com.jayveerraj.spamwall.rules.NormalizedNumber
import com.jayveerraj.spamwall.rules.RuleAction
import com.jayveerraj.spamwall.rules.RuleSets
import com.jayveerraj.spamwall.rules.ScreeningPolicy
import com.jayveerraj.spamwall.rules.Verdict
import com.jayveerraj.spamwall.rules.VerdictReason
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

data class Evaluation(val incoming: Incoming, val verdict: Verdict) {
    /** The number in international form or the sender name; null for hidden callers. */
    val display: String? get() = incoming.sender ?: incoming.number?.display
}

/**
 * Turns a raw caller number or message sender into a [Verdict]; shared by the screening service,
 * the API for connected apps and the in-app tester.
 */
class Screener(
    private val context: Context,
    private val db: SpamWallDatabase,
    private val settings: SettingsStore,
    private val ruleSets: StateFlow<RuleSets?>,
) {
    /**
     * With [ignoreRecentMs], calls recorded that recently don't count as earlier calls: a connected
     * dialer checking a call SpamWall's screening service just recorded must not see it as repeated.
     * [notInContacts]: the caller is known not to be a contact (see [Incoming.notInContacts]).
     */
    suspend fun evaluate(
        channel: Channel,
        raw: String?,
        verificationFailed: Boolean = false,
        checkRepeats: Boolean = true,
        ignoreRecentMs: Long = 0,
        notInContacts: Boolean = false,
    ): Evaluation {
        val current = settings.state.value
        val incoming = when (channel) {
            Channel.CALL -> {
                val number = normalize(raw)
                val now = System.currentTimeMillis()
                val calledRecently = checkRepeats && current.allowRepeated && number != null &&
                    db.history().countCallsBetween(number.digits, now - REPEAT_WINDOW_MS, now - ignoreRecentMs) > 0
                Incoming(
                    number,
                    Channel.CALL,
                    verificationFailed = verificationFailed,
                    calledRecently = calledRecently,
                    notInContacts = notInContacts,
                )
            }
            Channel.MESSAGE -> Incoming.message(raw, ::toE164)
        }
        return Evaluation(incoming, ScreeningPolicy.decide(incoming, current, ruleSets.filterNotNull().first(), Instant.now(), ZoneId.systemDefault()))
    }

    /** Adds [evaluation] to the history unless it simply let the call or message through. */
    suspend fun record(evaluation: Evaluation, reporter: String? = null) {
        val verdict = evaluation.verdict
        if (verdict.action == RuleAction.ALLOW && verdict.reason != VerdictReason.REPEATED) return
        insert(
            ScreeningEvent(
                number = evaluation.display.orEmpty(),
                digits = evaluation.incoming.number?.digits,
                time = System.currentTimeMillis(),
                action = verdict.action,
                reason = verdict.reason,
                ruleLabel = verdict.rule?.let { it.label.ifBlank { it.pattern } },
                source = verdict.rule?.source,
                channel = evaluation.incoming.channel,
                reporter = reporter,
            )
        )
    }

    /** Adds a call or message that the connected app [reporter] blocked or silenced itself, [note] saying why. */
    suspend fun report(channel: Channel, raw: String?, action: RuleAction, note: String?, reporter: String) {
        val incoming = if (channel == Channel.CALL) Incoming(normalize(raw)) else Incoming.message(raw, ::toE164)
        insert(
            ScreeningEvent(
                number = incoming.sender ?: incoming.number?.display.orEmpty(),
                digits = incoming.number?.digits,
                time = System.currentTimeMillis(),
                action = action,
                reason = VerdictReason.REPORTED,
                ruleLabel = note?.trim()?.take(MAX_NOTE)?.ifEmpty { null },
                channel = channel,
                reporter = reporter,
            )
        )
    }

    private suspend fun insert(event: ScreeningEvent) {
        db.history().insert(event)
        db.history().trim(HISTORY_SIZE)
    }

    fun normalize(raw: String?): NormalizedNumber? = NormalizedNumber.from(raw, ::toE164)

    private fun toE164(national: String): String? = countryIso()?.let { PhoneNumberUtils.formatNumberToE164(national, it) }

    /** Country used to read national numbers: the network's, then the SIM's, then the phone's locale. */
    fun countryIso(): String? {
        val telephony = context.getSystemService(TelephonyManager::class.java)
        return listOf(telephony?.networkCountryIso, telephony?.simCountryIso, Locale.getDefault().country)
            .firstOrNull { !it.isNullOrBlank() }
            ?.uppercase(Locale.ROOT)
    }

    companion object {
        const val REPEAT_WINDOW_MS = 5 * 60 * 1000L
        private const val HISTORY_SIZE = 1000
        private const val MAX_NOTE = 200
    }
}
