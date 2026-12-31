package org.openverein.app.ui.members

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.openverein.app.core.ExitDateCalculator

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemberDetailScreen(
    viewModel: MemberDetailViewModel,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onResign: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val member = state.member
    val context = LocalContext.current
    var confirmWithdraw by remember { mutableStateOf(false) }

    if (confirmWithdraw && member != null) {
        AlertDialog(
            onDismissRequest = { confirmWithdraw = false },
            title = { Text("Kündigung zurücknehmen?") },
            text = {
                Text("Die Kündigung von ${member.displayName()} wird zurückgenommen. Auch offline wird die Änderung vorgemerkt und später synchronisiert.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmWithdraw = false
                        viewModel.withdrawResignation()
                    },
                ) {
                    Text("Zurücknehmen")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmWithdraw = false }) {
                    Text("Abbrechen")
                }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(member?.displayName() ?: "Mitglied") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück")
                    }
                },
                actions = {
                    if (member != null && state.canWrite) {
                        IconButton(onClick = onEdit) {
                            Icon(Icons.Default.Edit, contentDescription = "Bearbeiten")
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        if (member == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                Text("Mitglied nicht gefunden.")
            }
            return@Scaffold
        }

        val groups = remember(member.groupsJson) { member.groups(viewModel.json) }
        val warnings = remember(member.warningsJson) { member.warnings(viewModel.json) }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Mitgliedsnummer ${member.membershipNumber}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                StatusPill(status = member.status, hasPendingChanges = member.hasPendingChanges)
            }

            if (member.hasPendingChanges) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Ausstehende lokale Änderung – wird automatisch synchronisiert, sobald Verbindung besteht.",
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            if (warnings.isNotEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Hinweise", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        warnings.forEach { w ->
                            Text("• $w", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            DetailSection(title = "Stammdaten") {
                if (member.kind == "organisation") {
                    DetailRow("Organisation", member.companyName)
                } else {
                    DetailRow("Vorname", member.firstName)
                    DetailRow("Nachname", member.lastName)
                }
                if ("birth_date" !in state.restrictedFields) {
                    DetailRow("Geburtsdatum", ExitDateCalculator.formatGerman(member.birthDate))
                }
                DetailRow(
                    "Kontaktweg",
                    when (member.preferredChannel) {
                        "email" -> "E-Mail"
                        "letter" -> "Brief"
                        "none" -> "Keiner"
                        else -> member.preferredChannel
                    },
                )
            }

            DetailSection(title = "Kontakt & Adresse") {
                if ("email" !in state.restrictedFields && !member.email.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${member.email}")))
                                }
                            }
                            .padding(vertical = 4.dp),
                    ) {
                        Icon(Icons.Default.Email, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(member.email, color = MaterialTheme.colorScheme.primary)
                    }
                }
                if ("phone" !in state.restrictedFields && !member.phone.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${member.phone}")))
                                }
                            }
                            .padding(vertical = 4.dp),
                    ) {
                        Icon(Icons.Default.Phone, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(member.phone, color = MaterialTheme.colorScheme.primary)
                    }
                }
                val address = listOfNotNull(
                    member.street?.takeIf { it.isNotBlank() },
                    listOfNotNull(
                        member.postalCode?.takeIf { it.isNotBlank() },
                        member.city?.takeIf { it.isNotBlank() },
                    ).joinToString(" ").takeIf { it.isNotBlank() },
                    member.country.takeIf { it.isNotBlank() && it != "DE" },
                ).joinToString("\n")
                DetailRow("Anschrift", address.ifBlank { null })
            }

            DetailSection(title = "Mitgliedschaft") {
                DetailRow("Eintritt", ExitDateCalculator.formatGerman(member.joinDate))
                DetailRow("Kündigungseingang", ExitDateCalculator.formatGerman(member.noticeDate))
                DetailRow("Austritt", ExitDateCalculator.formatGerman(member.exitDate))
                DetailRow("Austrittsgrund", member.exitReason)
                DetailRow("Gruppen", groups.joinToString(", ") { it.name }.ifBlank { null })
                DetailRow("Beitrag", member.feePlan)
            }

            if ("note" !in state.restrictedFields && !member.note.isNullOrBlank()) {
                DetailSection(title = "Notiz") {
                    Text(member.note, style = MaterialTheme.typography.bodyMedium)
                }
            }

            if (state.canWrite) {
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onEdit,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Mitgliedsdaten bearbeiten")
                }

                if (member.status == "active" || member.status == "future") {
                    OutlinedButton(
                        onClick = onResign,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.PersonRemove, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Kündigung erfassen")
                    }
                } else if (member.status == "resigned") {
                    OutlinedButton(
                        onClick = { confirmWithdraw = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Kündigung zurücknehmen")
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            content()
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
