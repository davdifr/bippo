package app.badgecheck.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.badgecheck.badgeApp
import app.badgecheck.domain.AppSettings
import app.badgecheck.domain.MascotLook
import app.badgecheck.domain.Side
import app.badgecheck.domain.WATER_GOALS
import app.badgecheck.domain.duration
import app.badgecheck.domain.text
import app.badgecheck.domain.waterInterval
import app.badgecheck.widget.hasBreakRoom
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.launch

private const val PRIVACY_POLICY = "https://github.com/davdifr/bippo/blob/main/PRIVACY.md"
private const val DURATION_TITLE = "Durata della giornata"
private const val DURATION_NOTE = "Pausa inclusa. Vale dalla prossima entrata."
private val DURATION_LIMITS = 60..720

/** Water, in minutes of the day: the earliest start, the latest end and the shortest it can be. */
private const val WATER_FIRST = 6 * 60
private const val WATER_LAST = 23 * 60
private const val WATER_SHORTEST = 4 * 60

/** Lunch, in minutes of the day: the earliest start, the latest end and the shortest it can be. */
private const val LUNCH_FIRST = 11 * 60
private const val LUNCH_LAST = 16 * 60
private const val LUNCH_SHORTEST = 15

@Composable
fun SettingsScreen(onGuide: () -> Unit) {
    val app = LocalContext.current.badgeApp
    val loadedSettings by app.settings.flow.collectAsStateWithLifecycle(null)
    fun updateSettings(edit: (AppSettings) -> AppSettings) {
        app.scope.launch { app.timeClock.updateSettings(edit) }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp, 12.dp, 24.dp, 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints(Modifier.widthIn(max = TODAY_COLUMN - 48.dp).fillMaxWidth(), Alignment.TopCenter) {
            val sideBySide = maxWidth >= TWO_COLUMNS - 48.dp
            Column(if (sideBySide) Modifier else Modifier.widthIn(max = 480.dp), Arrangement.spacedBy(16.dp)) {
                Text("Impostazioni", Modifier.fillMaxWidth().asHeading(), style = MaterialTheme.typography.headlineMedium)
                loadedSettings?.let { Sections(it, sideBySide, ::updateSettings) }
                SecondaryButton("Controlla i permessi", Modifier.fillMaxWidth(), onClick = onGuide)
                LatestNews()
                PrivacyLink()
            }
        }
    }
}

@Composable
internal fun PrivacyLink() {
    val browser = LocalUriHandler.current
    TextLink("Informativa sulla privacy") { runCatching { browser.openUri(PRIVACY_POLICY) } }
}

@Composable
private fun Sections(prefs: AppSettings, sideBySide: Boolean, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    if (sideBySide) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(16.dp)) {
                ScheduleSection(prefs, onUpdate)
                WaterCard(prefs, onUpdate)
            }
            Column(Modifier.weight(1f), Arrangement.spacedBy(16.dp)) {
                PlacesSection(prefs, onUpdate)
                MascotCard(prefs, onUpdate)
            }
        }
    } else {
        ScheduleSection(prefs, onUpdate)
        WaterCard(prefs, onUpdate)
        PlacesSection(prefs, onUpdate)
        MascotCard(prefs, onUpdate)
    }
}

/** Where the app learns on its own that you have arrived or are on vacation. */
@Composable
private fun PlacesSection(prefs: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    SectionCard { OfficeSection(prefs, onUpdate) }
    SectionCard {
        CalendarSection(prefs) { selected -> onUpdate { it.copy(calendar = selected?.id, calendarKey = selected?.key) } }
    }
}

@Composable
private fun ScheduleSection(prefs: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    SectionCard {
        if (prefs.durationByDay) {
            DurationByDay(prefs, onUpdate)
        } else {
            var editing by rememberSaveable { mutableStateOf(false) }
            Stepper(DURATION_TITLE, DURATION_NOTE, duration(prefs.duration), prefs.duration, DURATION_LIMITS, onPick = { editing = true }) { updated ->
                onUpdate { it.copy(duration = updated) }
            }
            if (editing) {
                TimeDialog(DURATION_TITLE, timeAt(prefs.duration), onClose = { editing = false }) { picked ->
                    editing = false
                    onUpdate { it.copy(duration = picked.minutes.coerceIn(DURATION_LIMITS)) }
                }
            }
        }
        SwitchRow("Durata diversa per giorno", prefs.durationByDay) { active -> onUpdate { it.copy(durationByDay = active) } }
        Column {
            Text("Giorni lavorativi", Modifier.asHeading(), style = MaterialTheme.typography.titleMedium)
            Text("I festivi nazionali sono già esclusi.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DayOfWeek.entries.forEach { day ->
                    FilterChip(
                        selected = day in prefs.workingDays,
                        onClick = {
                            onUpdate { it.copy(workingDays = if (day in it.workingDays) it.workingDays - day else it.workingDays + day) }
                        },
                        label = { Text(day.getDisplayName(TextStyle.SHORT, Locale.ITALIAN)) },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    )
                }
            }
        }
        PatronSection(prefs.patron) { picked -> onUpdate { it.copy(patron = picked) } }
    }
    SectionCard {
        SwitchRow("Preavviso di uscita", prefs.headsUp) { active -> onUpdate { it.copy(headsUp = active) } }
        if (prefs.headsUp) {
            Stepper(
                "Anticipo del preavviso", "Prima dell’uscita prevista.",
                "${prefs.leadMinutes} min", prefs.leadMinutes, 5..60,
            ) { newValue -> onUpdate { it.copy(leadMinutes = newValue) } }
        }
        SwitchRow("Domanda “Oggi lavori da casa?”", prefs.morningQuestion) { active ->
            onUpdate { it.copy(morningQuestion = active) }
        }
        if (prefs.morningQuestion) {
            Stepper(
                "Ora della domanda", "Solo se non risulta nessuna entrata.",
                prefs.morningTime.text(), prefs.morningTime.minutes, 300..840,
            ) { minutes -> onUpdate { it.copy(morningTime = timeAt(minutes)) } }
        }
    }
}

/** Next to the other reminders. The break room is only asked for once its widget is on the Home screen. */
@Composable
private fun WaterCard(prefs: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) = SectionCard {
    val context = LocalContext.current
    var breakRoom by remember { mutableStateOf(context.hasBreakRoom()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { breakRoom = context.hasBreakRoom() }
    SwitchRow("Promemoria per bere", prefs.water) { active -> onUpdate { it.copy(water = active) } }
    if (prefs.water) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Bicchieri al giorno", style = MaterialTheme.typography.titleMedium)
            Text(
                "Un promemoria ogni ${duration(prefs.waterInterval.toMinutes().toInt())} ore circa.",
                Modifier.padding(bottom = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SegmentedPicker(WATER_GOALS, prefs.waterGoal, Int::toString) { goal -> onUpdate { it.copy(waterGoal = goal) } }
        }
        Stepper(
            "Inizio dei promemoria", "Tutti i giorni, anche a riposo.",
            prefs.waterStart.text(), prefs.waterStart.minutes, WATER_FIRST..prefs.waterEnd.minutes - WATER_SHORTEST, step = 30,
        ) { minutes -> onUpdate { it.copy(waterStart = timeAt(minutes)) } }
        Stepper(
            "Fine dei promemoria", null,
            prefs.waterEnd.text(), prefs.waterEnd.minutes, prefs.waterStart.minutes + WATER_SHORTEST..WATER_LAST, step = 30,
        ) { minutes -> onUpdate { it.copy(waterEnd = timeAt(minutes)) } }
    }
    if (breakRoom) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Dov’è l’area caffè", style = MaterialTheme.typography.titleMedium)
            Text("Rispetto al widget del lavoro: la mascotte esce da quel lato.", Modifier.padding(bottom = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            SegmentedPicker(Side.entries, prefs.breakRoom, Side::label) { side -> onUpdate { it.copy(breakRoom = side) } }
        }
    }
}

/** Last, as it only changes what is on show. */
@Composable
private fun MascotCard(prefs: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    SectionCard {
        prefs.mascot?.let { look -> MascotSection(look) { onUpdate { it.copy(mascot = it.mascot?.another()) } } }
        SwitchRow("Mascotte in pausa pranzo", prefs.lunch) { active -> onUpdate { it.copy(lunch = active) } }
        if (prefs.lunch) {
            Stepper(
                "Inizio del pranzo", "Solo un’animazione: ore e avvisi non cambiano.",
                prefs.lunchStart.text(), prefs.lunchStart.minutes, LUNCH_FIRST..prefs.lunchEnd.minutes - LUNCH_SHORTEST, step = 15,
            ) { minutes -> onUpdate { it.copy(lunchStart = timeAt(minutes)) } }
            Stepper(
                "Fine del pranzo", "Poi la mascotte torna al lavoro.",
                prefs.lunchEnd.text(), prefs.lunchEnd.minutes, prefs.lunchStart.minutes + LUNCH_SHORTEST..LUNCH_LAST, step = 15,
            ) { minutes -> onUpdate { it.copy(lunchEnd = timeAt(minutes)) } }
        }
    }
}

/** The mascot of this phone. Changing it asks first: chances are the old one never comes back. */
@Composable
private fun MascotSection(look: MascotLook, onAnother: () -> Unit) {
    var asking by rememberSaveable { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f)) {
            Text("La tua mascotte", Modifier.asHeading(), style = MaterialTheme.typography.titleMedium)
            Text(look.label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        MascotPortrait(look, 4.dp)
    }
    SecondaryButton("Incontra un’altra mascotte", Modifier.fillMaxWidth()) { asking = true }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text("Cambiare mascotte?") },
            text = { Text("Ne arriva un’altra a caso, nell’app e nei widget. Quella di adesso potrebbe non tornare più.") },
            confirmButton = {
                TextButton({
                    asking = false
                    onAnother()
                }) { Text("Cambia") }
            },
            dismissButton = { TextButton({ asking = false }) { Text("Tieni questa") } },
        )
    }
}

/** One row for each working day: tapping the duration changes it. */
@Composable
private fun DurationByDay(prefs: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    var editing by rememberSaveable { mutableStateOf<DayOfWeek?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(DURATION_TITLE, Modifier.asHeading(), style = MaterialTheme.typography.titleMedium)
            Text(DURATION_NOTE, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        prefs.workingDays.sorted().forEach { day ->
            val name = day.fullName()
            val current = duration(prefs.durationOn(day))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.weight(1f).clearAndSetSemantics {})
                SecondaryButton(current, Modifier.semantics { contentDescription = "$name: $current" }) { editing = day }
            }
        }
    }
    editing?.let { day ->
        TimeDialog(
            "Durata di ${day.fullName().lowercase()}",
            LocalTime.ofSecondOfDay(prefs.durationOn(day) * 60L),
            onClose = { editing = null },
        ) { picked ->
            editing = null
            val minutes = (picked.toSecondOfDay() / 60).coerceIn(DURATION_LIMITS)
            onUpdate { it.withDuration(day, minutes) }
        }
    }
}

private val LocalTime.minutes: Int get() = toSecondOfDay() / 60

private fun timeAt(minutes: Int): LocalTime = LocalTime.ofSecondOfDay(minutes * 60L)

private fun DayOfWeek.fullName() = getDisplayName(TextStyle.FULL, Locale.ITALIAN).capitalized()

@Composable
private fun SwitchRow(title: String, active: Boolean, onUpdate: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(active, role = Role.Switch, onValueChange = onUpdate),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Switch(active, onCheckedChange = null)
    }
}

/** A value adjustable in fixed steps. With [onPick] it is also a button, to enter it directly. */
@Composable
internal fun Stepper(
    title: String,
    note: String?,
    text: String,
    value: Int,
    limits: IntRange,
    step: Int = 5,
    onPick: (() -> Unit)? = null,
    onUpdate: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        note?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            RoundButton("−", "Riduci: $title", active = value - step >= limits.first) { onUpdate(value - step) }
            if (onPick == null) {
                Text(text, Modifier.announced(), style = MaterialTheme.typography.titleLarge)
            } else {
                SecondaryButton(text, Modifier.announced().semantics { contentDescription = "$title: $text" }, onClick = onPick)
            }
            RoundButton("+", "Aumenta: $title", active = value + step <= limits.last) { onUpdate(value + step) }
        }
    }
}
