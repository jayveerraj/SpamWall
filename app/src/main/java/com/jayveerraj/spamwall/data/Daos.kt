package com.jayveerraj.spamwall.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.jayveerraj.spamwall.rules.RuleSpec
import kotlinx.coroutines.flow.Flow

@Dao
interface RuleDao {
    /** Every rule that takes part in screening: enabled, and from an enabled list if it came from one. */
    @Query(
        """
        SELECT r.id, r.pattern, r.action, r.label, l.name AS source, r.scope
        FROM rules r LEFT JOIN lists l ON r.listId = l.id
        WHERE r.enabled = 1 AND (r.listId IS NULL OR l.enabled = 1)
        """
    )
    fun observeActive(): Flow<List<RuleSpec>>

    @Query("SELECT * FROM rules WHERE listId IS NULL ORDER BY createdAt DESC")
    fun observeOwn(): Flow<List<Rule>>

    @Upsert
    suspend fun upsert(rule: Rule)

    @Insert
    suspend fun insert(rule: Rule): Long

    @Delete
    suspend fun delete(rule: Rule)

    @Insert
    suspend fun insertAll(rules: List<Rule>)

    @Query("DELETE FROM rules WHERE listId = :listId")
    suspend fun deleteForList(listId: Long)
}

@Dao
interface ListDao {
    @Query("SELECT * FROM lists ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<RuleList>>

    @Query("SELECT * FROM lists WHERE enabled = 1")
    suspend fun enabled(): List<RuleList>

    @Query("SELECT COUNT(*) FROM lists WHERE url = :url")
    suspend fun countWithUrl(url: String): Int

    @Insert
    suspend fun insert(list: RuleList): Long

    @Update
    suspend fun update(list: RuleList)

    /** Only touches sync columns, so a sync never undoes the user toggling or renaming the list meanwhile. */
    @Query(
        """
        UPDATE lists SET etag = :etag, lastSyncAt = :syncedAt, lastError = :error, ruleCount = :ruleCount,
            skippedCount = :skippedCount
        WHERE id = :id
        """
    )
    suspend fun updateSynced(id: Long, etag: String?, syncedAt: Long, error: String?, ruleCount: Int, skippedCount: Int)

    @Query("UPDATE lists SET lastSyncAt = :syncedAt, lastError = :error WHERE id = :id")
    suspend fun updateSyncStatus(id: Long, syncedAt: Long, error: String?)

    @Delete
    suspend fun delete(list: RuleList)
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history ORDER BY time DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<ScreeningEvent>>

    @Query("SELECT * FROM history WHERE time >= :since ORDER BY time DESC LIMIT :limit")
    suspend fun recent(limit: Int, since: Long): List<ScreeningEvent>

    @Insert
    suspend fun insert(event: ScreeningEvent)

    /** Calls only: a message from the same number doesn't make a call "repeated". */
    @Query("SELECT COUNT(*) FROM history WHERE digits = :digits AND time >= :since AND time < :until AND channel = 'CALL'")
    suspend fun countCallsBetween(digits: String, since: Long, until: Long): Int

    @Query("DELETE FROM history WHERE id NOT IN (SELECT id FROM history ORDER BY time DESC LIMIT :keep)")
    suspend fun trim(keep: Int)

    @Query("DELETE FROM history")
    suspend fun clear()
}

@Dao
interface ConnectedAppDao {
    @Query("SELECT * FROM connected_apps ORDER BY label COLLATE NOCASE")
    fun observeAll(): Flow<List<ConnectedApp>>

    @Upsert
    suspend fun upsert(app: ConnectedApp)

    @Query("DELETE FROM connected_apps WHERE packageName = :packageName")
    suspend fun delete(packageName: String)
}
