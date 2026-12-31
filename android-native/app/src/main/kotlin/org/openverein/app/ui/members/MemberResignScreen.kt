package org.openverein.app.ui.members

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.openverein.app.core.ExitDateCalculator

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MemberResignScreen(
    viewModel: MemberResignViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(state.saved) {
        if (state.saved) onBack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Kündigung erfassen") },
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

        val member = state.member
        if (member == null) {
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

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = member.displayName(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            state.ruleDescription?.let { rule ->
                Text(
                    text = "Kündigungsregel des Vereins: $rule",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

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

            OutlinedTextField(
                value = state.noticeDate,
                onValueChange = viewModel::onNoticeDateChanged,
                label = { Text("Eingang der Kündigung (JJJJ-MM-TT) *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = state.exitDate,
                onValueChange = viewModel::onExitDateChanged,
                label = { Text("Austrittsdatum (JJJJ-MM-TT) *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            if (state.statutoryDate != null || state.goodwillDate != null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.statutoryDate?.let { statutory ->
                        FilterChip(
                            selected = state.exitDate == statutory,
                            onClick = { viewModel.onExitDateChanged(statutory) },
                            label = { Text("Satzung: ${ExitDateCalculator.formatGerman(statutory)}") },
                        )
                    }
                    state.goodwillDate?.let { goodwill ->
                        FilterChip(
                            selected = state.exitDate == goodwill,
                            onClick = { viewModel.onExitDateChanged(goodwill) },
                            label = { Text("Kulanz: ${ExitDateCalculator.formatGerman(goodwill)}") },
                        )
                    }
                }
            }

            if (state.statutoryDate != null && ExitDateCalculator.isValidIsoDate(state.exitDate) && state.exitDate < state.statutoryDate!!) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Hinweis: Das gewählte Austrittsdatum liegt vor dem frühesten Termin laut Satzung (${ExitDateCalculator.formatGerman(state.statutoryDate)}).",
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            if (state.presetReasons.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Häufige Gründe", style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        state.presetReasons.forEach { reason ->
                            FilterChip(
                                selected = state.exitReason == reason,
                                onClick = { viewModel.onExitReasonChanged(reason) },
                                label = { Text(reason) },
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = state.exitReason,
                onValueChange = viewModel::onExitReasonChanged,
                label = { Text("Austrittsgrund (optional)") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )

            Text(
                text = "Alle laufenden Gruppen- und Beitragszuordnungen werden vom Server automatisch zum Austrittsdatum beendet. Funktioniert auch offline.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = viewModel::submit,
                enabled = !state.saving,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                Text(if (state.saving) "Speichere…" else "Kündigung speichern")
            }
        }
    }
}
