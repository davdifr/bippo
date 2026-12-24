package app.badgecheck.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.badgecheck.badgeApp
import app.badgecheck.domain.AppSettings
import app.badgecheck.domain.PhoneCalendar
import app.badgecheck.domain.selectedCalendar

/** The calendar to search for days off: events with "Ferie" or "PAR" in the title. */
@Composable
fun CalendarSection(prefs: AppSettings, onSelect: (PhoneCalendar?) -> Unit) {
    val reader = LocalContext.current.badgeApp.calendar
    var permission by remember { mutableStateOf(reader.permission) }
    val request = rememberLauncherForActivityResult(RequestPermission()) { permission = it }
    val calendars by produceState<List<PhoneCalendar>?>(null, permission) { value = reader.calendars() }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Ferie e PAR dal calendario", Modifier.asHeading(), style = MaterialTheme.typography.titleMedium)
        Text(
            "Cerca “Ferie” o “PAR” nel titolo. Tutto il giorno: assente e nessun avviso. Poche ore: uscita anticipata.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!permission) {
            SecondaryButton("Scegli il calendario") { request.launch(Manifest.permission.READ_CALENDAR) }
            return
        }
        val found = calendars ?: return
        val selected = selectedCalendar(prefs, found)
        Column {
            CalendarRow("Nessuno", null, prefs.calendar == null) { onSelect(null) }
            found.forEach { CalendarRow(it.name, it.account, it == selected) { onSelect(it) } }
        }
        if (prefs.calendar != null && selected == null) {
            Text("Il calendario scelto non è su questo telefono.", color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun CalendarRow(name: String, note: String?, choice: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(choice, role = Role.RadioButton, onClick = onSelect).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(choice, onClick = null)
        Column(Modifier.padding(start = 12.dp)) {
            Text(name)
            if (note != null && note != name) Text(note, style = MaterialTheme.typography.bodySmall)
        }
    }
}
