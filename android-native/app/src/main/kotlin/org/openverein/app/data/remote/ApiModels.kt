package org.openverein.app.data.remote

import kotlinx.serialization.Serializable

@Serializable
data class ProblemDto(
    val type: String? = null,
    val title: String? = null,
    val status: Int? = null,
    val detail: String? = null,
    val errors: List<FieldErrorDto>? = null,
)

@Serializable
data class FieldErrorDto(
    val field: String? = null,
    val message: String,
)

@Serializable
data class PairingExchangeRequest(
    val code: String,
    val deviceName: String,
)

@Serializable
data class OrganizationSummaryDto(
    val id: String,
    val name: String,
    val isDemo: Boolean = false,
    val brandPrimary: String? = null,
    val brandSecondary: String? = null,
)

@Serializable
data class MeDto(
    val id: String,
    val name: String,
    val email: String,
    val organization: OrganizationSummaryDto,
    val permissions: Map<String, String> = emptyMap(),
    val roles: List<String> = emptyList(),
    val restricted: List<String> = emptyList(),
)

@Serializable
data class PairingExchangeResponse(
    val token: String,
    val tokenId: String,
    val expiresAt: String,
    val me: MeDto,
)

@Serializable
data class GroupRefDto(
    val id: String,
    val name: String,
    val shortCode: String,
    val color: String,
)

const val UNSET_FIELD = "\u0000__UNSET__"

@Serializable
data class MemberListItemDto(
    val id: String,
    val personId: String,
    val membershipNumber: String,
    val status: String,
    val kind: String,
    val firstName: String? = null,
    val lastName: String? = null,
    val companyName: String? = null,
    val email: String? = UNSET_FIELD,
    val phone: String? = UNSET_FIELD,
    val birthDate: String? = UNSET_FIELD,
    val street: String? = UNSET_FIELD,
    val postalCode: String? = UNSET_FIELD,
    val city: String? = null,
    val country: String? = UNSET_FIELD,
    val joinDate: String? = null,
    val exitDate: String? = null,
    val exitReason: String? = UNSET_FIELD,
    val groups: List<GroupRefDto> = emptyList(),
    val feePlan: String? = null,
    val paymentMethod: String? = null,
    val mandate: String? = null,
    val openCents: Int? = null,
)

@Serializable
data class MemberListResponse(
    val items: List<MemberListItemDto>,
    val total: Int,
    val nextCursor: String? = null,
)

@Serializable
data class MemberDetailDto(
    val id: String,
    val personId: String,
    val membershipNumber: String,
    val status: String,
    val kind: String,
    val firstName: String? = null,
    val lastName: String? = null,
    val companyName: String? = null,
    val email: String? = null,
    val phone: String? = null,
    val birthDate: String? = null,
    val gender: String? = null,
    val street: String? = null,
    val postalCode: String? = null,
    val city: String? = null,
    val country: String = "DE",
    val preferredChannel: String = "email",
    val note: String? = null,
    val applicationDate: String? = null,
    val joinDate: String? = null,
    val noticeDate: String? = null,
    val exitDate: String? = null,
    val exitReason: String? = null,
    val groups: List<GroupRefDto> = emptyList(),
    val warnings: List<String> = emptyList(),
    val restricted: List<String> = emptyList(),
    val version: String = "",
)

@Serializable
data class ExitRulesDto(
    val noticeWeeks: Int,
    val exitAt: String,
    val fiscalStartMonth: Int = 1,
    val exitReasons: List<String> = emptyList(),
)

@Serializable
data class TerminationPreviewDto(
    val statutoryDate: String,
    val goodwillDate: String? = null,
    val rule: String,
    val reasons: List<String> = emptyList(),
    val exitDate: String,
    val feeCount: Int = 0,
    val portal: Boolean = false,
)

@Serializable
data class ResignRequest(
    val noticeDate: String,
    val exitDate: String,
    val exitReason: String? = null,
)
