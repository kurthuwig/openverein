package org.openverein.app.data.sync

import android.content.Context
import androidx.room.withTransaction
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.openverein.app.core.NetworkMonitor
import org.openverein.app.core.SessionStore
import org.openverein.app.core.StoredSession
import org.openverein.app.data.local.ClubExitRulesEntity
import org.openverein.app.data.local.MemberEntity
import org.openverein.app.data.local.OpenVereinDatabase
import org.openverein.app.data.local.PendingOperationEntity
import org.openverein.app.data.remote.ApiException
import org.openverein.app.data.remote.MemberDetailDto
import org.openverein.app.data.remote.MemberListItemDto
import org.openverein.app.data.remote.OpenVereinApi
import org.openverein.app.data.remote.ResignRequest
import java.util.concurrent.TimeUnit

enum class SyncOutcome {
    SUCCESS,
    RETRY,
    AUTH_EXPIRED,
    SKIPPED_NO_SESSION,
}

/**
 * Offline-first, last-one-wins sync coordinator built for unreliable mobile connections:
 * - Serializes concurrent triggers via [Mutex].
 * - Always pushes pending local mutations first (FIFO), then pulls fresh server state.
 * - Handles dropped responses after server commit on resignation transitions cleanly.
 * - Never overwrites local members that still have unpushed edits.
 */
class SyncManager(
    private val context: Context,
    private val db: OpenVereinDatabase,
    private val api: OpenVereinApi,
    private val sessionStore: SessionStore,
    private val networkMonitor: NetworkMonitor,
    private val json: Json,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()

    private val isSyncing = MutableStateFlow(false)
    private val authExpired = MutableStateFlow(false)
    private val lastError = MutableStateFlow<String?>(null)

    val status: StateFlow<SyncUiStatus> = combine(
        isSyncing,
        networkMonitor.isOnline,
        db.pendingOperationDao().observeTotalCount(),
        db.pendingOperationDao().observeFailedCount(),
        authExpired,
        sessionStore.sessionFlow,
        lastError,
    ) { values ->
        val syncing = values[0] as Boolean
        val online = values[1] as Boolean
        val pending = values[2] as Int
        val failed = values[3] as Int
        val expired = values[4] as Boolean
        val session = values[5] as StoredSession?
        val error = values[6] as String?
        SyncUiStatus(
            isSyncing = syncing,
            isOnline = online,
            pendingCount = pending,
            failedCount = failed,
            authExpired = expired,
            lastSyncedAtEpochMs = session?.lastSyncedAtEpochMs,
            lastError = error,
        )
    }.stateIn(scope, SharingStarted.Eagerly, SyncUiStatus())

    @Volatile
    private var lastSuccessElapsedMs: Long = 0L

    init {
        // Auto-sync whenever mobile connectivity returns while the app process is alive.
        scope.launch {
            networkMonitor.isOnline
                .drop(1)
                .filter { it }
                .collect {
                    if (sessionStore.currentSession() != null) {
                        val pending = db.pendingOperationDao().getPendingFifo().size
                        val recentlySynced = System.currentTimeMillis() - lastSuccessElapsedMs < 5_000L
                        if (pending > 0 || !recentlySynced) {
                            syncNow()
                        }
                    }
                }
        }
    }

    fun triggerBackgroundSync() {
        if (networkMonitor.checkCurrentlyOnline()) {
            scope.launch { syncNow() }
        } else {
            scheduleWorkManagerSync()
        }
    }

    fun scheduleWorkManagerSync() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    fun cancelScheduledWork() {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        authExpired.value = false
        lastError.value = null
    }

    fun resetAuthExpired() {
        authExpired.value = false
        lastError.value = null
    }

    suspend fun syncNow(): SyncOutcome = syncMutex.withLock {
        val session = sessionStore.currentSession() ?: return@withLock SyncOutcome.SKIPPED_NO_SESSION
        if (!networkMonitor.checkCurrentlyOnline()) {
            scheduleWorkManagerSync()
            return@withLock SyncOutcome.RETRY
        }

        isSyncing.value = true
        lastError.value = null
        try {
            // 1. Push pending local edits / resignations in FIFO order.
            val pushOutcome = pushPendingOperations(session)
            if (pushOutcome == SyncOutcome.AUTH_EXPIRED) {
                authExpired.value = true
                lastError.value = "Sitzung abgelaufen oder widerrufen. Bitte neu koppeln."
                return@withLock SyncOutcome.AUTH_EXPIRED
            }
            if (pushOutcome == SyncOutcome.RETRY) {
                scheduleWorkManagerSync()
                return@withLock SyncOutcome.RETRY
            }

            // 2. Refresh user profile / permissions (detects permission or club changes).
            refreshProfile(session)

            // 3. Refresh club exit rules for offline resignation proposals (best effort).
            refreshExitRules(session)

            // 4. Pull full member list (including former) and merge safely into Room.
            pullMembers(session)

            authExpired.value = false
            val finishedAt = System.currentTimeMillis()
            lastSuccessElapsedMs = finishedAt
            sessionStore.updateLastSyncedAt(finishedAt)
            SyncOutcome.SUCCESS
        } catch (e: ApiException.Unauthorized) {
            authExpired.value = true
            lastError.value = e.message ?: "Anmeldung abgelaufen. Bitte neu koppeln."
            SyncOutcome.AUTH_EXPIRED
        } catch (e: ApiException.Transient) {
            lastError.value = e.message ?: "Verbindung unterbrochen – wird automatisch wiederholt."
            scheduleWorkManagerSync()
            SyncOutcome.RETRY
        } catch (e: ApiException) {
            lastError.value = e.message ?: "Synchronisationsfehler."
            SyncOutcome.SUCCESS
        } finally {
            isSyncing.value = false
        }
    }

    private suspend fun pushPendingOperations(session: StoredSession): SyncOutcome {
        val pendingOps = db.pendingOperationDao().getPendingFifo()
        for (op in pendingOps) {
            try {
                val updatedDetail = executeSingleOperation(session, op)
                completeOperationSuccess(op, updatedDetail)
            } catch (e: ApiException.Unauthorized) {
                throw e
            } catch (e: ApiException.Transient) {
                db.pendingOperationDao().update(
                    op.copy(
                        attemptCount = op.attemptCount + 1,
                        lastError = e.message,
                        updatedAtEpochMs = System.currentTimeMillis(),
                    ),
                )
                lastError.value = e.message
                return SyncOutcome.RETRY
            } catch (e: ApiException.Conflict) {
                // Flaky network recovery: a previous attempt may have committed on the server
                // right before the mobile connection dropped. Inspect authoritative server state.
                val reconciled = tryReconcileConflict(session, op)
                if (reconciled != null) {
                    completeOperationSuccess(op, reconciled)
                } else {
                    markPermanentFailure(op, e.message ?: "Konflikt auf dem Server.")
                }
            } catch (e: ApiException.Client) {
                markPermanentFailure(op, e.message ?: "Ungültige Änderung.")
            }
        }
        return SyncOutcome.SUCCESS
    }

    private suspend fun executeSingleOperation(
        session: StoredSession,
        op: PendingOperationEntity,
    ): MemberDetailDto {
        return when (op.type) {
            PendingOperationEntity.TYPE_PATCH_MEMBER -> {
                val patchObj = json.decodeFromString(JsonObject.serializer(), op.payloadJson)
                api.patchMemberLastWins(session.serverUrl, session.token, op.memberId, patchObj)
            }

            PendingOperationEntity.TYPE_RESIGN_MEMBER -> {
                val req = json.decodeFromString(ResignRequest.serializer(), op.payloadJson)
                api.resignMember(session.serverUrl, session.token, op.memberId, req)
            }

            PendingOperationEntity.TYPE_WITHDRAW_RESIGNATION -> {
                api.withdrawResignation(session.serverUrl, session.token, op.memberId)
            }

            else -> throw ApiException.Client(400, "Unbekannter Vorgangstyp: ${op.type}")
        }
    }

    private suspend fun tryReconcileConflict(
        session: StoredSession,
        op: PendingOperationEntity,
    ): MemberDetailDto? {
        val current = runCatching {
            api.getMemberDetail(session.serverUrl, session.token, op.memberId)
        }.getOrNull() ?: return null

        return when (op.type) {
            PendingOperationEntity.TYPE_RESIGN_MEMBER ->
                if (current.status == "resigned" || current.status == "former") current else null

            PendingOperationEntity.TYPE_WITHDRAW_RESIGNATION ->
                if (current.status == "active" || current.status == "future") current else null

            else -> null
        }
    }

    private suspend fun completeOperationSuccess(
        op: PendingOperationEntity,
        updatedDetail: MemberDetailDto,
    ) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            db.pendingOperationDao().deleteById(op.id)
            val remaining = db.pendingOperationDao().countForMember(op.memberId)
            val existing = db.memberDao().getById(op.memberId)
            if (remaining == 0) {
                db.memberDao().upsert(
                    MemberEntity.fromDetail(
                        dto = updatedDetail,
                        existing = existing,
                        json = json,
                        syncedAtMs = now,
                        hasPendingChanges = false,
                    ),
                )
            }
        }
    }

    private suspend fun markPermanentFailure(op: PendingOperationEntity, reason: String) {
        db.pendingOperationDao().update(
            op.copy(
                status = PendingOperationEntity.STATUS_FAILED_PERMANENT,
                attemptCount = op.attemptCount + 1,
                lastError = reason,
                updatedAtEpochMs = System.currentTimeMillis(),
            ),
        )
    }

    private suspend fun refreshProfile(session: StoredSession) {
        val me = api.getMe(session.serverUrl, session.token)
        sessionStore.updateProfile(
            userName = me.name,
            userEmail = me.email,
            organizationName = me.organization.name,
            brandPrimary = me.organization.brandPrimary,
            membersPermission = me.permissions["members"] ?: "none",
            restrictedFields = me.restricted,
            roles = me.roles,
        )
    }

    private suspend fun refreshExitRules(session: StoredSession) {
        runCatching {
            val rules = api.getExitRules(session.serverUrl, session.token)
            db.clubExitRulesDao().upsert(
                ClubExitRulesEntity(
                    id = 1,
                    noticeWeeks = rules.noticeWeeks,
                    exitAt = rules.exitAt,
                    fiscalStartMonth = rules.fiscalStartMonth,
                    exitReasonsJson = json.encodeToString(rules.exitReasons),
                    updatedAtEpochMs = System.currentTimeMillis(),
                ),
            )
        }
    }

    private suspend fun pullMembers(session: StoredSession) {
        val remoteItems = mutableListOf<MemberListItemDto>()
        var cursor: String? = null
        var safetyPages = 0
        do {
            val page = api.getMembersPage(session.serverUrl, session.token, cursor = cursor, limit = 200)
            remoteItems.addAll(page.items)
            cursor = page.nextCursor
            safetyPages++
        } while (cursor != null && safetyPages < 100)

        val now = System.currentTimeMillis()
        db.withTransaction {
            val existingById = db.memberDao().getAllSnapshot().associateBy { it.id }
            val protectedMemberIds = db.pendingOperationDao().getMemberIdsWithOperations().toSet()
            val remoteIds = remoteItems.map { it.id }.toSet()

            val toUpsert = remoteItems.mapNotNull { item ->
                if (item.id in protectedMemberIds) {
                    null
                } else {
                    MemberEntity.fromListItem(item, existingById[item.id], json, now)
                }
            }
            if (toUpsert.isNotEmpty()) {
                db.memberDao().upsertAll(toUpsert)
            }

            val deletedIds = existingById.keys.filter { it !in remoteIds && it !in protectedMemberIds }
            if (deletedIds.isNotEmpty()) {
                deletedIds.chunked(500).forEach { chunk -> db.memberDao().deleteByIds(chunk) }
            }
        }
    }

    companion object {
        private const val WORK_NAME = "openverein_member_sync"
    }
}
