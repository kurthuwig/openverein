package org.openverein.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        MemberEntity::class,
        PendingOperationEntity::class,
        ClubExitRulesEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class OpenVereinDatabase : RoomDatabase() {
    abstract fun memberDao(): MemberDao
    abstract fun pendingOperationDao(): PendingOperationDao
    abstract fun clubExitRulesDao(): ClubExitRulesDao

    companion object {
        fun build(context: Context): OpenVereinDatabase = Room.databaseBuilder(
            context.applicationContext,
            OpenVereinDatabase::class.java,
            "openverein_offline.db",
        ).build()
    }
}
