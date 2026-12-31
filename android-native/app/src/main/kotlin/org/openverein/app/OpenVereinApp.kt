package org.openverein.app

import android.app.Application
import kotlinx.serialization.json.Json
import org.openverein.app.core.CryptoManager
import org.openverein.app.core.NetworkMonitor
import org.openverein.app.core.SessionStore
import org.openverein.app.data.local.OpenVereinDatabase
import org.openverein.app.data.remote.OpenVereinApi
import org.openverein.app.data.repository.AuthRepository
import org.openverein.app.data.repository.MemberRepository
import org.openverein.app.data.sync.SyncManager

class OpenVereinApp : Application() {
    val json: Json by lazy {
        Json {
            ignoreUnknownKeys = true
            explicitNulls = true
            encodeDefaults = true
        }
    }

    val cryptoManager: CryptoManager by lazy { CryptoManager() }
    val sessionStore: SessionStore by lazy { SessionStore(this, cryptoManager, json) }
    val networkMonitor: NetworkMonitor by lazy { NetworkMonitor(this) }
    val database: OpenVereinDatabase by lazy { OpenVereinDatabase.build(this) }
    val api: OpenVereinApi by lazy { OpenVereinApi(json) }

    val syncManager: SyncManager by lazy {
        SyncManager(
            context = this,
            db = database,
            api = api,
            sessionStore = sessionStore,
            networkMonitor = networkMonitor,
            json = json,
        )
    }

    val authRepository: AuthRepository by lazy {
        AuthRepository(api, sessionStore, database, syncManager)
    }

    val memberRepository: MemberRepository by lazy {
        MemberRepository(database, api, sessionStore, syncManager, json)
    }
}
