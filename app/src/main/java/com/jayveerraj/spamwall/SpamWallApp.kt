package com.jayveerraj.spamwall

import android.app.Application
import android.content.Context
import com.jayveerraj.spamwall.data.SettingsStore
import com.jayveerraj.spamwall.data.SpamWallDatabase
import com.jayveerraj.spamwall.rules.RuleSet
import com.jayveerraj.spamwall.screening.Screener
import com.jayveerraj.spamwall.sync.ListSyncWorker
import com.jayveerraj.spamwall.sync.ListSyncer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class SpamWallApp : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
        ListSyncWorker.scheduleDaily(this)
    }
}

/** The app's long-lived objects, shared by the UI, the screening service and the sync worker. */
class AppGraph(context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val db = SpamWallDatabase.create(context)
    val settings = SettingsStore(context)
    val syncer = ListSyncer(db)

    /** Active rules, recompiled whenever a rule or list changes, so a call never waits for compilation. */
    val ruleSet: StateFlow<RuleSet?> = db.rules().observeActive()
        .map { RuleSet.compile(it) }
        .flowOn(Dispatchers.Default)
        .stateIn(appScope, SharingStarted.Eagerly, null)

    val screener = Screener(context, db, settings, ruleSet)
}
