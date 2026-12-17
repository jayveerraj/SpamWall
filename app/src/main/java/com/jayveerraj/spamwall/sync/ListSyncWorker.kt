package com.jayveerraj.spamwall.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.jayveerraj.spamwall.SpamWallApp
import java.util.concurrent.TimeUnit

class ListSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        (applicationContext as SpamWallApp).graph.syncer.syncAll()
        return Result.success()
    }

    companion object {
        const val SYNC_NOW = "sync-now"
        private const val DAILY = "sync-daily"

        private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun scheduleDaily(context: Context) {
            val request = PeriodicWorkRequestBuilder<ListSyncWorker>(1, TimeUnit.DAYS)
                .setConstraints(online)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(DAILY, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun syncNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<ListSyncWorker>().setConstraints(online).build()
            WorkManager.getInstance(context).enqueueUniqueWork(SYNC_NOW, ExistingWorkPolicy.REPLACE, request)
        }
    }
}
