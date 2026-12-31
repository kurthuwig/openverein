package org.openverein.app.ui.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
sealed interface Route : NavKey {
    @Serializable
    data class Pairing(val initialUri: String? = null) : Route

    @Serializable
    data object MembersList : Route

    @Serializable
    data class MemberDetail(val memberId: String) : Route

    @Serializable
    data class MemberEdit(val memberId: String) : Route

    @Serializable
    data class MemberResign(val memberId: String) : Route

    @Serializable
    data object SyncQueue : Route
}
