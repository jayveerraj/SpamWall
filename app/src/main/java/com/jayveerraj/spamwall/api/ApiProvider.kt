package com.jayveerraj.spamwall.api

import android.app.role.RoleManager
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import com.jayveerraj.spamwall.AppGraph
import com.jayveerraj.spamwall.SpamWallApp
import com.jayveerraj.spamwall.client.SpamWallContract as C
import com.jayveerraj.spamwall.data.Rule
import com.jayveerraj.spamwall.data.ScreeningEvent
import com.jayveerraj.spamwall.rules.Channel
import com.jayveerraj.spamwall.rules.RuleAction
import com.jayveerraj.spamwall.rules.RulePattern
import com.jayveerraj.spamwall.rules.RuleScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/**
 * SpamWall's API for other apps (see [C]). Exported without a permission on purpose: any app may
 * ask, but only apps the user approved in [ConnectAppActivity] get an answer. Android vouches for
 * [getCallingPackage], and [Connections] checks the app is still signed as when it was approved.
 */
class ApiProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val caller = callingPackage ?: throw SecurityException("Unknown caller")
        val graph = (context!!.applicationContext as SpamWallApp).graph
        val args = extras ?: Bundle()
        return runBlocking {
            withTimeout(TIMEOUT_MS) {
                val approved = graph.connections.approved(caller) != null
                if (method == C.METHOD_STATUS) {
                    return@withTimeout Bundle().apply {
                        putInt(C.EXTRA_API_VERSION, C.API_VERSION)
                        putBoolean(C.EXTRA_APPROVED, approved)
                    }
                }
                if (!approved) {
                    throw SecurityException("$caller is not approved in SpamWall; ask the user with ${C.ACTION_REQUEST_ACCESS}")
                }
                when (method) {
                    C.METHOD_CHECK -> check(graph, args, caller)
                    C.METHOD_LOG -> log(graph, args, caller)
                    C.METHOD_ADD_RULE -> addRule(graph, args, caller)
                    C.METHOD_HISTORY -> history(graph, args)
                    else -> throw IllegalArgumentException("Unknown method $method")
                }
            }
        }
    }

    private suspend fun check(graph: AppGraph, args: Bundle, caller: String): Bundle {
        val channel = args.channel()
        val evaluation = graph.screener.evaluate(channel, args.getString(C.EXTRA_ADDRESS), ignoreRecentMs = SAME_CALL_MS)
        // While SpamWall screens calls itself, its screening service has already recorded this one.
        val screensCalls = context!!.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_CALL_SCREENING)
        if (args.getBoolean(C.EXTRA_RECORD) && !(channel == Channel.CALL && screensCalls)) {
            graph.screener.record(evaluation, reporter = caller)
        }
        val verdict = evaluation.verdict
        return Bundle().apply {
            putString(C.EXTRA_ACTION, C.wire(verdict.action))
            putString(C.EXTRA_REASON, C.wireReason(verdict.reason, args.clientApi()))
            putString(C.EXTRA_LABEL, verdict.rule?.let { it.label.ifBlank { it.pattern } })
            putString(C.EXTRA_SOURCE, verdict.rule?.source)
            putString(C.EXTRA_DISPLAY, evaluation.display)
        }
    }

    private suspend fun log(graph: AppGraph, args: Bundle, caller: String): Bundle {
        graph.screener.report(args.channel(), args.getString(C.EXTRA_ADDRESS), args.action(), args.getString(C.EXTRA_LABEL), caller)
        return Bundle()
    }

    private suspend fun addRule(graph: AppGraph, args: Bundle, caller: String): Bundle {
        val pattern = args.getString(C.EXTRA_PATTERN).orEmpty().trim()
        // Throws IllegalArgumentException with a readable message, which reaches the caller.
        RulePattern.parse(pattern)
        val scope = RuleScope.parse(args.getString(C.EXTRA_SCOPE).orEmpty())
            ?: throw IllegalArgumentException("Unknown scope ${args.getString(C.EXTRA_SCOPE)}")
        val rule = Rule(
            pattern = pattern,
            action = args.action(),
            label = args.getString(C.EXTRA_LABEL).orEmpty().trim().take(MAX_LABEL),
            scope = scope,
            addedBy = caller,
        )
        return Bundle().apply { putLong(C.EXTRA_RULE_ID, graph.db.rules().insert(rule)) }
    }

    private suspend fun history(graph: AppGraph, args: Bundle): Bundle {
        val limit = args.getInt(C.EXTRA_LIMIT, DEFAULT_HISTORY).coerceIn(1, C.MAX_HISTORY)
        val events = graph.db.history().recent(limit, args.getLong(C.EXTRA_SINCE, 0))
        val clientApi = args.clientApi()
        return Bundle().apply { putParcelableArrayList(C.EXTRA_EVENTS, ArrayList(events.map { it.toBundle(clientApi) })) }
    }

    private fun ScreeningEvent.toBundle(clientApi: Int) = Bundle().apply {
        putLong(C.EXTRA_ID, id)
        putLong(C.EXTRA_TIME, time)
        putString(C.EXTRA_CHANNEL, C.wire(channel))
        putString(C.EXTRA_ADDRESS, number)
        putString(C.EXTRA_ACTION, C.wire(action))
        putString(C.EXTRA_REASON, C.wireReason(reason, clientApi))
        putString(C.EXTRA_LABEL, ruleLabel)
        putString(C.EXTRA_SOURCE, source)
        putString(C.EXTRA_REPORTER, reporter)
    }

    /** API version of the client library the caller was built with; clients before version 2 didn't send it. */
    private fun Bundle.clientApi(): Int = getInt(C.EXTRA_API_VERSION, 1)

    private fun Bundle.channel(): Channel =
        Channel.parse(getString(C.EXTRA_CHANNEL)) ?: throw IllegalArgumentException("Unknown channel ${getString(C.EXTRA_CHANNEL)}")

    private fun Bundle.action(): RuleAction =
        RuleAction.parse(getString(C.EXTRA_ACTION).orEmpty()) ?: throw IllegalArgumentException("Unknown action ${getString(C.EXTRA_ACTION)}")

    // The table-style API isn't offered: everything goes through call(), which checks the caller.
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    private companion object {
        /** Well below Android's limits for a binder call, so a stuck database never hangs the caller. */
        const val TIMEOUT_MS = 4_000L
        /** A call SpamWall recorded this recently is the very call a connected dialer asks about. */
        const val SAME_CALL_MS = 15_000L
        const val DEFAULT_HISTORY = 100
        const val MAX_LABEL = 200
    }
}
