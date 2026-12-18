package com.jayveerraj.spamwall.screening

import android.net.Uri
import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.Connection
import android.telecom.TelecomManager
import androidx.core.os.BundleCompat
import com.jayveerraj.spamwall.SpamWallApp
import com.jayveerraj.spamwall.rules.Channel
import com.jayveerraj.spamwall.rules.RuleAction
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Android binds this service for every incoming call from a number that is not in the contacts
 * (contacts are never sent to a screening app without READ_CONTACTS, which SpamWall doesn't ask for)
 * and waits up to 5 seconds for an answer before ringing anyway.
 *
 * Whatever happens, SpamWall answers before that limit, and on any doubt (error, slow start) it lets
 * the call ring: missing a spam call is far better than missing a real one.
 */
class SpamCallScreeningService : CallScreeningService() {

    override fun onScreenCall(details: Call.Details) {
        if (details.callDirection != Call.Details.DIRECTION_INCOMING) return

        val graph = (application as SpamWallApp).graph
        val answered = AtomicBoolean(false)
        fun answer(action: RuleAction) {
            if (answered.compareAndSet(false, true)) respondToCall(details, response(action))
        }

        // Fallback in case the decision below is ever stuck, e.g. the database is still opening.
        val fallback = graph.appScope.launch {
            delay(ANSWER_DEADLINE_MS)
            answer(RuleAction.ALLOW)
        }
        graph.appScope.launch {
            val evaluation = withTimeoutOrNull(DECISION_TIMEOUT_MS) {
                runCatching {
                    graph.screener.evaluate(Channel.CALL, details.callerNumber(), details.verificationFailed(), notInContacts = true)
                }.getOrNull()
            }
            answer(evaluation?.verdict?.action ?: RuleAction.ALLOW)
            fallback.cancel()
            if (evaluation != null) runCatching { graph.screener.record(evaluation) }
        }
    }

    private fun response(action: RuleAction): CallResponse = CallResponse.Builder().apply {
        when (action) {
            RuleAction.BLOCK -> {
                setDisallowCall(true)
                setRejectCall(true)
                // SpamWall's own history lists blocked calls; the system log keeps them too.
                setSkipNotification(true)
                setSkipCallLog(false)
            }
            RuleAction.SILENCE -> setSilenceCall(true)
            RuleAction.ALLOW -> Unit
        }
    }.build()

    private fun Call.Details.callerNumber(): String? {
        val address = handle
            ?: gatewayInfo?.originalAddress
            ?: intentExtras?.let { BundleCompat.getParcelable(it, TelecomManager.EXTRA_INCOMING_CALL_ADDRESS, Uri::class.java) }
        return address?.schemeSpecificPart
    }

    private fun Call.Details.verificationFailed(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            callerNumberVerificationStatus == Connection.VERIFICATION_STATUS_FAILED

    private companion object {
        const val DECISION_TIMEOUT_MS = 3_500L
        const val ANSWER_DEADLINE_MS = 4_000L
    }
}
