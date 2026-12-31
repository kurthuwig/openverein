package org.openverein.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PendingOperationDao {
    @Query("SELECT * FROM pending_operations ORDER BY id ASC")
    fun observeAll(): Flow<List<PendingOperationEntity>>

    @Query("SELECT COUNT(*) FROM pending_operations")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM pending_operations WHERE status = 'FAILED_PERMANENT'")
    fun observeFailedCount(): Flow<Int>

    @Query("SELECT * FROM pending_operations WHERE status = 'PENDING' ORDER BY id ASC")
    suspend fun getPendingFifo(): List<PendingOperationEntity>

    @Query("SELECT DISTINCT memberId FROM pending_operations")
    suspend fun getMemberIdsWithOperations(): List<String>

    @Query("SELECT COUNT(*) FROM pending_operations WHERE memberId = :memberId")
    suspend fun countForMember(memberId: String): Int

    @Query("SELECT * FROM pending_operations WHERE memberId = :memberId AND type = 'PATCH_MEMBER' AND status = 'PENDING' ORDER BY id DESC LIMIT 1")
    suspend fun findLatestPendingPatch(memberId: String): PendingOperationEntity?

    @Query("SELECT * FROM pending_operations WHERE id = :id")
    suspend fun getById(id: Long): PendingOperationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(op: PendingOperationEntity): Long

    @Update
    suspend fun update(op: PendingOperationEntity)

    @Query("DELETE FROM pending_operations WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM pending_operations")
    suspend fun deleteAll()
}
