package com.jayveerraj.spamwall.client

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.core.os.BundleCompat
import com.jayveerraj.spamwall.client.SpamWallContract as C
import com.jayveerraj.spamwall.rules.Channel
import com.jayveerraj.spamwall.rules.RuleAction
import com.jayveerraj.spamwall.rules.RulePattern
import com.jayveerraj.spamwall.rules.RuleScope
import com.jayveerraj.spamwall.rules.VerdictReason

/** SpamWall's answer to [SpamWallClient.check]. */
data class SpamWallVerdict(
    val action: RuleAction,
    /** [VerdictReason.OTHER] when SpamWall is newer than this library and gave a reason it doesn't know. */
    val reason: VerdictReason,
    /** Note (or pattern) of the rule that decided, if a rule did. */
    val ruleLabel: String?,
    /** Subscribed list that rule came from; null for the user's own rules. */
    val ruleSource: String?,
    /** The number in international form or the normalized sender name; null for hidden callers. */
    val display: String?,
)

/** A blocked or silenced call or message from SpamWall's history. */
data class SpamWallEvent(
    val id: Long,
    val time: Long,
    val channel: Channel,
    /** Number or sender name as shown to the user; empty for hidden callers. */
    val address: String,
    val action: RuleAction,
    /** [VerdictReason.OTHER] when SpamWall is newer than this library and gave a reason it doesn't know. */
    val reason: VerdictReason,
    val label: String?,
    val source: String?,
    /** Package of the app that reported the event; null for calls SpamWall screened itself. */
    val reporter: String?,
)

/**
 * Lets an app use SpamWall's rules when SpamWall is installed and the user approved the app.
 *
 * Every method is a quick call into SpamWall's process: call them off the main thread. They return
 * null (or false) when SpamWall is missing, too old, hasn't approved this app or fails, so the
 * app can fall back to its own screening, for example with the rules library this one brings.
 */
class SpamWallClient(context: Context) {
    private val context = context.applicationContext

    fun isInstalled(): Boolean = try {
        context.packageManager.getPackageInfo(C.PACKAGE, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    /** True when the user approved this app in SpamWall. */
    fun isApproved(): Boolean = call(C.METHOD_STATUS)?.getBoolean(C.EXTRA_APPROVED) == true

    /**
     * Asks the user to approve this app in SpamWall. Launch it with the Activity Result API
     * (`ActivityResultContracts.StartActivityForResult`): SpamWall refuses requests that don't
     * wait for a result, because it can't tell which app sent them. `RESULT_OK` means approved.
     */
    fun requestAccessIntent(): Intent = Intent(C.ACTION_REQUEST_ACCESS).setPackage(C.PACKAGE)

    /**
     * Screens a call or message from [address] (number or sender name as received; null for a
     * hidden caller) with the user's rules and settings. With [record], SpamWall also adds the
     * result to its history unless it is allowed.
     */
    fun check(channel: Channel, address: String?, record: Boolean = false): SpamWallVerdict? {
        val result = call(C.METHOD_CHECK, Bundle().apply {
            putString(C.EXTRA_CHANNEL, C.wire(channel))
            putString(C.EXTRA_ADDRESS, address)
            putBoolean(C.EXTRA_RECORD, record)
        }) ?: return null
        return SpamWallVerdict(
            action = RuleAction.parse(result.getString(C.EXTRA_ACTION).orEmpty()) ?: return null,
            reason = C.parseReason(result.getString(C.EXTRA_REASON)) ?: return null,
            ruleLabel = result.getString(C.EXTRA_LABEL),
            ruleSource = result.getString(C.EXTRA_SOURCE),
            display = result.getString(C.EXTRA_DISPLAY),
        )
    }

    /** Adds a call or message this app blocked or silenced itself to SpamWall's history, with [label] saying why. */
    fun log(channel: Channel, address: String?, action: RuleAction, label: String = ""): Boolean =
        call(C.METHOD_LOG, Bundle().apply {
            putString(C.EXTRA_CHANNEL, C.wire(channel))
            putString(C.EXTRA_ADDRESS, address)
            putString(C.EXTRA_ACTION, C.wire(action))
            putString(C.EXTRA_LABEL, label)
        }) != null

    /**
     * Adds a rule to the user's own rules, e.g. from a "Block sender" button; returns its id.
     * Throws [IllegalArgumentException] if [pattern] is invalid (see `RulePattern`).
     */
    fun addRule(pattern: String, action: RuleAction, label: String = "", scope: RuleScope = RuleScope.BOTH): Long? {
        RulePattern.parse(pattern)
        val result = call(C.METHOD_ADD_RULE, Bundle().apply {
            putString(C.EXTRA_PATTERN, pattern)
            putString(C.EXTRA_ACTION, C.wire(action))
            putString(C.EXTRA_LABEL, label)
            putString(C.EXTRA_SCOPE, C.wire(scope))
        }) ?: return null
        return result.getLong(C.EXTRA_RULE_ID, -1).takeIf { it >= 0 }
    }

    /** The newest blocked and silenced calls and messages, at most [limit], at or after [since]. */
    fun history(limit: Int = 100, since: Long = 0): List<SpamWallEvent>? {
        val result = call(C.METHOD_HISTORY, Bundle().apply {
            putInt(C.EXTRA_LIMIT, limit)
            putLong(C.EXTRA_SINCE, since)
        }) ?: return null
        val events = BundleCompat.getParcelableArrayList(result, C.EXTRA_EVENTS, Bundle::class.java) ?: return null
        return events.mapNotNull { event ->
            SpamWallEvent(
                id = event.getLong(C.EXTRA_ID),
                time = event.getLong(C.EXTRA_TIME),
                channel = Channel.parse(event.getString(C.EXTRA_CHANNEL)) ?: return@mapNotNull null,
                address = event.getString(C.EXTRA_ADDRESS).orEmpty(),
                action = RuleAction.parse(event.getString(C.EXTRA_ACTION).orEmpty()) ?: return@mapNotNull null,
                reason = C.parseReason(event.getString(C.EXTRA_REASON)) ?: return@mapNotNull null,
                label = event.getString(C.EXTRA_LABEL),
                source = event.getString(C.EXTRA_SOURCE),
                reporter = event.getString(C.EXTRA_REPORTER),
            )
        }
    }

    private fun call(method: String, extras: Bundle = Bundle()): Bundle? = try {
        extras.putInt(C.EXTRA_API_VERSION, C.API_VERSION)
        context.contentResolver.call(C.AUTHORITY, method, null, extras)
    } catch (_: RuntimeException) {
        // Not installed (unknown authority), not approved (SecurityException) or SpamWall failed.
        null
    }
}
