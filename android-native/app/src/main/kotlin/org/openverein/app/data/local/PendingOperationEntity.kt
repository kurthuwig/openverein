package org.openverein.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "pending_operations")
data class PendingOperationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val memberId: String,
    val memberName: String,
    val type: String,
    val payloadJson: String,
    val status: String = STATUS_PENDING,
    val attemptCount: Int = 0,
    val lastError: String? = null,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
) {
    companion object {
        const val TYPE_PATCH_MEMBER = "PATCH_MEMBER"
        const val TYPE_RESIGN_MEMBER = "RESIGN_MEMBER"
        const val TYPE_WITHDRAW_RESIGNATION = "WITHDRAW_RESIGNATION"

        const val STATUS_PENDING = "PENDING"
        const val STATUS_FAILED_PERMANENT = "FAILED_PERMANENT"
    }
}
