package org.openverein.app.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import org.openverein.app.OpenVereinApp
import org.openverein.app.ui.members.MemberDetailScreen
import org.openverein.app.ui.members.MemberDetailViewModel
import org.openverein.app.ui.members.MemberEditScreen
import org.openverein.app.ui.members.MemberEditViewModel
import org.openverein.app.ui.members.MemberResignScreen
import org.openverein.app.ui.members.MemberResignViewModel
import org.openverein.app.ui.members.MembersListScreen
import org.openverein.app.ui.members.MembersListViewModel
import org.openverein.app.ui.pairing.PairingScreen
import org.openverein.app.ui.pairing.PairingViewModel
import org.openverein.app.ui.sync.SyncQueueScreen
import org.openverein.app.ui.sync.SyncQueueViewModel

@Composable
fun OpenVereinRoot(
    app: OpenVereinApp,
    incomingPairingUri: String?,
    onPairingUriConsumed: () -> Unit,
) {
    var sessionLoaded by remember { mutableStateOf(false) }
    var hasInitialSession by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val session = app.sessionStore.currentSession()
        hasInitialSession = session != null
        sessionLoaded = true
        if (session != null) {
            app.syncManager.triggerBackgroundSync()
        }
    }

    if (!sessionLoaded) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val startRoute = if (incomingPairingUri != null) {
        Route.Pairing(initialUri = incomingPairingUri)
    } else if (hasInitialSession) {
        Route.MembersList
    } else {
        Route.Pairing()
    }

    OpenVereinNavHost(
        app = app,
        startRoute = startRoute,
        incomingPairingUri = incomingPairingUri,
        onPairingUriConsumed = onPairingUriConsumed,
    )
}

@Composable
private fun OpenVereinNavHost(
    app: OpenVereinApp,
    startRoute: Route,
    incomingPairingUri: String?,
    onPairingUriConsumed: () -> Unit,
) {
    val backStack = rememberNavBackStack(startRoute)
    val session by app.sessionStore.sessionFlow.collectAsStateWithLifecycle(initialValue = null)

    LaunchedEffect(incomingPairingUri) {
        if (incomingPairingUri != null) {
            val current = backStack.lastOrNull()
            if (current !is Route.Pairing || current.initialUri != incomingPairingUri) {
                backStack.add(Route.Pairing(initialUri = incomingPairingUri))
            }
        }
    }

    NavDisplay(
        backStack = backStack,
        onBack = {
            if (backStack.size > 1) {
                backStack.removeAt(backStack.lastIndex)
            }
        },
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        entryProvider = entryProvider {
            entry<Route.Pairing> { key ->
                val vm: PairingViewModel = viewModel(
                    factory = PairingViewModel.factory(app.authRepository, key.initialUri),
                )
                PairingScreen(
                    viewModel = vm,
                    canNavigateBack = session != null && backStack.size > 1,
                    onBack = {
                        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
                    },
                    onInitialUriConsumed = onPairingUriConsumed,
                    onPaired = {
                        backStack.clear()
                        backStack.add(Route.MembersList)
                    },
                )
            }

            entry<Route.MembersList> {
                val vm: MembersListViewModel = viewModel(
                    factory = MembersListViewModel.factory(
                        memberRepository = app.memberRepository,
                        authRepository = app.authRepository,
                        syncManager = app.syncManager,
                        sessionStore = app.sessionStore,
                        json = app.json,
                    ),
                )
                MembersListScreen(
                    viewModel = vm,
                    onOpenMember = { memberId -> backStack.add(Route.MemberDetail(memberId)) },
                    onOpenSyncQueue = { backStack.add(Route.SyncQueue) },
                    onOpenRepairing = { backStack.add(Route.Pairing()) },
                    onSignedOut = {
                        backStack.clear()
                        backStack.add(Route.Pairing())
                    },
                )
            }

            entry<Route.MemberDetail> { key ->
                val vm: MemberDetailViewModel = viewModel(
                    factory = MemberDetailViewModel.factory(
                        memberId = key.memberId,
                        memberRepository = app.memberRepository,
                        sessionStore = app.sessionStore,
                        json = app.json,
                    ),
                )
                MemberDetailScreen(
                    viewModel = vm,
                    onBack = {
                        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
                    },
                    onEdit = { backStack.add(Route.MemberEdit(key.memberId)) },
                    onResign = { backStack.add(Route.MemberResign(key.memberId)) },
                )
            }

            entry<Route.MemberEdit> { key ->
                val vm: MemberEditViewModel = viewModel(
                    factory = MemberEditViewModel.factory(
                        memberId = key.memberId,
                        memberRepository = app.memberRepository,
                        sessionStore = app.sessionStore,
                        json = app.json,
                    ),
                )
                MemberEditScreen(
                    viewModel = vm,
                    onBack = {
                        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
                    },
                )
            }

            entry<Route.MemberResign> { key ->
                val vm: MemberResignViewModel = viewModel(
                    factory = MemberResignViewModel.factory(
                        memberId = key.memberId,
                        memberRepository = app.memberRepository,
                        json = app.json,
                    ),
                )
                MemberResignScreen(
                    viewModel = vm,
                    onBack = {
                        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
                    },
                )
            }

            entry<Route.SyncQueue> {
                val vm: SyncQueueViewModel = viewModel(
                    factory = SyncQueueViewModel.factory(
                        memberRepository = app.memberRepository,
                        syncManager = app.syncManager,
                    ),
                )
                SyncQueueScreen(
                    viewModel = vm,
                    onBack = {
                        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
                    },
                )
            }
        },
    )
}
