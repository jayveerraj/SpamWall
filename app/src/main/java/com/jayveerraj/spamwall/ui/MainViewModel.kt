package com.jayveerraj.spamwall.ui

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.jayveerraj.spamwall.SpamWallApp
import com.jayveerraj.spamwall.data.ConnectedApp
import com.jayveerraj.spamwall.data.Rule
import com.jayveerraj.spamwall.data.RuleList
import com.jayveerraj.spamwall.data.ScreeningEvent
import com.jayveerraj.spamwall.rules.Channel
import com.jayveerraj.spamwall.rules.IndianSender
import com.jayveerraj.spamwall.rules.MessageType
import com.jayveerraj.spamwall.rules.RuleAction
import com.jayveerraj.spamwall.rules.RuleScope
import com.jayveerraj.spamwall.rules.ScreeningSettings
import com.jayveerraj.spamwall.rules.SenderPattern
import com.jayveerraj.spamwall.screening.Evaluation
import com.jayveerraj.spamwall.sync.ListSyncWorker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val graph = (application as SpamWallApp).graph
    private val db = graph.db

    val settings: StateFlow<ScreeningSettings> = graph.settings.state
    val ruleSets = graph.ruleSets
    val ownRules: StateFlow<List<Rule>> = db.rules().observeOwn().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val lists: StateFlow<List<RuleList>> = db.lists().observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val history: StateFlow<List<ScreeningEvent>> =
        db.history().observeRecent(500).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val connectedApps: StateFlow<List<ConnectedApp>> =
        graph.connections.apps.filterNotNull().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Names of connected apps by package, for history entries and rules they added. */
    val appLabels: StateFlow<Map<String, String>> = connectedApps
        .map { apps -> apps.associate { it.packageName to it.label } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val syncing: StateFlow<Boolean> = WorkManager.getInstance(application)
        .getWorkInfosForUniqueWorkFlow(ListSyncWorker.SYNC_NOW)
        .map { infos -> infos.any { it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun updateSettings(transform: (ScreeningSettings) -> ScreeningSettings) = graph.settings.update(transform)

    fun saveRule(rule: Rule) = viewModelScope.launch { db.rules().upsert(rule) }

    fun deleteRule(rule: Rule) = viewModelScope.launch { db.rules().delete(rule) }

    /** Adds a rule for the number or sender of [event]; used from the history to rescue or block it. */
    fun addRuleFor(event: ScreeningEvent, action: RuleAction, label: String) {
        val rule = if (event.digits == null && event.channel == Channel.MESSAGE) {
            Rule(pattern = SenderPattern.forSender(event.number), action = action, label = label, scope = RuleScope.MESSAGES)
        } else {
            Rule(pattern = event.number, action = action, label = label)
        }
        saveRule(rule)
    }

    private val uiPrefs = application.getSharedPreferences("ui", Context.MODE_PRIVATE)
    private val _promotionsTipDismissed = MutableStateFlow(uiPrefs.getBoolean(PROMOTIONS_TIP_DISMISSED, false))

    /** The user said "Not now" to the suggestion to block promotional messages. */
    val promotionsTipDismissed: StateFlow<Boolean> = _promotionsTipDismissed.asStateFlow()

    fun dismissPromotionsTip() {
        uiPrefs.edit { putBoolean(PROMOTIONS_TIP_DISMISSED, true) }
        _promotionsTipDismissed.value = true
    }

    /** Blocks every promotional message (Indian sender names ending in -P). */
    fun blockPromotions(label: String) = saveRule(
        Rule(pattern = PROMOTIONS_PATTERN, action = RuleAction.BLOCK, label = label, scope = RuleScope.MESSAGES)
    )

    fun addList(name: String, url: String) = viewModelScope.launch {
        db.lists().insert(RuleList(name = name.trim(), url = url.trim()))
        syncNow()
    }

    suspend fun isListUrlTaken(url: String): Boolean = db.lists().countWithUrl(url.trim()) > 0

    fun setListEnabled(list: RuleList, enabled: Boolean) = viewModelScope.launch {
        db.lists().update(list.copy(enabled = enabled))
        if (enabled) syncNow()
    }

    fun deleteList(list: RuleList) = viewModelScope.launch { db.lists().delete(list) }

    fun syncNow() = ListSyncWorker.syncNow(getApplication())

    fun clearHistory() = viewModelScope.launch { db.history().clear() }

    fun disconnect(app: ConnectedApp) = viewModelScope.launch { graph.connections.revoke(app.packageName) }

    /** Screens [address] as the screening service would; it only ever sees callers outside the contacts. */
    suspend fun test(channel: Channel, address: String): Evaluation =
        graph.screener.evaluate(channel, address, checkRepeats = false, notInContacts = true)

    /** ISO code of the country the phone is in, used as the default country of new rules. */
    fun homeCountryIso(): String? = graph.screener.countryIso()

    companion object {
        private const val PROMOTIONS_TIP_DISMISSED = "promotions_tip_dismissed"
        val PROMOTIONS_PATTERN = IndianSender.pattern("", MessageType.PROMOTIONAL)
    }
}
