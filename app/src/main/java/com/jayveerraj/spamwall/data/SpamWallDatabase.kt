package com.jayveerraj.spamwall.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [RuleList::class, Rule::class, ScreeningEvent::class, ConnectedApp::class],
    version = 2,
    exportSchema = true,
    autoMigrations = [
        // Rule scope and author, message events in the history, connected apps.
        AutoMigration(from = 1, to = 2),
    ],
)
abstract class SpamWallDatabase : RoomDatabase() {
    abstract fun rules(): RuleDao
    abstract fun lists(): ListDao
    abstract fun history(): HistoryDao
    abstract fun connectedApps(): ConnectedAppDao

    companion object {
        fun create(context: Context): SpamWallDatabase =
            Room.databaseBuilder(context, SpamWallDatabase::class.java, "spamwall.db").build()
    }
}
