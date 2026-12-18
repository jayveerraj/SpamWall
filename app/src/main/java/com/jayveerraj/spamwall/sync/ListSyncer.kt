package com.jayveerraj.spamwall.sync

import androidx.room.withTransaction
import com.jayveerraj.spamwall.data.Rule
import com.jayveerraj.spamwall.data.RuleList
import com.jayveerraj.spamwall.data.SpamWallDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ListSyncer(private val db: SpamWallDatabase) {

    /** Refreshes every enabled list. Failures are stored on the list and shown in the UI. */
    suspend fun syncAll() {
        for (list in db.lists().enabled()) {
            try {
                sync(list)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // The list was most likely deleted while downloading; carry on with the others.
            }
        }
    }

    suspend fun sync(list: RuleList) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        // Without stored rules a 304 would leave the list empty, so only send the ETag when they exist.
        val etag = list.etag.takeIf { list.ruleCount > 0 }
        val result = try {
            ListDownloader.download(list.url, etag)
        } catch (e: Exception) {
            db.lists().updateSyncStatus(list.id, now, e.message ?: e.javaClass.simpleName)
            return@withContext
        }

        when (result) {
            DownloadResult.NotModified -> db.lists().updateSyncStatus(list.id, now, null)
            is DownloadResult.Updated -> {
                val parsed = result.parsed
                val error = if (parsed.truncated) "Only the first ${parsed.rules.size} rules were imported" else null
                db.withTransaction {
                    db.rules().deleteForList(list.id)
                    db.rules().insertAll(parsed.rules.map {
                        Rule(pattern = it.pattern, action = it.action, label = it.label, listId = list.id, createdAt = now, scope = it.scope)
                    })
                    db.lists().updateSynced(list.id, result.etag, now, error, parsed.rules.size, parsed.skipped)
                }
            }
        }
    }
}
