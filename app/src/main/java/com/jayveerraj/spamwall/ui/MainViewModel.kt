package com.jayveerraj.spamwall.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.jayveerraj.spamwall.SpamWallApp
import com.jayveerraj.spamwall.data.CallEvent
import com.jayveerraj.spamwall.data.Rule
import com.jayveerraj.spamwall.data.RuleList
import com.jayveerraj.spamwall.rules.RuleAction
import com.jayveerraj.spamwall.rules.ScreeningSettings
import com.jayveerraj.spamwall.screening.Evaluation
import com.jayveerraj.spamwall.sync.ListSyncWorker
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val graph = (application as SpamWallApp).graph
    private val db = graph.db

    val settings: StateFlow<ScreeningSettings> = graph.settings.state
    val ruleSet = graph.ruleSet
    val ownRules: StateFlow<List<Rule>> = db.rules().observeOwn().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val lists: StateFlow<List<RuleList>> = db.lists().observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val history: StateFlow<List<CallEvent>> = db.history().observeRecent(500).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val syncing: StateFlow<Boolean> = WorkManager.getInstance(application)
        .getWorkInfosForUniqueWorkFlow(ListSyncWorker.SYNC_NOW)
        .map { infos -> infos.any { it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun updateSettings(transform: (ScreeningSettings) -> ScreeningSettings) = graph.settings.update(transform)

    fun saveRule(rule: Rule) = viewModelScope.launch { db.rules().upsert(rule) }

    fun deleteRule(rule: Rule) = viewModelScope.launch { db.rules().delete(rule) }

    /** Adds a rule for exactly [number]; used from the history to rescue or block a caller. */
    fun addNumberRule(number: String, action: RuleAction, label: String) =
        saveRule(Rule(pattern = number, action = action, label = label))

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

    suspend fun test(number: String): Evaluation = graph.screener.evaluate(number, checkRepeats = false)

    /** ISO code of the country the phone is in, used as the default country of new rules. */
    fun homeCountryIso(): String? = graph.screener.countryIso()
}
