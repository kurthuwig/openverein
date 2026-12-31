package org.openverein.app.ui.members

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import org.openverein.app.core.SessionStore
import org.openverein.app.core.StoredSession
import org.openverein.app.data.local.MemberEntity
import org.openverein.app.data.repository.AuthRepository
import org.openverein.app.data.repository.MemberRepository
import org.openverein.app.data.sync.SyncManager
import org.openverein.app.data.sync.SyncUiStatus

enum class MemberFilter(val label: String) {
    CURRENT("Aktuelle"),
    RESIGNED("Gekündigt"),
    FORMER("Ehemalige"),
    ALL("Alle"),
    PENDING("Ungesynct"),
}

data class MembersListUiState(
    val session: StoredSession? = null,
    val members: List<MemberEntity> = emptyList(),
    val totalCount: Int = 0,
    val searchQuery: String = "",
    val filter: MemberFilter = MemberFilter.CURRENT,
    val syncStatus: SyncUiStatus = SyncUiStatus(),
    val isRefreshing: Boolean = false,
)

class MembersListViewModel(
    private val memberRepository: MemberRepository,
    private val authRepository: AuthRepository,
    private val syncManager: SyncManager,
    sessionStore: SessionStore,
    val json: Json,
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val filter = MutableStateFlow(MemberFilter.CURRENT)
    private val isRefreshing = MutableStateFlow(false)

    val state: StateFlow<MembersListUiState> = combine(
        sessionStore.sessionFlow,
        memberRepository.observeMembers(),
        searchQuery,
        filter,
        syncManager.status,
        isRefreshing,
    ) { values ->
        val session = values[0] as StoredSession?
        @Suppress("UNCHECKED_CAST")
        val allMembers = values[1] as List<MemberEntity>
        val query = values[2] as String
        val activeFilter = values[3] as MemberFilter
        val syncStatus = values[4] as SyncUiStatus
        val refreshing = values[5] as Boolean

        val filtered = allMembers.filter { member ->
            val matchesFilter = when (activeFilter) {
                MemberFilter.CURRENT -> member.status !in setOf("former", "rejected")
                MemberFilter.RESIGNED -> member.status == "resigned"
                MemberFilter.FORMER -> member.status in setOf("former", "rejected")
                MemberFilter.ALL -> true
                MemberFilter.PENDING -> member.hasPendingChanges
            }
            if (!matchesFilter) return@filter false
            if (query.isBlank()) return@filter true
            val needle = query.trim().lowercase()
            member.displayName().lowercase().contains(needle) ||
                member.membershipNumber.lowercase().contains(needle) ||
                member.city.orEmpty().lowercase().contains(needle) ||
                member.email.orEmpty().lowercase().contains(needle) ||
                member.phone.orEmpty().lowercase().contains(needle)
        }

        MembersListUiState(
            session = session,
            members = filtered,
            totalCount = allMembers.size,
            searchQuery = query,
            filter = activeFilter,
            syncStatus = syncStatus,
            isRefreshing = refreshing,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MembersListUiState(),
    )

    fun onSearchQueryChanged(query: String) {
        searchQuery.value = query
    }

    fun onFilterChanged(selected: MemberFilter) {
        filter.value = selected
    }

    fun refreshNow() {
        viewModelScope.launch {
            isRefreshing.value = true
            try {
                syncManager.syncNow()
            } finally {
                isRefreshing.value = false
            }
        }
    }

    fun signOut(onDone: () -> Unit) {
        viewModelScope.launch {
            authRepository.disconnectAndClear()
            onDone()
        }
    }

    companion object {
        fun factory(
            memberRepository: MemberRepository,
            authRepository: AuthRepository,
            syncManager: SyncManager,
            sessionStore: SessionStore,
            json: Json,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MembersListViewModel(
                    memberRepository = memberRepository,
                    authRepository = authRepository,
                    syncManager = syncManager,
                    sessionStore = sessionStore,
                    json = json,
                ) as T
            }
        }
    }
}
