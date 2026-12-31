package org.openverein.app.data.sync

data class SyncUiStatus(
    val isSyncing: Boolean = false,
    val isOnline: Boolean = true,
    val pendingCount: Int = 0,
    val failedCount: Int = 0,
    val authExpired: Boolean = false,
    val lastSyncedAtEpochMs: Long? = null,
    val lastError: String? = null,
)
