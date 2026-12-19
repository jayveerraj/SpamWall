package com.jayveerraj.spamwall.client

import com.jayveerraj.spamwall.rules.VerdictReason

/**
 * How other apps talk to SpamWall: [android.content.ContentResolver.call] on [AUTHORITY] with one
 * of the `METHOD_` names and a Bundle of `EXTRA_` keys. [SpamWallClient] wraps all of it.
 *
 * Only apps the user approved in SpamWall (see [ACTION_REQUEST_ACCESS]) get answers; every other
 * app gets a [SecurityException], except for [METHOD_STATUS]. An approval is tied to the app's
 * signing certificate, so another app reusing the package name is refused.
 *
 * Enum values travel as lower-case names (`"block"`, `"message"`, `"both"`...), parsed back with
 * the `parse` functions of the rules library, so either side can be updated without the other.
 */
object SpamWallContract {
    const val PACKAGE = "com.jayveerraj.spamwall"
    const val AUTHORITY = "com.jayveerraj.spamwall.api"

    /**
     * Raised when a method, extra or enum value is added; older SpamWall versions ignore what they
     * don't know. Clients send theirs as [EXTRA_API_VERSION] with every call, so SpamWall only sends
     * them values they know (see [wireReason]).
     *
     * 2: the `"quiet_hours"` reason.
     */
    const val API_VERSION = 2

    /**
     * Asks the user to approve the calling app. Must be launched for a result (Activity Result
     * API), otherwise SpamWall can't tell who is asking and refuses; `RESULT_OK` once approved.
     */
    const val ACTION_REQUEST_ACCESS = "com.jayveerraj.spamwall.action.REQUEST_ACCESS"

    /** Open to every app. Returns [EXTRA_API_VERSION] and [EXTRA_APPROVED]. */
    const val METHOD_STATUS = "status"

    /**
     * Screens a call or message with the user's rules and settings.
     * In: [EXTRA_CHANNEL], [EXTRA_ADDRESS] (absent for hidden callers), optional [EXTRA_RECORD].
     * Out: [EXTRA_ACTION], [EXTRA_REASON], [EXTRA_LABEL], [EXTRA_SOURCE], [EXTRA_DISPLAY].
     */
    const val METHOD_CHECK = "check"

    /**
     * Adds a call or message the calling app blocked or silenced itself to SpamWall's history.
     * In: [EXTRA_CHANNEL], [EXTRA_ADDRESS], [EXTRA_ACTION], optional [EXTRA_LABEL] (why).
     */
    const val METHOD_LOG = "log"

    /**
     * Adds a rule to the user's own rules.
     * In: [EXTRA_PATTERN], [EXTRA_ACTION], optional [EXTRA_LABEL] and [EXTRA_SCOPE]. Out: [EXTRA_RULE_ID].
     */
    const val METHOD_ADD_RULE = "add_rule"

    /**
     * Reads the history of blocked and silenced calls and messages, newest first.
     * In: optional [EXTRA_LIMIT] (at most [MAX_HISTORY]) and [EXTRA_SINCE]. Out: [EXTRA_EVENTS],
     * a list of Bundles with [EXTRA_ID], [EXTRA_TIME], [EXTRA_CHANNEL], [EXTRA_ADDRESS],
     * [EXTRA_ACTION], [EXTRA_REASON], [EXTRA_LABEL], [EXTRA_SOURCE] and [EXTRA_REPORTER].
     */
    const val METHOD_HISTORY = "history"

    /** In every call: the [API_VERSION] the client was built with, 1 when absent. Out of [METHOD_STATUS]: SpamWall's. */
    const val EXTRA_API_VERSION = "api_version"
    const val EXTRA_APPROVED = "approved"

    /** `"call"` or `"message"`. */
    const val EXTRA_CHANNEL = "channel"

    /** The phone number or message sender name, as received. */
    const val EXTRA_ADDRESS = "address"

    /**
     * [METHOD_CHECK]: also add the result to SpamWall's history when it isn't allowed. Ignored for
     * calls while SpamWall is the call screening app: its screening service already recorded them.
     */
    const val EXTRA_RECORD = "record"

    /** `"block"`, `"silence"` or `"allow"`. */
    const val EXTRA_ACTION = "action"

    /**
     * Why: `"rule"`, `"no_match"`, `"disabled"`, `"hidden"`, `"unverified"`, `"repeated"`,
     * `"reported"`, `"unknown"` (history only: the caller wasn't a contact) or `"quiet_hours"`
     * (history only: the caller wasn't a contact and quiet hours were on; API 2, sent as
     * `"unknown"` to older clients). Reasons a client doesn't know may be added later: read them
     * as VerdictReason.OTHER.
     */
    const val EXTRA_REASON = "reason"

    /** Rule note, or pattern if it has none; for [METHOD_LOG] and [METHOD_ADD_RULE], a short note. */
    const val EXTRA_LABEL = "label"

    /** Name of the subscribed list the deciding rule came from; absent for the user's own rules. */
    const val EXTRA_SOURCE = "source"

    /** The number in international form (`+91...`) or the normalized sender name. */
    const val EXTRA_DISPLAY = "display"

    /** A rule pattern, e.g. `+91 140*` or `sender:AD-HDFCBK`; see the rules library's RulePattern. */
    const val EXTRA_PATTERN = "pattern"

    /** `"both"`, `"calls"` or `"messages"`. */
    const val EXTRA_SCOPE = "scope"

    const val EXTRA_RULE_ID = "rule_id"
    const val EXTRA_LIMIT = "limit"

    /** Only events at or after this time, in milliseconds since the epoch. */
    const val EXTRA_SINCE = "since"
    const val EXTRA_EVENTS = "events"
    const val EXTRA_ID = "id"
    const val EXTRA_TIME = "time"

    /** Package of the app that reported an event; absent for calls SpamWall screened itself. */
    const val EXTRA_REPORTER = "reporter"

    const val MAX_HISTORY = 500

    /** The lower-case name an enum value travels as. */
    fun wire(value: Enum<*>): String = value.name.lowercase()

    /**
     * [reason] for a client built with API [clientApi]: a reason added after that version travels
     * as the closest one the client knows, so it still parses it.
     */
    fun wireReason(reason: VerdictReason, clientApi: Int): String = wire(
        if (reason == VerdictReason.QUIET_HOURS && clientApi < 2) VerdictReason.UNKNOWN else reason
    )

    /** A reason as sent by SpamWall; [VerdictReason.OTHER] for one added after this library. Null if absent. */
    fun parseReason(text: String?): VerdictReason? = text?.let { VerdictReason.parse(it) ?: VerdictReason.OTHER }
}
