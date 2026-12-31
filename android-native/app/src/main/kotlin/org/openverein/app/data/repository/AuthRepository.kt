package org.openverein.app.data.repository

import androidx.room.withTransaction
import org.openverein.app.core.PairingPayload
import org.openverein.app.core.SessionStore
import org.openverein.app.core.StoredSession
import org.openverein.app.data.local.OpenVereinDatabase
import org.openverein.app.data.remote.OpenVereinApi
import org.openverein.app.data.sync.SyncManager

class AuthRepository(
    private val api: OpenVereinApi,
    private val sessionStore: SessionStore,
    private val db: OpenVereinDatabase,
    private val syncManager: SyncManager,
) {
    val sessionFlow = sessionStore.sessionFlow

    suspend fun pair(payload: PairingPayload, deviceName: String): StoredSession {
        val response = api.exchangePairingCode(
            serverUrl = payload.serverUrl,
            code = payload.code,
            deviceName = deviceName.trim().ifBlank { "Android-App" },
        )
        val previous = sessionStore.currentSession()
        val switchingAccountOrServer = previous != null && (
            previous.serverUrl != payload.serverUrl ||
                previous.organizationId != response.me.organization.id ||
                previous.userId != response.me.id
            )
        if (switchingAccountOrServer) {
            db.withTransaction {
                db.pendingOperationDao().deleteAll()
                db.memberDao().deleteAll()
                db.clubExitRulesDao().deleteAll()
            }
        }
        val session = StoredSession(
            serverUrl = payload.serverUrl,
            token = response.token,
            tokenId = response.tokenId,
            userId = response.me.id,
            userName = response.me.name,
            userEmail = response.me.email,
            organizationId = response.me.organization.id,
            organizationName = response.me.organization.name,
            brandPrimary = response.me.organization.brandPrimary,
            membersPermission = response.me.permissions["members"] ?: "none",
            restrictedFields = response.me.restricted,
            roles = response.me.roles,
            lastSyncedAtEpochMs = if (switchingAccountOrServer) null else previous?.lastSyncedAtEpochMs,
        )
        sessionStore.saveSession(session)
        syncManager.resetAuthExpired()
        syncManager.triggerBackgroundSync()
        return session
    }

    suspend fun disconnectAndClear() {
        val session = sessionStore.currentSession()
        if (session != null) {
            runCatching { api.disconnect(session.serverUrl, session.token) }
        }
        syncManager.cancelScheduledWork()
        db.withTransaction {
            db.pendingOperationDao().deleteAll()
            db.memberDao().deleteAll()
            db.clubExitRulesDao().deleteAll()
        }
        sessionStore.clear()
    }
}
