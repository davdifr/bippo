package app.badgecheck.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.badgecheck.domain.AppSettings
import app.badgecheck.domain.Workday
import app.badgecheck.domain.balance
import app.badgecheck.domain.dayView
import app.badgecheck.domain.duration
import app.badgecheck.domain.monday
import app.badgecheck.domain.progress
import app.badgecheck.domain.summary
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/** Side and gap of the squares: two pixels and one pixel of the mascot. */
private val PROGRESS_SQUARE = 12.dp
private val PROGRESS_GAP = 6.dp

/** The day in squares, from clock-in to expected clock-out: yellow is now. */
@Composable
internal fun DayProgress(workday: Workday, time: LocalDateTime) {
    val end = workday.expectedEnd ?: return
    val fraction = workday.progress(time) ?: return
    val remaining = Duration.between(time.truncatedTo(ChronoUnit.MINUTES), end).toMinutes().toInt()
    val offColor = MaterialTheme.colorScheme.secondaryContainer
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Canvas(Modifier.fillMaxWidth().height(PROGRESS_SQUARE)) {
            val side = PROGRESS_SQUARE.toPx().roundToInt()
            val step = side + PROGRESS_GAP.toPx().roundToInt()
            val count = ((size.width + step - side) / step).toInt()
            val current = (fraction * count).toInt()
            for (n in 0 until count) {
                val color = if (n < current) Palette.mascot else if (n == current) Palette.sun else offColor
                drawRect(color, Offset((n * step).toFloat(), 0f), Size(side.toFloat(), side.toFloat()))
            }
        }
        Text(
            when {
                remaining > 0 -> "Mancano ${duration(remaining)}"
                remaining == 0 -> "È ora di uscire"
                else -> "Oltre l’orario da ${duration(-remaining)}"
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The current week: the same days as in History, with the total. */
@Composable
internal fun WeekSection(workdays: List<Workday>, missing: Set<LocalDate>, prefs: AppSettings?, now: LocalDateTime, onDay: (LocalDate) -> Unit) {
    val today = now.toLocalDate()
    val monday = today.monday
    val total = summary(workdays)
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Questa settimana", Modifier.weight(1f).asHeading(), style = MaterialTheme.typography.titleMedium)
            if (total.minutes > 0) Text("${duration(total.minutes)} (${balance(total.balance)})", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            "LMMGVSD".forEachIndexed { offset, letter ->
                val date = monday.plusDays(offset.toLong())
                val workday = workdays.find { it.date == date }
                Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                    Text(
                        "$letter", Modifier.fillMaxWidth().clearAndSetSemantics {}, textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    DayCell(
                        date, workday, null, today, date in missing, restDay(date, prefs),
                        dayView(workday, if (date == today) now else date.atTime(12, 0), prefs ?: AppSettings()).description,
                        Modifier.fillMaxWidth(),
                    ) { onDay(date) }
                }
            }
        }
    }
}
