package org.openverein.app.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val Context.sessionDataStore: DataStore<Preferences> by preferencesDataStore(name = "openverein_session")

@Serializable
data class StoredSession(
    val serverUrl: String,
    val token: String,
    val tokenId: String,
    val userId: String,
    val userName: String,
    val userEmail: String,
    val organizationId: String,
    val organizationName: String,
    val brandPrimary: String? = null,
    val membersPermission: String = "read",
    val restrictedFields: List<String> = emptyList(),
    val roles: List<String> = emptyList(),
    val lastSyncedAtEpochMs: Long? = null,
) {
    val canWriteMembers: Boolean get() = membersPermission == "write"
    val canReadMembers: Boolean get() = membersPermission == "read" || membersPermission == "write"
}

class SessionStore(
    private val context: Context,
    private val crypto: CryptoManager,
    private val json: Json,
) {
    private object Keys {
        val SERVER_URL = stringPreferencesKey("server_url")
        val ENCRYPTED_TOKEN = stringPreferencesKey("encrypted_token")
        val TOKEN_ID = stringPreferencesKey("token_id")
        val USER_ID = stringPreferencesKey("user_id")
        val USER_NAME = stringPreferencesKey("user_name")
        val USER_EMAIL = stringPreferencesKey("user_email")
        val ORG_ID = stringPreferencesKey("org_id")
        val ORG_NAME = stringPreferencesKey("org_name")
        val BRAND_PRIMARY = stringPreferencesKey("brand_primary")
        val MEMBERS_PERMISSION = stringPreferencesKey("members_permission")
        val RESTRICTED_FIELDS = stringPreferencesKey("restricted_fields")
        val ROLES = stringPreferencesKey("roles")
        val LAST_SYNCED_AT = longPreferencesKey("last_synced_at")
    }

    val sessionFlow: Flow<StoredSession?> = context.sessionDataStore.data.map { prefs ->
        val serverUrl = prefs[Keys.SERVER_URL] ?: return@map null
        val encryptedToken = prefs[Keys.ENCRYPTED_TOKEN] ?: return@map null
        val token = crypto.decrypt(encryptedToken) ?: return@map null
        val userId = prefs[Keys.USER_ID] ?: return@map null
        StoredSession(
            serverUrl = serverUrl,
            token = token,
            tokenId = prefs[Keys.TOKEN_ID].orEmpty(),
            userId = userId,
            userName = prefs[Keys.USER_NAME].orEmpty(),
            userEmail = prefs[Keys.USER_EMAIL].orEmpty(),
            organizationId = prefs[Keys.ORG_ID].orEmpty(),
            organizationName = prefs[Keys.ORG_NAME].orEmpty(),
            brandPrimary = prefs[Keys.BRAND_PRIMARY],
            membersPermission = prefs[Keys.MEMBERS_PERMISSION] ?: "read",
            restrictedFields = prefs[Keys.RESTRICTED_FIELDS]?.let {
                runCatching { json.decodeFromString<List<String>>(it) }.getOrDefault(emptyList())
            } ?: emptyList(),
            roles = prefs[Keys.ROLES]?.let {
                runCatching { json.decodeFromString<List<String>>(it) }.getOrDefault(emptyList())
            } ?: emptyList(),
            lastSyncedAtEpochMs = prefs[Keys.LAST_SYNCED_AT],
        )
    }

    suspend fun currentSession(): StoredSession? = sessionFlow.first()

    suspend fun saveSession(session: StoredSession) {
        val encryptedToken = crypto.encrypt(session.token)
        context.sessionDataStore.edit { prefs ->
            prefs[Keys.SERVER_URL] = session.serverUrl.trimEnd('/')
            prefs[Keys.ENCRYPTED_TOKEN] = encryptedToken
            prefs[Keys.TOKEN_ID] = session.tokenId
            prefs[Keys.USER_ID] = session.userId
            prefs[Keys.USER_NAME] = session.userName
            prefs[Keys.USER_EMAIL] = session.userEmail
            prefs[Keys.ORG_ID] = session.organizationId
            prefs[Keys.ORG_NAME] = session.organizationName
            if (session.brandPrimary != null) {
                prefs[Keys.BRAND_PRIMARY] = session.brandPrimary
            } else {
                prefs.remove(Keys.BRAND_PRIMARY)
            }
            prefs[Keys.MEMBERS_PERMISSION] = session.membersPermission
            prefs[Keys.RESTRICTED_FIELDS] = json.encodeToString(session.restrictedFields)
            prefs[Keys.ROLES] = json.encodeToString(session.roles)
            if (session.lastSyncedAtEpochMs != null) {
                prefs[Keys.LAST_SYNCED_AT] = session.lastSyncedAtEpochMs
            }
        }
    }

    suspend fun updateProfile(
        userName: String,
        userEmail: String,
        organizationName: String,
        brandPrimary: String?,
        membersPermission: String,
        restrictedFields: List<String>,
        roles: List<String>,
    ) {
        context.sessionDataStore.edit { prefs ->
            prefs[Keys.USER_NAME] = userName
            prefs[Keys.USER_EMAIL] = userEmail
            prefs[Keys.ORG_NAME] = organizationName
            if (brandPrimary != null) prefs[Keys.BRAND_PRIMARY] = brandPrimary else prefs.remove(Keys.BRAND_PRIMARY)
            prefs[Keys.MEMBERS_PERMISSION] = membersPermission
            prefs[Keys.RESTRICTED_FIELDS] = json.encodeToString(restrictedFields)
            prefs[Keys.ROLES] = json.encodeToString(roles)
        }
    }

    suspend fun updateLastSyncedAt(epochMs: Long) {
        context.sessionDataStore.edit { prefs ->
            prefs[Keys.LAST_SYNCED_AT] = epochMs
        }
    }

    suspend fun clear() {
        context.sessionDataStore.edit { it.clear() }
    }
}
