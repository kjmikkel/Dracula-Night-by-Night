package com.jensen.draculanightbynight.welcome

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jensen.draculanightbynight.content.Dates
import com.jensen.draculanightbynight.domain.ReadingMode
import com.jensen.draculanightbynight.domain.modeDescription
import com.jensen.draculanightbynight.domain.modeTitle
import com.jensen.draculanightbynight.notify.rememberNotificationPermissionRequest
import com.jensen.draculanightbynight.user.Backups
import java.time.LocalDate

private enum class Choice { CALENDAR, TEMPO, FREE }

/** First launch: the idea, the mode, notifications — then Begin. */
@Composable
fun WelcomeScreen(viewModel: WelcomeViewModel, onBegun: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val welcome = state
    if (welcome == null) {
        Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        return
    }
    var choice by rememberSaveable { mutableStateOf(Choice.TEMPO) }
    var tomorrow by rememberSaveable { mutableStateOf(false) }
    var notify by rememberSaveable { mutableStateOf(true) }

    fun mode(of: Choice = choice): ReadingMode = when (of) {
        Choice.CALENDAR -> ReadingMode.Calendar(welcome.seasonYear)
        Choice.TEMPO -> ReadingMode.SameTempo(if (tomorrow && welcome.firstEntryClose) welcome.today.plusDays(1) else welcome.today)
        Choice.FREE -> ReadingMode.Free
    }
    // A refused permission means no notifications; Settings can turn them on later.
    val askPermission = rememberNotificationPermissionRequest { granted -> viewModel.begin(mode(), granted, onBegun) }

    // A loaded reading keeps its own wish for notifications, as in Settings: a refusal shows there as blocked.
    val askAfterLoading = rememberNotificationPermissionRequest {
        viewModel.recheckNotifications()
        onBegun()
    }
    val loadFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.load(it) { notify -> if (notify) askAfterLoading() else onBegun() } }
    }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) { viewModel.messages.collect { snackbar.showSnackbar(it) } }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Dracula Night by Night", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
            welcome.lostSave?.let { note ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Your saved reading couldn't be read", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                        Text(note, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Text(
                "Dracula is told in diaries, letters, telegrams and newspaper cuttings, each of them dated. " +
                    "This app gives them to you as they happen, night by night.",
                style = MaterialTheme.typography.bodyLarge,
            )
            Text("How would you like to read?", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            // One group, so TalkBack says "1 of 3". The start-day chips are a group of their own inside it.
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                ModeCard(choice == Choice.TEMPO, mode(Choice.TEMPO), welcome.today) { choice = Choice.TEMPO }
                if (choice == Choice.TEMPO && welcome.firstEntryClose && welcome.firstEntryTime != null) {
                    Column(Modifier.padding(start = 16.dp)) {
                        Text(
                            "${welcome.firstEntryAuthor}'s first entry comes at ${welcome.firstEntryTime.format(Dates.TIME)}. " +
                                "Start tomorrow to read it as it happens.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = !tomorrow, onClick = { tomorrow = false }, label = { Text("Start today") })
                            FilterChip(selected = tomorrow, onClick = { tomorrow = true }, label = { Text("Start tomorrow") })
                        }
                    }
                }
                ModeCard(choice == Choice.CALENDAR, mode(Choice.CALENDAR), welcome.today, extra = calendarBacklog(welcome)) { choice = Choice.CALENDAR }
                ModeCard(choice == Choice.FREE, mode(Choice.FREE), welcome.today) { choice = Choice.FREE }
            }

            // The whole row is the switch, so it is one target for touch and for TalkBack.
            Row(Modifier.toggleable(value = notify, role = Role.Switch) { notify = it }, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Notify me when entries arrive", style = MaterialTheme.typography.bodyLarge)
                    Text("Silent; you can change this in Settings.", style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = notify, onCheckedChange = null)
            }
            Button(
                onClick = { if (notify) askPermission() else viewModel.begin(mode(), notify = false, onDone = onBegun) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Begin") }
            // For a reader who has already begun, on another phone or before a lost save (#234).
            OutlinedButton(
                onClick = {
                    // A phone without a file picker (rare, but possible) says so instead of crashing.
                    try { loadFile.launch(Backups.LOAD_TYPES) } catch (_: ActivityNotFoundException) { viewModel.message("No app on this phone can choose files.") }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Load your reading") }
            Text("Already reading? Carry on from a file you saved in Settings.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun ModeCard(selected: Boolean, mode: ReadingMode, today: LocalDate, extra: String? = null, onSelect: () -> Unit) {
    OutlinedCard(
        Modifier.fillMaxWidth().selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
            RadioButton(selected = selected, onClick = null)
            Column(Modifier.padding(start = 12.dp)) {
                Text(modeTitle(mode), style = MaterialTheme.typography.titleMedium)
                Text(listOfNotNull(modeDescription(mode, today), extra).joinToString(" "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
