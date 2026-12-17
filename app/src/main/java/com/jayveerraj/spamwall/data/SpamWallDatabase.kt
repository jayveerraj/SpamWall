package com.jayveerraj.spamwall.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [RuleList::class, Rule::class, CallEvent::class], version = 1, exportSchema = true)
abstract class SpamWallDatabase : RoomDatabase() {
    abstract fun rules(): RuleDao
    abstract fun lists(): ListDao
    abstract fun history(): HistoryDao

    companion object {
        fun create(context: Context): SpamWallDatabase =
            Room.databaseBuilder(context, SpamWallDatabase::class.java, "spamwall.db").build()
    }
}
