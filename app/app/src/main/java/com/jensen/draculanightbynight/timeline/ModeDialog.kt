package com.jensen.draculanightbynight.timeline

import com.jensen.draculanightbynight.ui.focusRings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jensen.draculanightbynight.domain.ReadingMode
import com.jensen.draculanightbynight.domain.UnlockSchedule
import com.jensen.draculanightbynight.domain.calendarBacklog
import com.jensen.draculanightbynight.domain.modeDescription
import com.jensen.draculanightbynight.domain.modeTitle
import com.jensen.draculanightbynight.domain.pickMode
import java.time.LocalDate

/** Changes the mode from Settings: the same modes as Welcome, in its order and with its explanations (#224). */
@Composable
fun ModeDialog(current: ReadingMode, today: LocalDate, calendarArrived: Int, total: Int, onDismiss: () -> Unit, onChoose: (ReadingMode) -> Unit) {
    // The current mode is offered as it is: choosing it again keeps its start date or season.
    val options = listOf(ReadingMode.SameTempo(today), ReadingMode.Calendar(UnlockSchedule.seasonYearFor(today)), ReadingMode.Free)
        .map { pickMode(current, it) }
    var selected by remember { mutableIntStateOf(options.indexOf(current)) }
    AlertDialog(
        modifier = Modifier.focusRings(),
        onDismissRequest = onDismiss,
        title = { Text("How to read") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                options.forEachIndexed { i, mode ->
                    Row(
                        Modifier.fillMaxWidth().selectable(selected = i == selected, role = Role.RadioButton) { selected = i }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        RadioButton(selected = i == selected, onClick = null)
                        Column(Modifier.padding(start = 8.dp)) {
                            Text(modeTitle(mode), style = MaterialTheme.typography.bodyLarge)
                            Text(modeDescription(mode, today), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                // The confirmation the spec asks for: say what switching does before "Choose" is pressed.
                val switching = options[selected] != current
                // Switching to On the actual days mid-season unlocks most of the book at once: say how much (#193).
                val backlog = calendarBacklog(today, calendarArrived, total)?.takeIf { switching && options[selected] is ReadingMode.Calendar }
                Text(
                    if (switching) "Switching mode keeps what you have read, but entries may lock or unlock.${backlog?.let { " $it" }.orEmpty()}"
                    else "This is your current mode.",
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = { TextButton(onClick = { onChoose(options[selected]) }) { Text("Choose") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
