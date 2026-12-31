package org.openverein.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ClubExitRulesDao {
    @Query("SELECT * FROM club_exit_rules WHERE id = 1")
    fun observe(): Flow<ClubExitRulesEntity?>

    @Query("SELECT * FROM club_exit_rules WHERE id = 1")
    suspend fun get(): ClubExitRulesEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rules: ClubExitRulesEntity)

    @Query("DELETE FROM club_exit_rules")
    suspend fun deleteAll()
}
