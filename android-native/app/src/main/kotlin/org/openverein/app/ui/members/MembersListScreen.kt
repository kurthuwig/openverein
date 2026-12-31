package org.openverein.app.ui.members

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.serialization.json.Json
import org.openverein.app.data.local.MemberEntity
import org.openverein.app.data.sync.SyncUiStatus
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MembersListScreen(
    viewModel: MembersListViewModel,
    onOpenMember: (String) -> Unit,
    onOpenSyncQueue: () -> Unit,
    onOpenRepairing: () -> Unit,
    onSignedOut: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var menuOpen by remember { mutableStateOf(false) }
    var confirmLogout by remember { mutableStateOf(false) }

    if (confirmLogout) {
        val pending = state.syncStatus.pendingCount
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("Gerät trennen?") },
            text = {
                Text(
                    if (pending > 0) {
                        "Es gibt noch $pending nicht synchronisierte Änderung(en). Wenn Du Dich jetzt abmeldest, gehen diese lokalen Änderungen verloren."
                    } else {
                        "Die Offline-Daten auf diesem Gerät werden gelöscht und das Geräte-Token wird widerrufen."
                    },
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmLogout = false
                        viewModel.signOut(onSignedOut)
                    },
                ) {
                    Text("Abmelden")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmLogout = false }) {
                    Text("Abbrechen")
                }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = state.session?.organizationName?.ifBlank { "Mitglieder" } ?: "Mitglieder",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        state.session?.userName?.takeIf { it.isNotBlank() }?.let { name ->
                            Text(
                                text = name,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::refreshNow, enabled = !state.syncStatus.isSyncing) {
                        if (state.syncStatus.isSyncing) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Sync, contentDescription = "Synchronisieren")
                        }
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Menü")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = {
                                    val suffix = if (state.syncStatus.pendingCount > 0) " (${state.syncStatus.pendingCount})" else ""
                                    Text("Synchronisations-Warteschlange$suffix")
                                },
                                onClick = {
                                    menuOpen = false
                                    onOpenSyncQueue()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Neu koppeln / Verein wechseln") },
                                onClick = {
                                    menuOpen = false
                                    onOpenRepairing()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Abmelden") },
                                onClick = {
                                    menuOpen = false
                                    confirmLogout = true
                                },
                            )
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            SyncStatusBanner(
                status = state.syncStatus,
                onOpenSyncQueue = onOpenSyncQueue,
                onOpenRepairing = onOpenRepairing,
            )

            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::onSearchQueryChanged,
                placeholder = { Text("Name, Nummer, Ort oder E-Mail suchen…") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onSearchQueryChanged("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Suche leeren")
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MemberFilter.entries.forEach { chip ->
                    if (chip == MemberFilter.PENDING && state.syncStatus.pendingCount == 0) return@forEach
                    FilterChip(
                        selected = state.filter == chip,
                        onClick = { viewModel.onFilterChanged(chip) },
                        label = {
                            Text(
                                if (chip == MemberFilter.PENDING) {
                                    "${chip.label} (${state.syncStatus.pendingCount})"
                                } else {
                                    chip.label
                                },
                            )
                        },
                    )
                }
            }

            PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = viewModel::refreshNow,
                modifier = Modifier.fillMaxSize(),
            ) {
                if (state.members.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val emptyText = when {
                            state.syncStatus.isSyncing && state.totalCount == 0 ->
                                "Mitglieder werden geladen…"
                            state.totalCount == 0 && !state.syncStatus.isOnline ->
                                "Noch keine Offline-Daten vorhanden. Verbinde Dich einmal mit dem Internet, um die Mitgliederliste herunterzuladen."
                            state.searchQuery.isNotBlank() ->
                                "Kein Mitglied passt zu „${state.searchQuery}“."
                            else ->
                                "Keine Mitglieder in dieser Ansicht."
                        }
                        Text(
                            text = emptyText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        item(key = "count") {
                            Text(
                                text = "${state.members.size} von ${state.totalCount} Mitgliedern",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 4.dp),
                            )
                        }
                        items(state.members, key = { it.id }) { member ->
                            MemberListCard(
                                member = member,
                                json = viewModel.json,
                                onClick = { onOpenMember(member.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncStatusBanner(
    status: SyncUiStatus,
    onOpenSyncQueue: () -> Unit,
    onOpenRepairing: () -> Unit,
) {
    if (status.authExpired) {
        Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenRepairing),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Icon(
                    Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Anmeldung abgelaufen oder widerrufen. Tippen zum Neukoppeln.",
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        return
    }

    val containerColor = when {
        status.failedCount > 0 -> MaterialTheme.colorScheme.errorContainer
        !status.isOnline || status.pendingCount > 0 -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val contentColor = when {
        status.failedCount > 0 -> MaterialTheme.colorScheme.onErrorContainer
        !status.isOnline || status.pendingCount > 0 -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val icon = when {
        status.failedCount > 0 -> Icons.Default.Warning
        !status.isOnline -> Icons.Default.CloudOff
        status.pendingCount > 0 -> Icons.Default.CloudUpload
        else -> Icons.Default.CloudDone
    }
    val text = when {
        status.failedCount > 0 ->
            "${status.failedCount} Änderung(en) konnten nicht gespeichert werden – tippen zum Prüfen"
        status.isSyncing ->
            if (status.pendingCount > 0) "Synchronisiere ${status.pendingCount} Änderung(en)…" else "Synchronisiere im Hintergrund…"
        !status.isOnline && status.pendingCount > 0 ->
            "Offline · ${status.pendingCount} Änderung(en) warten auf Verbindung"
        !status.isOnline ->
            "Offline-Modus · Gespeicherte Daten verfügbar"
        status.pendingCount > 0 ->
            "${status.pendingCount} Änderung(en) in der Warteschlange"
        status.lastSyncedAtEpochMs != null -> {
            val formatted = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                .format(Date(status.lastSyncedAtEpochMs))
            "Synchronisiert: $formatted"
        }
        else -> "Bereit"
    }

    Surface(
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = status.pendingCount > 0 || status.failedCount > 0, onClick = onOpenSyncQueue),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = text,
                color = contentColor,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MemberListCard(
    member: MemberEntity,
    json: Json,
    onClick: () -> Unit,
) {
    val groups = remember(member.groupsJson) { member.groups(json) }

    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = member.displayName(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = buildString {
                            append("Nr. ${member.membershipNumber}")
                            if (!member.city.isNullOrBlank()) append(" · ${member.city}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                StatusPill(status = member.status, hasPendingChanges = member.hasPendingChanges)
            }

            val contact = listOfNotNull(
                member.email?.takeIf { it.isNotBlank() },
                member.phone?.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            if (contact.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = contact,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (groups.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = groups.joinToString(", ") { it.name },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun StatusPill(
    status: String,
    hasPendingChanges: Boolean,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (hasPendingChanges) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(
                    text = "Lokal",
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        val (bg, fg) = when (status) {
            "active" -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
            "resigned" -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
            "former", "rejected" -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
            else -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        }
        Surface(color = bg, shape = RoundedCornerShape(12.dp)) {
            Text(
                text = MemberEntity.statusLabel(status),
                color = fg,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}
