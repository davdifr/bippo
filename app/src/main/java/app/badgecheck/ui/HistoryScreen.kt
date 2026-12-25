package app.badgecheck.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.badgecheck.R
import app.badgecheck.badgeApp
import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import app.badgecheck.domain.Absence
import app.badgecheck.domain.csv
import app.badgecheck.domain.csvName
import java.io.File
import app.badgecheck.domain.AppSettings
import app.badgecheck.domain.HourBank
import app.badgecheck.domain.WorkMode
import app.badgecheck.domain.Workday
import app.badgecheck.domain.absenceType
import app.badgecheck.domain.balance
import app.badgecheck.domain.dayView
import app.badgecheck.domain.duration
import app.badgecheck.domain.isEstimated
import app.badgecheck.domain.missingDays
import app.badgecheck.domain.monday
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
    val loadedDays by remember(month) { app.timeClock.observe(first, last) }.collectAsStateWithLifecycle(null)
    // Tied to its month: until the calendar has been read, no day can be called missing.
    val loadedAbsences by produceState<Pair<YearMonth, Map<LocalDate, Absence>>?>(null, month, prefs, now) {
        prefs?.let { value = month to app.timeClock.absences(first, last, it) }
    }
    val knownAbsences = loadedAbsences?.takeIf { it.first == month }?.second
    val absences = knownAbsences.orEmpty()
    val firstDay by app.timeClock.firstDay.collectAsStateWithLifecycle(null)
    val hourBank by app.timeClock.hourBank.collectAsStateWithLifecycle(null)
    // Without the days the page is shorter, and the scroll position to go back to would be lost.
    val workdays = loadedDays ?: return
    val byDate = workdays.associateBy { it.date }
    val missing = prefs?.takeIf { knownAbsences != null }?.let { missingDays(first, last, byDate.keys, absences, firstDay, today, it) }.orEmpty()
    val weeks = generateSequence(first) { it.plusWeeks(1) }.takeWhile { !it.isAfter(last) }.toList()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp, 12.dp, 16.dp, 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    month.format(MONTH).capitalized(),
                    Modifier.weight(1f).padding(start = 8.dp).asHeading().announced(),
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
                                date, byDate[date], absences[date], today, date in missing, restDay(date, prefs),
                                description = dayView(byDate[date], if (date == today) now else date.atTime(12, 0), prefs ?: AppSettings()).description +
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
            val ofMonth = workdays.filter { YearMonth.from(it.date) == month }
            Totals(ofMonth, hourBank)
            if (ofMonth.isNotEmpty()) {
                val context = LocalContext.current
                TextLink("Esporta il mese", Modifier.padding(horizontal = 8.dp)) { shareMonth(context, month, ofMonth) }
            }
            WeeksSection(weeks, workdays)
        }
    }
}

/**
 * Hands the month over as a file to whichever app the user picks: nothing leaves the phone before that. It is written in
 * the cache, which Android empties on its own and no backup copies.
 */
private fun shareMonth(context: Context, month: YearMonth, workdays: List<Workday>) {
    val file = File(context.cacheDir, "$EXPORT_FOLDER/${csvName(month)}")
    file.parentFile?.mkdirs()
    file.writeText(csv(workdays))
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/csv")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_SUBJECT, "Ore di ${month.format(MONTH)}")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // Without it the sheet cannot show which file it is about to send.
    send.clipData = ClipData.newRawUri(null, uri)
    context.startActivity(Intent.createChooser(send, null))
}

/** The same as in res/xml/exports.xml. */
private const val EXPORT_FOLDER = "export"

/** Weekends stand in for the chosen days until the settings have been read. */
internal fun restDay(date: LocalDate, prefs: AppSettings?): Boolean = !(prefs ?: AppSettings()).isWorkingDay(date)

@Composable
internal fun DayCell(
    date: LocalDate,
    workday: Workday?,
    absence: Absence?,
    today: LocalDate,
    missing: Boolean,
    restDay: Boolean,
    description: String,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick,
        modifier.heightIn(min = 56.dp).semantics(mergeDescendants = true) {
            // While the day is open the description already tells where from.
            val mode = workday?.takeIf { it.total != null }?.let { "${it.mode.label}, " }.orEmpty()
            contentDescription = "${date.format(DATE)}: $mode$description" + if (missing) ", mancano gli orari" else ""
        },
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
                missing -> "manca"
                workday == null -> absenceType(absence?.reason).orEmpty()
                workday.isDayOff -> "libero"
                workday.mode == WorkMode.ABSENT -> absenceType(workday.note) ?: "ass."
                workday.total == null -> "oggi"
                else -> (if (workday.isEstimated) "~" else "") + duration(workday.total!!)
            }
            // With large text the hours shrink to the cell instead of being cut.
            Text(
                below, maxLines = 1, softWrap = false,
                autoSize = TextAutoSize.StepBased(6.sp, MaterialTheme.typography.labelSmall.fontSize, 0.5.sp),
                style = MaterialTheme.typography.labelSmall,
                color = if (missing) colors.error else LocalContentColor.current,
            )
        }
    }
}

@Composable
private fun colorOf(mode: WorkMode): Color = when (mode) {
    WorkMode.OFFICE -> MaterialTheme.colorScheme.primaryContainer
    WorkMode.REMOTE -> MaterialTheme.colorScheme.tertiaryContainer
    WorkMode.ABSENT -> MaterialTheme.colorScheme.surfaceVariant
}

private val MODE_ICON = 12.dp

/** Only in the legend: repeated on every day of the calendar it would be noise. */
@Composable
private fun ModeIcon(mode: WorkMode) {
    val icon = when (mode) {
        WorkMode.OFFICE -> R.drawable.ic_office
        WorkMode.REMOTE -> R.drawable.ic_home
        WorkMode.ABSENT -> return
    }
    Icon(painterResource(icon), contentDescription = null, Modifier.size(MODE_ICON))
}

@Composable
private fun Legend() {
    FlowRow(Modifier.padding(8.dp), Arrangement.spacedBy(16.dp), Arrangement.spacedBy(4.dp)) {
        WorkMode.entries.forEach {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(Modifier.size(20.dp), CircleShape, colorOf(it)) { Box(contentAlignment = Alignment.Center) { ModeIcon(it) } }
                Text(it.label, Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelMedium)
            }
        }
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
        Text("Dal calendario", Modifier.asHeading(), style = MaterialTheme.typography.titleMedium)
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
            hourBank?.let { Figure("Contatore ore", balance(it.minutes), space, note = "circa".takeIf { _ -> it.toReview.isNotEmpty() }) }
        }
        Text(
            "In sede ${month.inOffice}, smart working ${month.fromHome}, assenze ${month.absences}",
            Modifier.padding(horizontal = 8.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Figure(title: String, value: String, modifier: Modifier, note: String? = null) {
    Card(modifier.semantics(mergeDescendants = true) {}) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 16.dp), Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleLarge)
            note?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
private fun WeeksSection(weeks: List<LocalDate>, workdays: List<Workday>) {
    if (workdays.none { it.total != null }) return
    SectionCard {
        Text("Settimane", Modifier.asHeading(), style = MaterialTheme.typography.titleMedium)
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
