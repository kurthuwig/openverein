package org.openverein.app.ui.members

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import org.openverein.app.core.SessionStore
import org.openverein.app.data.local.MemberEntity
import org.openverein.app.data.repository.MemberRepository

data class MemberDetailUiState(
    val member: MemberEntity? = null,
    val canWrite: Boolean = false,
    val restrictedFields: Set<String> = emptySet(),
)

class MemberDetailViewModel(
    private val memberId: String,
    private val memberRepository: MemberRepository,
    sessionStore: SessionStore,
    val json: Json,
) : ViewModel() {

    val state: StateFlow<MemberDetailUiState> = combine(
        memberRepository.observeMember(memberId),
        sessionStore.sessionFlow,
    ) { member, session ->
        val memberRestricted = member?.restricted(json).orEmpty()
        val sessionRestricted = session?.restrictedFields?.toSet().orEmpty()
        MemberDetailUiState(
            member = member,
            canWrite = session?.canWriteMembers == true,
            restrictedFields = memberRestricted + sessionRestricted,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MemberDetailUiState(),
    )

    init {
        viewModelScope.launch {
            memberRepository.refreshMemberDetailIfOnline(memberId)
        }
    }

    fun withdrawResignation() {
        val current = state.value.member ?: return
        viewModelScope.launch {
            memberRepository.withdrawResignationOfflineFirst(current)
        }
    }

    companion object {
        fun factory(
            memberId: String,
            memberRepository: MemberRepository,
            sessionStore: SessionStore,
            json: Json,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MemberDetailViewModel(memberId, memberRepository, sessionStore, json) as T
            }
        }
    }
}
