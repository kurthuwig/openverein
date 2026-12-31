package org.openverein.app.ui.sync

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.openverein.app.data.local.PendingOperationEntity
import org.openverein.app.data.repository.MemberRepository
import org.openverein.app.data.sync.SyncManager
import org.openverein.app.data.sync.SyncUiStatus

data class SyncQueueUiState(
    val operations: List<PendingOperationEntity> = emptyList(),
    val status: SyncUiStatus = SyncUiStatus(),
)

class SyncQueueViewModel(
    private val memberRepository: MemberRepository,
    private val syncManager: SyncManager,
) : ViewModel() {

    val state: StateFlow<SyncQueueUiState> = combine(
        memberRepository.observePendingOperations(),
        syncManager.status,
    ) { ops, status ->
        SyncQueueUiState(operations = ops, status = status)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SyncQueueUiState(),
    )

    fun syncAllNow() {
        viewModelScope.launch {
            syncManager.syncNow()
        }
    }

    fun retryOperation(opId: Long) {
        viewModelScope.launch {
            memberRepository.retryOperation(opId)
        }
    }

    fun discardOperation(opId: Long) {
        viewModelScope.launch {
            memberRepository.discardOperation(opId)
        }
    }

    companion object {
        fun factory(
            memberRepository: MemberRepository,
            syncManager: SyncManager,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return SyncQueueViewModel(memberRepository, syncManager) as T
            }
        }
    }
}
