package org.openverein.app.ui.members

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import org.openverein.app.core.ExitDateCalculator
import org.openverein.app.data.local.ClubExitRulesEntity
import org.openverein.app.data.local.MemberEntity
import org.openverein.app.data.repository.MemberRepository
import java.time.LocalDate

data class MemberResignUiState(
    val loaded: Boolean = false,
    val member: MemberEntity? = null,
    val noticeDate: String = LocalDate.now().toString(),
    val exitDate: String = LocalDate.now().toString(),
    val exitReason: String = "",
    val statutoryDate: String? = null,
    val goodwillDate: String? = null,
    val ruleDescription: String? = null,
    val presetReasons: List<String> = emptyList(),
    val error: String? = null,
    val saving: Boolean = false,
    val saved: Boolean = false,
)

class MemberResignViewModel(
    private val memberId: String,
    private val memberRepository: MemberRepository,
    private val json: Json,
) : ViewModel() {

    private val _state = MutableStateFlow(MemberResignUiState())
    val state: StateFlow<MemberResignUiState> = _state.asStateFlow()

    private var cachedRules: ClubExitRulesEntity? = null

    init {
        viewModelScope.launch {
            val member = memberRepository.getMember(memberId)
            val rules = memberRepository.observeExitRules().first()
            cachedRules = rules
            val today = LocalDate.now().toString()
            val statutory = computeOfflineStatutory(today, rules)
            val goodwill = computeOfflineGoodwill(today, rules)
            val ruleText = rules?.let { ExitDateCalculator.describeRule(it.noticeWeeks, it.exitAt) }
            val reasons = rules?.exitReasons(json).orEmpty()

            _state.value = MemberResignUiState(
                loaded = true,
                member = member,
                noticeDate = today,
                exitDate = statutory,
                statutoryDate = statutory,
                goodwillDate = goodwill,
                ruleDescription = ruleText,
                presetReasons = reasons,
                error = if (member == null) "Mitglied nicht gefunden." else null,
            )

            // Best-effort online preview (adds server-computed dates & reasons if reachable).
            if (member != null) {
                loadOnlinePreview(today)
            }
        }
    }

    fun onNoticeDateChanged(value: String) {
        _state.update { it.copy(noticeDate = value, error = null) }
        if (ExitDateCalculator.isValidIsoDate(value)) {
            val statutory = computeOfflineStatutory(value, cachedRules)
            val goodwill = computeOfflineGoodwill(value, cachedRules)
            _state.update {
                it.copy(
                    statutoryDate = statutory,
                    goodwillDate = goodwill,
                    exitDate = statutory,
                )
            }
            viewModelScope.launch { loadOnlinePreview(value) }
        }
    }

    fun onExitDateChanged(value: String) {
        _state.update { it.copy(exitDate = value, error = null) }
    }

    fun onExitReasonChanged(value: String) {
        _state.update { it.copy(exitReason = value.take(200), error = null) }
    }

    fun submit() {
        val current = _state.value
        val member = current.member ?: return
        if (current.saving) return

        val notice = current.noticeDate.trim()
        val exit = current.exitDate.trim()
        if (!ExitDateCalculator.isValidIsoDate(notice)) {
            _state.update { it.copy(error = "Eingangsdatum bitte im Format JJJJ-MM-TT angeben.") }
            return
        }
        if (!ExitDateCalculator.isValidIsoDate(exit)) {
            _state.update { it.copy(error = "Austrittsdatum bitte im Format JJJJ-MM-TT angeben.") }
            return
        }
        if (!member.joinDate.isNullOrBlank() && exit < member.joinDate) {
            _state.update { it.copy(error = "Das Austrittsdatum liegt vor dem Eintritt (${ExitDateCalculator.formatGerman(member.joinDate)}).") }
            return
        }

        viewModelScope.launch {
            _state.update { it.copy(saving = true) }
            try {
                memberRepository.resignMemberOfflineFirst(
                    member = member,
                    noticeDate = notice,
                    exitDate = exit,
                    exitReason = current.exitReason,
                )
                _state.update { it.copy(saving = false, saved = true) }
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, error = e.localizedMessage ?: "Kündigung konnte nicht gespeichert werden.") }
            }
        }
    }

    private suspend fun loadOnlinePreview(noticeDate: String) {
        val preview = memberRepository.fetchTerminationPreviewOnline(memberId, noticeDate) ?: return
        _state.update { current ->
            if (current.noticeDate != noticeDate) return@update current
            current.copy(
                statutoryDate = preview.statutoryDate,
                goodwillDate = preview.goodwillDate,
                ruleDescription = preview.rule,
                presetReasons = preview.reasons.ifEmpty { current.presetReasons },
                exitDate = preview.statutoryDate,
            )
        }
    }

    private fun computeOfflineStatutory(noticeDate: String, rules: ClubExitRulesEntity?): String {
        if (rules == null) return noticeDate
        return ExitDateCalculator.proposeExitDate(
            noticeDateIso = noticeDate,
            noticeWeeks = rules.noticeWeeks,
            exitAt = rules.exitAt,
            fiscalStartMonth = rules.fiscalStartMonth,
        )
    }

    private fun computeOfflineGoodwill(noticeDate: String, rules: ClubExitRulesEntity?): String? {
        if (rules == null) return null
        return ExitDateCalculator.goodwillExitDate(
            noticeDateIso = noticeDate,
            noticeWeeks = rules.noticeWeeks,
            exitAt = rules.exitAt,
            fiscalStartMonth = rules.fiscalStartMonth,
        )
    }

    companion object {
        fun factory(
            memberId: String,
            memberRepository: MemberRepository,
            json: Json,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MemberResignViewModel(memberId, memberRepository, json) as T
            }
        }
    }
}
