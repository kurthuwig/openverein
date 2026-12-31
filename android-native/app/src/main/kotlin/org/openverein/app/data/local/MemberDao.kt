package org.openverein.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MemberDao {
    @Query(
        """
        SELECT * FROM members
        ORDER BY
            CASE WHEN kind = 'organisation' THEN LOWER(COALESCE(companyName, ''))
                 ELSE LOWER(COALESCE(lastName, '') || ' ' || COALESCE(firstName, ''))
            END ASC,
            id ASC
        """,
    )
    fun observeAll(): Flow<List<MemberEntity>>

    @Query("SELECT * FROM members WHERE id = :id")
    fun observeById(id: String): Flow<MemberEntity?>

    @Query("SELECT * FROM members WHERE id = :id")
    suspend fun getById(id: String): MemberEntity?

    @Query("SELECT * FROM members")
    suspend fun getAllSnapshot(): List<MemberEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(members: List<MemberEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(member: MemberEntity)

    @Query("UPDATE members SET hasPendingChanges = :hasPending WHERE id = :memberId")
    suspend fun setPendingFlag(memberId: String, hasPending: Boolean)

    @Query("DELETE FROM members WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM members")
    suspend fun deleteAll()
}
