package com.jayveerraj.spamwall.screening

import android.content.Context
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import com.jayveerraj.spamwall.data.CallEvent
import com.jayveerraj.spamwall.data.SettingsStore
import com.jayveerraj.spamwall.data.SpamWallDatabase
import com.jayveerraj.spamwall.rules.IncomingCall
import com.jayveerraj.spamwall.rules.NormalizedNumber
import com.jayveerraj.spamwall.rules.RuleAction
import com.jayveerraj.spamwall.rules.RuleSet
import com.jayveerraj.spamwall.rules.ScreeningPolicy
import com.jayveerraj.spamwall.rules.Verdict
import com.jayveerraj.spamwall.rules.VerdictReason
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import java.util.Locale

data class Evaluation(val number: NormalizedNumber?, val verdict: Verdict)

/** Turns a raw caller number into a [Verdict]; shared by the screening service and the in-app tester. */
class Screener(
    private val context: Context,
    private val db: SpamWallDatabase,
    private val settings: SettingsStore,
    private val ruleSets: StateFlow<RuleSet?>,
) {
    suspend fun evaluate(raw: String?, verificationFailed: Boolean = false, checkRepeats: Boolean = true): Evaluation {
        val number = normalize(raw)
        val current = settings.state.value
        val calledRecently = checkRepeats && current.allowRepeated && number != null &&
            db.history().countSince(number.digits, System.currentTimeMillis() - REPEAT_WINDOW_MS) > 0
        val call = IncomingCall(number, verificationFailed, calledRecently)
        return Evaluation(number, ScreeningPolicy.decide(call, current, ruleSets.filterNotNull().first()))
    }

    suspend fun record(evaluation: Evaluation) {
        val verdict = evaluation.verdict
        if (verdict.action == RuleAction.ALLOW && verdict.reason != VerdictReason.REPEATED) return
        db.history().insert(
            CallEvent(
                number = evaluation.number?.display.orEmpty(),
                digits = evaluation.number?.digits,
                time = System.currentTimeMillis(),
                action = verdict.action,
                reason = verdict.reason,
                ruleLabel = verdict.rule?.let { it.label.ifBlank { it.pattern } },
                source = verdict.rule?.source,
            )
        )
        db.history().trim(HISTORY_SIZE)
    }

    fun normalize(raw: String?): NormalizedNumber? = NormalizedNumber.from(raw) { national ->
        countryIso()?.let { PhoneNumberUtils.formatNumberToE164(national, it) }
    }

    /** Country used to read national numbers: the network's, then the SIM's, then the phone's locale. */
    private fun countryIso(): String? {
        val telephony = context.getSystemService(TelephonyManager::class.java)
        return listOf(telephony?.networkCountryIso, telephony?.simCountryIso, Locale.getDefault().country)
            .firstOrNull { !it.isNullOrBlank() }
            ?.uppercase(Locale.ROOT)
    }

    companion object {
        const val REPEAT_WINDOW_MS = 5 * 60 * 1000L
        private const val HISTORY_SIZE = 1000
    }
}
