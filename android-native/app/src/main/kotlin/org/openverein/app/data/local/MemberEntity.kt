package org.openverein.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.json.Json
import org.openverein.app.data.remote.GroupRefDto
import org.openverein.app.data.remote.MemberDetailDto
import org.openverein.app.data.remote.MemberListItemDto
import org.openverein.app.data.remote.UNSET_FIELD

@Entity(tableName = "members")
data class MemberEntity(
    @PrimaryKey val id: String,
    val personId: String,
    val membershipNumber: String,
    val status: String,
    val kind: String,
    val firstName: String?,
    val lastName: String?,
    val companyName: String?,
    val email: String?,
    val phone: String?,
    val birthDate: String?,
    val gender: String?,
    val street: String?,
    val postalCode: String?,
    val city: String?,
    val country: String,
    val preferredChannel: String,
    val note: String?,
    val applicationDate: String?,
    val joinDate: String?,
    val noticeDate: String?,
    val exitDate: String?,
    val exitReason: String?,
    val groupsJson: String,
    val warningsJson: String,
    val restrictedJson: String,
    val feePlan: String?,
    val paymentMethod: String?,
    val mandate: String?,
    val openCents: Int?,
    val version: String,
    val detailLoaded: Boolean,
    val hasPendingChanges: Boolean,
    val lastSyncedAtEpochMs: Long,
) {
    fun displayName(): String {
        if (kind == "organisation") return companyName?.takeIf { it.isNotBlank() } ?: "Organisation"
        return listOfNotNull(
            lastName?.takeIf { it.isNotBlank() },
            firstName?.takeIf { it.isNotBlank() },
        ).joinToString(", ").ifBlank { "Ohne Namen" }
    }

    fun groups(json: Json): List<GroupRefDto> =
        runCatching { json.decodeFromString<List<GroupRefDto>>(groupsJson) }.getOrDefault(emptyList())

    fun warnings(json: Json): List<String> =
        runCatching { json.decodeFromString<List<String>>(warningsJson) }.getOrDefault(emptyList())

    fun restricted(json: Json): Set<String> =
        runCatching { json.decodeFromString<List<String>>(restrictedJson).toSet() }.getOrDefault(emptySet())

    companion object {
        fun statusLabel(status: String): String = when (status) {
            "applicant" -> "Antrag"
            "future" -> "Künftig"
            "active" -> "Aktiv"
            "resigned" -> "Gekündigt"
            "former" -> "Ehemalig"
            "rejected" -> "Abgelehnt"
            else -> status
        }

        fun fromListItem(
            dto: MemberListItemDto,
            existing: MemberEntity?,
            json: Json,
            syncedAtMs: Long,
        ): MemberEntity {
            fun resolveOptional(incoming: String?, fallback: String?): String? =
                if (incoming == UNSET_FIELD) fallback else incoming

            return MemberEntity(
                id = dto.id,
                personId = dto.personId,
                membershipNumber = dto.membershipNumber,
                status = dto.status,
                kind = dto.kind,
                firstName = dto.firstName,
                lastName = dto.lastName,
                companyName = dto.companyName,
                email = resolveOptional(dto.email, existing?.email),
                phone = resolveOptional(dto.phone, existing?.phone),
                birthDate = resolveOptional(dto.birthDate, existing?.birthDate),
                gender = existing?.gender,
                street = resolveOptional(dto.street, existing?.street),
                postalCode = resolveOptional(dto.postalCode, existing?.postalCode),
                city = dto.city,
                country = resolveOptional(dto.country, existing?.country) ?: "DE",
                preferredChannel = existing?.preferredChannel ?: "email",
                note = existing?.note,
                applicationDate = existing?.applicationDate,
                joinDate = dto.joinDate,
                noticeDate = existing?.noticeDate,
                exitDate = dto.exitDate,
                exitReason = resolveOptional(dto.exitReason, existing?.exitReason),
                groupsJson = json.encodeToString(dto.groups),
                warningsJson = existing?.warningsJson ?: "[]",
                restrictedJson = existing?.restrictedJson ?: "[]",
                feePlan = dto.feePlan,
                paymentMethod = dto.paymentMethod,
                mandate = dto.mandate,
                openCents = dto.openCents,
                version = existing?.version.orEmpty(),
                detailLoaded = existing?.detailLoaded ?: false,
                hasPendingChanges = false,
                lastSyncedAtEpochMs = syncedAtMs,
            )
        }

        fun fromDetail(
            dto: MemberDetailDto,
            existing: MemberEntity?,
            json: Json,
            syncedAtMs: Long,
            hasPendingChanges: Boolean = false,
        ): MemberEntity = MemberEntity(
            id = dto.id,
            personId = dto.personId,
            membershipNumber = dto.membershipNumber,
            status = dto.status,
            kind = dto.kind,
            firstName = dto.firstName,
            lastName = dto.lastName,
            companyName = dto.companyName,
            email = dto.email,
            phone = dto.phone,
            birthDate = dto.birthDate,
            gender = dto.gender,
            street = dto.street,
            postalCode = dto.postalCode,
            city = dto.city,
            country = dto.country,
            preferredChannel = dto.preferredChannel,
            note = dto.note,
            applicationDate = dto.applicationDate,
            joinDate = dto.joinDate,
            noticeDate = dto.noticeDate,
            exitDate = dto.exitDate,
            exitReason = dto.exitReason,
            groupsJson = json.encodeToString(dto.groups),
            warningsJson = json.encodeToString(dto.warnings),
            restrictedJson = json.encodeToString(dto.restricted),
            feePlan = existing?.feePlan,
            paymentMethod = existing?.paymentMethod,
            mandate = existing?.mandate,
            openCents = existing?.openCents,
            version = dto.version,
            detailLoaded = true,
            hasPendingChanges = hasPendingChanges,
            lastSyncedAtEpochMs = syncedAtMs,
        )
    }
}
