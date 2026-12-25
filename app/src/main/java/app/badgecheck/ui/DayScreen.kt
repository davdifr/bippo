package app.badgecheck.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.badgecheck.badgeApp
import app.badgecheck.domain.ABSENCE_REASONS
import app.badgecheck.domain.DAY_OFF
import app.badgecheck.domain.DayEdit
import app.badgecheck.domain.Origin
import app.badgecheck.domain.WorkMode
import app.badgecheck.domain.Workday
import app.badgecheck.domain.editOf
import app.badgecheck.domain.error
import app.badgecheck.domain.text
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private class LoadedDay(val workday: Workday?)

/** Times of any day, even one never recorded. Nothing changes until it is saved: [onEdited] tells whether there is something to lose. */
@Composable
fun DayScreen(date: LocalDate, onEdited: (Boolean) -> Unit, onClose: () -> Unit) {
    val app = LocalContext.current.badgeApp
    // Read only once: an update from the widget must not wipe what is being typed.
    val loadedDay by produceState<LoadedDay?>(null, date) {
        value = LoadedDay(app.timeClock.observe(date).first())
    }
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(24.dp, 12.dp, 24.dp, 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
            Text(
                date.format(DATE).capitalized(),
                Modifier.asHeading(),
                style = MaterialTheme.typography.headlineMedium,
            )
            loadedDay?.let { current ->
                DayForm(
                    date,
                    current.workday,
                    onEdited,
                    onSave = { app.scope.launch { app.timeClock.edit(date, it) }; onClose() },
                    onDelete = { app.scope.launch { app.timeClock.delete(it) }; onClose() },
                    onClose = onClose,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayForm(
    date: LocalDate,
    workday: Workday?,
    onEdited: (Boolean) -> Unit,
    onSave: (DayEdit) -> Unit,
    onDelete: (Workday) -> Unit,
    onClose: () -> Unit,
) {
    // A day still to come can only be set aside: there are no times to enter yet.
    val future = date > LocalDate.now()
    val initial = editOf(workday).let { if (future) it.copy(mode = WorkMode.ABSENT, clockIn = null, clockOut = null) else it }
    var mode by rememberSaveable { mutableStateOf(initial.mode) }
    var clockIn by rememberSaveable { mutableStateOf(initial.clockIn) }
    var clockOut by rememberSaveable { mutableStateOf(initial.clockOut) }
    var note by rememberSaveable { mutableStateOf(initial.note) }
    var askConfirmation by rememberSaveable { mutableStateOf(false) }
    val edit = DayEdit(mode, clockIn, clockOut, note)
    val edited = edit != initial
    LaunchedEffect(edited) { onEdited(edited) }
    val today = date == LocalDate.now()

    if (future) {
        Text("Un giorno che deve ancora venire si può solo segnare come assenza.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        SegmentedPicker(WorkMode.entries, mode, WorkMode::label) { mode = it }
    }
    if (mode == WorkMode.ABSENT) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ABSENCE_REASONS.forEach { reason ->
                val selected = note.trim().equals(reason, ignoreCase = true)
                FilterChip(
                    selected = selected,
                    onClick = { note = if (selected) "" else reason },
                    label = { Text(reason) },
                    shape = CircleShape,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
            }
        }
        if (note.trim().equals(DAY_OFF, ignoreCase = true)) {
            Text("Un ponte o una chiusura: nessun avviso, e non conta tra le assenze.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (mode != WorkMode.ABSENT) {
        TimeField("Entrata", clockIn, workday?.clockInOrigin.takeIf { clockIn == workday?.clockIn }, LocalTime.of(8, 30)) {
            clockIn = it
        }
        TimeField("Uscita", clockOut, workday?.clockOutOrigin.takeIf { clockOut == workday?.clockOut }, LocalTime.of(17, 15)) {
            clockOut = it
        }
        if (today && clockOut != null) {
            TextLink("Togli l’uscita: sono ancora al lavoro") { clockOut = null }
        }
    }
    OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text("Nota") })

    val error = edit.error(date, LocalDateTime.now())
    // Nothing is wrong with a form still untouched, and a time yet to be entered is a next step, not a mistake.
    if (error != null && (edited || workday != null)) {
        val incomplete = clockIn == null || (clockOut == null && !today)
        Text(error, color = if (incomplete) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
    }
    PrimaryButton("Salva", Modifier.fillMaxWidth(), active = error == null) { onSave(edit) }
    SecondaryButton("Annulla", Modifier.fillMaxWidth(), onClick = onClose)
    if (workday != null) {
        TextButton({ askConfirmation = true }, Modifier.fillMaxWidth()) {
            Text("Elimina giornata", color = MaterialTheme.colorScheme.error)
        }
    }
    if (askConfirmation && workday != null) {
        AlertDialog(
            onDismissRequest = { askConfirmation = false },
            title = { Text("Eliminare la giornata?") },
            text = { Text("Orari e nota di questo giorno vengono cancellati.") },
            confirmButton = { TextButton({ onDelete(workday) }) { Text("Elimina") } },
            dismissButton = { TextButton({ askConfirmation = false }) { Text("Tieni") } },
        )
    }
}

@Composable
private fun TimeField(title: String, time: LocalTime?, origin: Origin?, suggested: LocalTime, onTime: (LocalTime) -> Unit) {
    var opened by rememberSaveable { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            val note = when (origin) {
                Origin.ESTIMATED -> "Stimata: salvando la confermi"
                Origin.CORRECTED -> "Corretta a mano"
                Origin.CONFIRMED -> "Confermata"
                null -> null
            }
            note?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        SecondaryButton(
            time?.text() ?: "Inserisci",
            Modifier.semantics { contentDescription = "$title: ${time?.text() ?: "da inserire"}" },
        ) { opened = true }
    }
    if (opened) TimeDialog(title, time ?: suggested, { opened = false }) { opened = false; onTime(it) }
}
