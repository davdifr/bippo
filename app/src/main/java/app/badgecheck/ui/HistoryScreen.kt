package app.badgecheck.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.badgecheck.badgeApp
import app.badgecheck.domain.Absence
import app.badgecheck.domain.HourBank
import app.badgecheck.domain.WorkMode
import app.badgecheck.domain.Workday
import app.badgecheck.domain.absenceType
import app.badgecheck.domain.balance
import app.badgecheck.domain.dayView
import app.badgecheck.domain.duration
import app.badgecheck.domain.isEstimated
import app.badgecheck.domain.monday
import app.badgecheck.domain.publicHoliday
import app.badgecheck.domain.summary
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

private val MONTH = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.ITALIAN)
private val DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ITALIAN)

/** The month at a glance: tapping a day opens its times for editing. */
@Composable
fun HistoryScreen(onDay: (LocalDate) -> Unit) {
    val app = LocalContext.current.badgeApp
    val now by app.timeClock.now.collectAsStateWithLifecycle()
    val today = now.toLocalDate()
    val prefs by app.settings.flow.collectAsStateWithLifecycle(null)
    // On returning to the app the calendar is read again too, as it may have changed elsewhere.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { app.scope.launch { app.timeClock.sync() } }
    var selected by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    val month = YearMonth.parse(selected)
    // Whole weeks: weekly totals include the days that straddle the month.
    val first = month.atDay(1).monday
    val last = month.atEndOfMonth().monday.plusDays(6)
    val workdays by remember(month) { app.timeClock.observe(first, last) }.collectAsStateWithLifecycle(emptyList())
    val absences by produceState(emptyMap<LocalDate, Absence>(), month, prefs, now) {
        value = prefs?.let { app.timeClock.absences(first, last, it) }.orEmpty()
    }
    val hourBank by app.timeClock.hourBank.collectAsStateWithLifecycle(null)
    val byDate = workdays.associateBy { it.date }
    val weeks = generateSequence(first) { it.plusWeeks(1) }.takeWhile { !it.isAfter(last) }.toList()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp, 12.dp, 16.dp, 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    month.format(MONTH).capitalized(),
                    Modifier.weight(1f).padding(start = 8.dp),
                    style = MaterialTheme.typography.headlineSmall,
                )
                RoundButton("‹", "Mese precedente") { selected = month.minusMonths(1).toString() }
                Spacer(Modifier.width(8.dp))
                RoundButton("›", "Mese successivo", active = month < YearMonth.from(today).plusYears(1)) {
                    selected = month.plusMonths(1).toString()
                }
            }
            Row(Modifier.clearAndSetSemantics {}) {
                "LMMGVSD".forEach {
                    Text(
                        "$it", Modifier.weight(1f), textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            weeks.forEach { monday ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    (0L..6L).forEach { offset ->
                        val date = monday.plusDays(offset)
                        if (YearMonth.from(date) == month) {
                            DayCell(
                                date, byDate[date], absences[date], today,
                                description = dayView(byDate[date], if (date == today) now else date.atTime(12, 0)).description +
                                    absences[date]?.let { ", in calendario ${text(it)}" }.orEmpty(),
                                Modifier.weight(1f),
                            ) { onDay(date) }
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            Legend()
            FromCalendar(absences.filterKeys { YearMonth.from(it) == month })
            Totals(workdays.filter { YearMonth.from(it.date) == month }, hourBank)
            WeeksSection(weeks, workdays)
        }
    }
}

@Composable
internal fun DayCell(
    date: LocalDate,
    workday: Workday?,
    absence: Absence?,
    today: LocalDate,
    description: String,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val restDay = publicHoliday(date) != null || date.dayOfWeek.value > 5
    Surface(
        onClick,
        modifier.heightIn(min = 56.dp).semantics(mergeDescendants = true) {
            contentDescription = "${date.format(DATE)}: $description"
        },
        enabled = !date.isAfter(today),
        shape = MaterialTheme.shapes.small,
        color = workday?.let { colorOf(it.mode) } ?: Color.Transparent,
        contentColor = workday?.let { contentColorFor(colorOf(it.mode)) } ?: colors.onSurface,
        border = when {
            date == today -> BorderStroke(2.dp, colors.primary)
            // Outline only: it is in the calendar, but not recorded yet.
            workday == null && absence != null -> BorderStroke(1.dp, colors.outline)
            else -> null
        },
    ) {
        Column(
            Modifier.clearAndSetSemantics {},
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "${date.dayOfMonth}",
                style = MaterialTheme.typography.bodyLarge,
                // On a coloured cell the contrast colour picked by Surface applies.
                color = if (restDay && workday == null) colors.onSurfaceVariant else LocalContentColor.current,
            )
            val below = when {
                workday == null -> absenceType(absence?.reason).orEmpty()
                workday.mode == WorkMode.ABSENT -> absenceType(workday.note) ?: "ass."
                workday.total == null -> "oggi"
                else -> (if (workday.isEstimated) "~" else "") + duration(workday.total!!)
            }
            Text(below, maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun colorOf(mode: WorkMode): Color = when (mode) {
    WorkMode.OFFICE -> MaterialTheme.colorScheme.primaryContainer
    WorkMode.REMOTE -> MaterialTheme.colorScheme.tertiaryContainer
    WorkMode.ABSENT -> MaterialTheme.colorScheme.surfaceVariant
}

val WorkMode.label: String
    get() = when (this) {
        WorkMode.OFFICE -> "In sede"
        WorkMode.REMOTE -> "Smart working"
        WorkMode.ABSENT -> "Assente"
    }

@Composable
private fun Legend() {
    Column(Modifier.padding(8.dp), Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            WorkMode.entries.forEach {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(Modifier.size(12.dp), CircleShape, colorOf(it)) { Box(Modifier) }
                    Text(it.label, Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Text(
            "Solo bordo: assenza in calendario. ~ orario stimato, da controllare. Tocca un giorno per modificarlo.",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun text(absence: Absence): String =
    "${absence.reason}, ${absence.minutes?.let { "${duration(it)} ore" } ?: "tutto il giorno"}"

/** The absences found in the phone's calendar, joining consecutive days with the same reason. */
@Composable
private fun FromCalendar(absences: Map<LocalDate, Absence>) {
    if (absences.isEmpty()) return
    val periods = mutableListOf<Triple<LocalDate, LocalDate, Absence>>()
    absences.toSortedMap().forEach { (date, absence) ->
        val last = periods.lastOrNull()
        if (last != null && last.third == absence && last.second.plusDays(1) == date) {
            periods[periods.lastIndex] = last.copy(second = date)
        } else {
            periods += Triple(date, date, absence)
        }
    }
    Column(Modifier.padding(8.dp), Arrangement.spacedBy(4.dp)) {
        Text("Dal calendario", style = MaterialTheme.typography.titleMedium)
        periods.forEach { (start, end, absence) ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(start.format(DAY) + if (end != start) " – ${end.format(DAY)}" else "")
                Text(text(absence), Modifier.weight(1f), textAlign = TextAlign.End)
            }
        }
    }
}

@Composable
private fun Totals(workdays: List<Workday>, hourBank: HourBank?) {
    val month = summary(workdays)
    Column(Modifier.padding(vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
        Row(Modifier.height(IntrinsicSize.Max), Arrangement.spacedBy(8.dp)) {
            val space = Modifier.weight(1f).fillMaxHeight()
            Figure("Totale mese", duration(month.minutes), space)
            Figure("Saldo mese", balance(month.balance), space)
            hourBank?.let { Figure("Contatore ore", it.text, space) }
        }
        Text(
            "In sede ${month.inOffice}, smart working ${month.fromHome}, assenze ${month.absences}",
            Modifier.padding(horizontal = 8.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Figure(title: String, value: String, modifier: Modifier) {
    Card(modifier.semantics(mergeDescendants = true) {}) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 16.dp), Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun WeeksSection(weeks: List<LocalDate>, workdays: List<Workday>) {
    if (workdays.none { it.total != null }) return
    SectionCard {
        Text("Settimane", style = MaterialTheme.typography.titleMedium)
        weeks.forEach { monday ->
            val sunday = monday.plusDays(6)
            val total = summary(workdays.filter { it.date in monday..sunday })
            if (total.minutes > 0) {
                Row {
                    Text("${monday.format(DAY)} – ${sunday.format(DAY)}", Modifier.weight(1f))
                    Text("${duration(total.minutes)}  (${balance(total.balance)})")
                }
            }
        }
    }
}
