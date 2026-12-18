package com.jayveerraj.spamwall.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.jayveerraj.spamwall.rules.Channel
import com.jayveerraj.spamwall.rules.RuleAction
import com.jayveerraj.spamwall.rules.RuleScope
import com.jayveerraj.spamwall.rules.VerdictReason

/** A rule list the user subscribed to, downloaded from [url] and refreshed daily. */
@Entity(tableName = "lists")
data class RuleList(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val url: String,
    val enabled: Boolean = true,
    /** HTTP ETag of the last download, so unchanged lists cost a single small request. */
    val etag: String? = null,
    val lastSyncAt: Long? = null,
    val lastError: String? = null,
    val ruleCount: Int = 0,
    val skippedCount: Int = 0,
)

/** A rule the user wrote ([listId] null) or one imported from a [RuleList]. */
@Entity(
    tableName = "rules",
    indices = [Index("listId")],
    foreignKeys = [
        ForeignKey(entity = RuleList::class, parentColumns = ["id"], childColumns = ["listId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class Rule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pattern: String,
    val action: RuleAction,
    val label: String = "",
    val enabled: Boolean = true,
    val listId: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "BOTH") val scope: RuleScope = RuleScope.BOTH,
    /** Package of the [ConnectedApp] that added the rule, null when the user wrote it in SpamWall. */
    val addedBy: String? = null,
)

/**
 * A call or message that was blocked, silenced, or let through only because it was a repeated call:
 * screened by SpamWall itself, or reported by a [ConnectedApp] ([reporter]).
 */
@Entity(tableName = "history", indices = [Index("digits"), Index("time")])
data class ScreeningEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Number or message sender name as shown to the user, empty for hidden callers. */
    val number: String,
    /** Normalized digits, used to recognize repeated calls; null for hidden callers and sender names. */
    val digits: String?,
    val time: Long,
    val action: RuleAction,
    val reason: VerdictReason,
    /** Label (or pattern) of the rule that matched, if a rule decided; the reporter's note for reported events. */
    val ruleLabel: String? = null,
    /** Name of the list that rule came from, null for the user's own rules. */
    val source: String? = null,
    @ColumnInfo(defaultValue = "CALL") val channel: Channel = Channel.CALL,
    /** Package of the [ConnectedApp] that screened or reported it; null when SpamWall screened a call itself. */
    val reporter: String? = null,
)

/**
 * An app the user allowed to use SpamWall's API. [certificates] are the SHA-256 digests (hex) of
 * its signing certificates at approval, so a different app reusing the package name is refused.
 */
@Entity(tableName = "connected_apps")
data class ConnectedApp(
    @PrimaryKey val packageName: String,
    val label: String,
    val certificates: String,
    val approvedAt: Long = System.currentTimeMillis(),
)
