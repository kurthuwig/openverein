package org.openverein.app.ui.members

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import org.openverein.app.core.ExitDateCalculator
import org.openverein.app.core.SessionStore
import org.openverein.app.data.local.MemberEntity
import org.openverein.app.data.repository.MemberRepository

data class MemberEditUiState(
    val loaded: Boolean = false,
    val original: MemberEntity? = null,
    val restrictedFields: Set<String> = emptySet(),
    val firstName: String = "",
    val lastName: String = "",
    val companyName: String = "",
    val birthDate: String = "",
    val email: String = "",
    val phone: String = "",
    val street: String = "",
    val postalCode: String = "",
    val city: String = "",
    val country: String = "DE",
    val preferredChannel: String = "email",
    val note: String = "",
    val error: String? = null,
    val saving: Boolean = false,
    val saved: Boolean = false,
)

class MemberEditViewModel(
    private val memberId: String,
    private val memberRepository: MemberRepository,
    private val sessionStore: SessionStore,
    private val json: Json,
) : ViewModel() {

    private val _state = MutableStateFlow(MemberEditUiState())
    val state: StateFlow<MemberEditUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val member = memberRepository.getMember(memberId)
            val session = sessionStore.currentSession()
            if (member != null) {
                val restricted = member.restricted(json) + session?.restrictedFields?.toSet().orEmpty()
                _state.value = MemberEditUiState(
                    loaded = true,
                    original = member,
                    restrictedFields = restricted,
                    firstName = member.firstName.orEmpty(),
                    lastName = member.lastName.orEmpty(),
                    companyName = member.companyName.orEmpty(),
                    birthDate = member.birthDate.orEmpty(),
                    email = member.email.orEmpty(),
                    phone = member.phone.orEmpty(),
                    street = member.street.orEmpty(),
                    postalCode = member.postalCode.orEmpty(),
                    city = member.city.orEmpty(),
                    country = member.country.ifBlank { "DE" },
                    preferredChannel = member.preferredChannel.ifBlank { "email" },
                    note = member.note.orEmpty(),
                )
            } else {
                _state.update { it.copy(loaded = true, error = "Mitglied nicht gefunden.") }
            }
        }
    }

    fun updateField(transform: (MemberEditUiState) -> MemberEditUiState) {
        _state.update { transform(it).copy(error = null) }
    }

    fun save() {
        val current = _state.value
        val orig = current.original ?: return
        if (current.saving) return

        val isOrg = orig.kind == "organisation"
        if (isOrg && current.companyName.trim().isEmpty()) {
            _state.update { it.copy(error = "Bitte einen Organisationsnamen angeben.") }
            return
        }
        if (!isOrg && current.lastName.trim().isEmpty()) {
            _state.update { it.copy(error = "Bitte einen Nachnamen angeben.") }
            return
        }
        val country = current.country.trim().uppercase().ifBlank { "DE" }
        if (country.length != 2) {
            _state.update { it.copy(error = "Land bitte als 2-stelliges Kürzel angeben (z. B. DE).") }
            return
        }
        val postal = current.postalCode.trim()
        if (postal.isNotEmpty()) {
            val postalInvalid = when (country) {
                "DE" -> !Regex("^\\d{5}$").matches(postal)
                "AT", "CH" -> !Regex("^\\d{4}$").matches(postal)
                else -> false
            }
            if (postalInvalid) {
                _state.update {
                    it.copy(
                        error = if (country == "DE") "Die PLZ hat in Deutschland 5 Ziffern." else "Die PLZ hat in Österreich und der Schweiz 4 Ziffern.",
                    )
                }
                return
            }
        }
        val birth = current.birthDate.trim()
        if ("birth_date" !in current.restrictedFields && birth.isNotEmpty() && !ExitDateCalculator.isValidIsoDate(birth)) {
            _state.update { it.copy(error = "Geburtsdatum bitte im Format JJJJ-MM-TT angeben.") }
            return
        }

        val changed = linkedMapOf<String, JsonElement>()
        fun diffNullable(apiKey: String, newRaw: String, oldVal: String?, restrictedKey: String? = null) {
            if (restrictedKey != null && restrictedKey in current.restrictedFields) return
            val normalizedNew = newRaw.trim().ifEmpty { null }
            val normalizedOld = oldVal?.trim()?.ifEmpty { null }
            if (normalizedNew != normalizedOld) {
                changed[apiKey] = normalizedNew?.let { JsonPrimitive(it) } ?: JsonNull
            }
        }

        if (isOrg) {
            diffNullable("companyName", current.companyName, orig.companyName)
        } else {
            diffNullable("firstName", current.firstName, orig.firstName)
            diffNullable("lastName", current.lastName, orig.lastName)
        }
        diffNullable("birthDate", birth, orig.birthDate, restrictedKey = "birth_date")
        diffNullable("email", current.email, orig.email, restrictedKey = "email")
        diffNullable("phone", current.phone, orig.phone, restrictedKey = "phone")
        diffNullable("street", current.street, orig.street)
        diffNullable("postalCode", postal, orig.postalCode)
        diffNullable("city", current.city, orig.city)
        if (country != orig.country) {
            changed["country"] = JsonPrimitive(country)
        }
        if (current.preferredChannel != orig.preferredChannel) {
            changed["preferredChannel"] = JsonPrimitive(current.preferredChannel)
        }
        diffNullable("note", current.note, orig.note, restrictedKey = "note")

        if (changed.isEmpty()) {
            _state.update { it.copy(saved = true) }
            return
        }

        val updatedEntity = orig.copy(
            firstName = if (isOrg) orig.firstName else current.firstName.trim().ifEmpty { null },
            lastName = if (isOrg) orig.lastName else current.lastName.trim().ifEmpty { null },
            companyName = if (isOrg) current.companyName.trim().ifEmpty { null } else orig.companyName,
            birthDate = if ("birth_date" in current.restrictedFields) orig.birthDate else birth.ifEmpty { null },
            email = if ("email" in current.restrictedFields) orig.email else current.email.trim().ifEmpty { null },
            phone = if ("phone" in current.restrictedFields) orig.phone else current.phone.trim().ifEmpty { null },
            street = current.street.trim().ifEmpty { null },
            postalCode = postal.ifEmpty { null },
            city = current.city.trim().ifEmpty { null },
            country = country,
            preferredChannel = current.preferredChannel,
            note = if ("note" in current.restrictedFields) orig.note else current.note.trim().ifEmpty { null },
        )

        viewModelScope.launch {
            _state.update { it.copy(saving = true) }
            try {
                memberRepository.saveMemberEditsOfflineFirst(updatedEntity, changed)
                _state.update { it.copy(saving = false, saved = true) }
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, error = e.localizedMessage ?: "Speichern fehlgeschlagen.") }
            }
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
                return MemberEditViewModel(memberId, memberRepository, sessionStore, json) as T
            }
        }
    }
}
