package org.openverein.app.ui.members

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemberEditScreen(
    viewModel: MemberEditViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(state.saved) {
        if (state.saved) onBack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Mitglied bearbeiten") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück")
                    }
                },
            )
        },
    ) { innerPadding ->
        if (!state.loaded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        val orig = state.original
        if (orig == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                Text(state.error ?: "Mitglied nicht gefunden.")
            }
            return@Scaffold
        }

        val isOrg = orig.kind == "organisation"

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.error != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = state.error.orEmpty(),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            if (isOrg) {
                OutlinedTextField(
                    value = state.companyName,
                    onValueChange = { v -> viewModel.updateField { it.copy(companyName = v) } },
                    label = { Text("Organisation *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                OutlinedTextField(
                    value = state.firstName,
                    onValueChange = { v -> viewModel.updateField { it.copy(firstName = v) } },
                    label = { Text("Vorname") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = state.lastName,
                    onValueChange = { v -> viewModel.updateField { it.copy(lastName = v) } },
                    label = { Text("Nachname *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if ("birth_date" !in state.restrictedFields) {
                OutlinedTextField(
                    value = state.birthDate,
                    onValueChange = { v -> viewModel.updateField { it.copy(birthDate = v) } },
                    label = { Text("Geburtsdatum (JJJJ-MM-TT)") },
                    placeholder = { Text("1985-06-15") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if ("email" !in state.restrictedFields) {
                OutlinedTextField(
                    value = state.email,
                    onValueChange = { v -> viewModel.updateField { it.copy(email = v) } },
                    label = { Text("E-Mail") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if ("phone" !in state.restrictedFields) {
                OutlinedTextField(
                    value = state.phone,
                    onValueChange = { v -> viewModel.updateField { it.copy(phone = v) } },
                    label = { Text("Telefon") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            OutlinedTextField(
                value = state.street,
                onValueChange = { v -> viewModel.updateField { it.copy(street = v) } },
                label = { Text("Straße und Hausnummer") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = state.postalCode,
                    onValueChange = { v -> viewModel.updateField { it.copy(postalCode = v) } },
                    label = { Text("PLZ") },
                    singleLine = true,
                    modifier = Modifier.weight(0.4f),
                )
                OutlinedTextField(
                    value = state.city,
                    onValueChange = { v -> viewModel.updateField { it.copy(city = v) } },
                    label = { Text("Ort") },
                    singleLine = true,
                    modifier = Modifier.weight(0.6f),
                )
            }

            OutlinedTextField(
                value = state.country,
                onValueChange = { v -> viewModel.updateField { it.copy(country = v.take(2)) } },
                label = { Text("Land (ISO-Code)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Bevorzugter Kontaktweg", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("email" to "E-Mail", "letter" to "Brief", "none" to "Keiner").forEach { (key, label) ->
                        FilterChip(
                            selected = state.preferredChannel == key,
                            onClick = { viewModel.updateField { it.copy(preferredChannel = key) } },
                            label = { Text(label) },
                        )
                    }
                }
            }

            if ("note" !in state.restrictedFields) {
                OutlinedTextField(
                    value = state.note,
                    onValueChange = { v -> viewModel.updateField { it.copy(note = v) } },
                    label = { Text("Notiz") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = viewModel::save,
                enabled = !state.saving,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                Text(if (state.saving) "Speichere…" else "Änderungen speichern")
            }
            Text(
                text = "Änderungen werden sofort lokal gespeichert und automatisch synchronisiert (bei Konflikten gewinnt die letzte Änderung).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
