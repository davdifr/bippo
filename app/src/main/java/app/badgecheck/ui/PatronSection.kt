package app.badgecheck.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.time.Month
import java.time.MonthDay
import java.time.format.TextStyle
import java.util.Locale

private const val PATRON_TITLE = "Santo patrono"

/** Like "7 dicembre". */
internal fun MonthDay.text(): String = "$dayOfMonth ${month.getDisplayName(TextStyle.FULL, Locale.ITALIAN)}"

/** The one holiday that changes from town to town: once chosen it counts like the national ones. */
@Composable
internal fun PatronSection(patron: MonthDay?, onPick: (MonthDay?) -> Unit) {
    var editing by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(PATRON_TITLE, Modifier.asHeading(), style = MaterialTheme.typography.titleMedium)
        Text("Il festivo della tua città, escluso come quelli nazionali.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        val text = patron?.text() ?: "Scegli il giorno"
        SecondaryButton(text, Modifier.semantics { contentDescription = "$PATRON_TITLE: $text" }) { editing = true }
    }
    if (editing) {
        PatronDialog(patron, onClose = { editing = false }) { picked ->
            editing = false
            onPick(picked)
        }
    }
}

/** Month and day, each a tap away: there is no year to pick, so no calendar. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PatronDialog(patron: MonthDay?, onClose: () -> Unit, onSave: (MonthDay?) -> Unit) {
    var month by rememberSaveable { mutableStateOf(patron?.monthValue) }
    var day by rememberSaveable { mutableStateOf(patron?.dayOfMonth) }
    // The longest the month can be: the 29th of February is a patron's day too, every four years.
    val days = month?.let { Month.of(it).maxLength() } ?: 31
    val picked = month?.let { m -> day?.takeIf { it <= days }?.let { MonthDay.of(m, it) } }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(PATRON_TITLE) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
                Choices("Mese", (1..12).toList(), month, { Month.of(it).getDisplayName(TextStyle.SHORT, Locale.ITALIAN) }, { Month.of(it).getDisplayName(TextStyle.FULL, Locale.ITALIAN) }) {
                    month = it
                    if ((day ?: 0) > Month.of(it).maxLength()) day = null
                }
                Choices("Giorno", (1..days).toList(), day, { "$it" }, { "$it" }) { day = it }
            }
        },
        confirmButton = { TextButton({ onSave(picked) }, enabled = picked != null) { Text("OK") } },
        dismissButton = {
            Row {
                // Only when there is one to take away.
                if (patron != null) TextButton({ onSave(null) }) { Text("Togli") }
                TextButton(onClose) { Text("Annulla") }
            }
        },
    )
}

/** One value out of a few, all in sight. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Choices(title: String, values: List<Int>, selected: Int?, label: (Int) -> String, spoken: (Int) -> String, onPick: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            values.forEach { value ->
                FilterChip(
                    selected = value == selected,
                    onClick = { onPick(value) },
                    label = { Text(label(value)) },
                    modifier = Modifier.semantics { contentDescription = "$title ${spoken(value)}" },
                    shape = CircleShape,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
            }
        }
    }
}
