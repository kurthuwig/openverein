package org.openverein.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.json.Json

@Entity(tableName = "club_exit_rules")
data class ClubExitRulesEntity(
    @PrimaryKey val id: Int = 1,
    val noticeWeeks: Int,
    val exitAt: String,
    val fiscalStartMonth: Int,
    val exitReasonsJson: String,
    val updatedAtEpochMs: Long,
) {
    fun exitReasons(json: Json): List<String> =
        runCatching { json.decodeFromString<List<String>>(exitReasonsJson) }.getOrDefault(emptyList())
}
