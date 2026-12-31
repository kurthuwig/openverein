package org.openverein.app.data.repository

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.openverein.app.core.SessionStore
import org.openverein.app.data.local.ClubExitRulesEntity
import org.openverein.app.data.local.MemberEntity
import org.openverein.app.data.local.OpenVereinDatabase
import org.openverein.app.data.local.PendingOperationEntity
import org.openverein.app.data.remote.OpenVereinApi
import org.openverein.app.data.remote.ResignRequest
import org.openverein.app.data.remote.TerminationPreviewDto
import org.openverein.app.data.sync.SyncManager
import java.time.LocalDate

class MemberRepository(
    private val db: OpenVereinDatabase,
    private val api: OpenVereinApi,
    private val sessionStore: SessionStore,
    private val syncManager: SyncManager,
    private val json: Json,
) {
    fun observeMembers(): Flow<List<MemberEntity>> = db.memberDao().observeAll()

    fun observeMember(id: String): Flow<MemberEntity?> = db.memberDao().observeById(id)

    fun observeExitRules(): Flow<ClubExitRulesEntity?> = db.clubExitRulesDao().observe()

    fun observePendingOperations(): Flow<List<PendingOperationEntity>> =
        db.pendingOperationDao().observeAll()

    suspend fun getMember(id: String): MemberEntity? = db.memberDao().getById(id)

    /**
     * Best-effort online detail refresh when opening a member card.
     * Skips overwriting when the member has unpushed local changes.
     */
    suspend fun refreshMemberDetailIfOnline(memberId: String) {
        val session = sessionStore.currentSession() ?: return
        if (db.pendingOperationDao().countForMember(memberId) > 0) return
        val detail = runCatching { api.getMemberDetail(session.serverUrl, session.token, memberId) }.getOrNull()
            ?: return
        val now = System.currentTimeMillis()
        db.withTransaction {
            if (db.pendingOperationDao().countForMember(memberId) > 0) return@withTransaction
            val existing = db.memberDao().getById(memberId)
            db.memberDao().upsert(
                MemberEntity.fromDetail(
                    dto = detail,
                    existing = existing,
                    json = json,
                    syncedAtMs = now,
                    hasPendingChanges = false,
                ),
            )
        }
    }

    suspend fun fetchTerminationPreviewOnline(
        memberId: String,
        noticeDate: String,
        exitDate: String? = null,
    ): TerminationPreviewDto? {
        val session = sessionStore.currentSession() ?: return null
        return runCatching {
            api.getTerminationPreview(session.serverUrl, session.token, memberId, noticeDate, exitDate)
        }.getOrNull()
    }

    /**
     * Applies member master-data changes optimistically in Room and enqueues (or coalesces) a
     * last-one-wins `PATCH_MEMBER` operation in one atomic transaction.
     */
    suspend fun saveMemberEditsOfflineFirst(
        updatedMember: MemberEntity,
        changedFields: Map<String, JsonElement>,
    ) {
        if (changedFields.isEmpty()) return
        val now = System.currentTimeMillis()
        db.withTransaction {
            db.memberDao().upsert(updatedMember.copy(hasPendingChanges = true))
            val existingPatch = db.pendingOperationDao().findLatestPendingPatch(updatedMember.id)
            if (existingPatch != null) {
                val merged = buildMap<String, JsonElement> {
                    val prev = runCatching {
                        json.decodeFromString(JsonObject.serializer(), existingPatch.payloadJson)
                    }.getOrNull()
                    if (prev != null) putAll(prev)
                    putAll(changedFields)
                }
                db.pendingOperationDao().update(
                    existingPatch.copy(
                        memberName = updatedMember.displayName(),
                        payloadJson = json.encodeToString(JsonObject.serializer(), JsonObject(merged)),
                        updatedAtEpochMs = now,
                    ),
                )
            } else {
                db.pendingOperationDao().insert(
                    PendingOperationEntity(
                        memberId = updatedMember.id,
                        memberName = updatedMember.displayName(),
                        type = PendingOperationEntity.TYPE_PATCH_MEMBER,
                        payloadJson = json.encodeToString(JsonObject.serializer(), JsonObject(changedFields)),
                        createdAtEpochMs = now,
                        updatedAtEpochMs = now,
                    ),
                )
            }
        }
        syncManager.triggerBackgroundSync()
    }

    /**
     * Records a resignation optimistically in Room and queues `RESIGN_MEMBER` for sync.
     */
    suspend fun resignMemberOfflineFirst(
        member: MemberEntity,
        noticeDate: String,
        exitDate: String,
        exitReason: String?,
    ) {
        val now = System.currentTimeMillis()
        val today = LocalDate.now().toString()
        val newStatus = if (exitDate < today) "former" else "resigned"
        val cleanReason = exitReason?.trim()?.takeIf { it.isNotEmpty() }
        val request = ResignRequest(noticeDate = noticeDate, exitDate = exitDate, exitReason = cleanReason)

        db.withTransaction {
            db.memberDao().upsert(
                member.copy(
                    status = newStatus,
                    noticeDate = noticeDate,
                    exitDate = exitDate,
                    exitReason = cleanReason,
                    hasPendingChanges = true,
                ),
            )
            db.pendingOperationDao().insert(
                PendingOperationEntity(
                    memberId = member.id,
                    memberName = member.displayName(),
                    type = PendingOperationEntity.TYPE_RESIGN_MEMBER,
                    payloadJson = json.encodeToString(ResignRequest.serializer(), request),
                    createdAtEpochMs = now,
                    updatedAtEpochMs = now,
                ),
            )
        }
        syncManager.triggerBackgroundSync()
    }

    /**
     * Withdraws a resignation optimistically in Room and queues `WITHDRAW_RESIGNATION` for sync.
     */
    suspend fun withdrawResignationOfflineFirst(member: MemberEntity) {
        val now = System.currentTimeMillis()
        val today = LocalDate.now().toString()
        val newStatus = if (!member.joinDate.isNullOrBlank() && member.joinDate > today) "future" else "active"

        db.withTransaction {
            db.memberDao().upsert(
                member.copy(
                    status = newStatus,
                    noticeDate = null,
                    exitDate = null,
                    exitReason = null,
                    hasPendingChanges = true,
                ),
            )
            db.pendingOperationDao().insert(
                PendingOperationEntity(
                    memberId = member.id,
                    memberName = member.displayName(),
                    type = PendingOperationEntity.TYPE_WITHDRAW_RESIGNATION,
                    payloadJson = "{}",
                    createdAtEpochMs = now,
                    updatedAtEpochMs = now,
                ),
            )
        }
        syncManager.triggerBackgroundSync()
    }

    suspend fun retryOperation(opId: Long) {
        val op = db.pendingOperationDao().getById(opId) ?: return
        db.pendingOperationDao().update(
            op.copy(
                status = PendingOperationEntity.STATUS_PENDING,
                lastError = null,
                updatedAtEpochMs = System.currentTimeMillis(),
            ),
        )
        syncManager.triggerBackgroundSync()
    }

    suspend fun discardOperation(opId: Long) {
        val op = db.pendingOperationDao().getById(opId) ?: return
        db.withTransaction {
            db.pendingOperationDao().deleteById(opId)
            val remaining = db.pendingOperationDao().countForMember(op.memberId)
            if (remaining == 0) {
                db.memberDao().setPendingFlag(op.memberId, false)
            }
        }
        refreshMemberDetailIfOnline(op.memberId)
    }
}
