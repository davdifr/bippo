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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.badgecheck.badgeApp
import app.badgecheck.domain.WaterReminder
import app.badgecheck.domain.nextGlass
import app.badgecheck.domain.Absence
import app.badgecheck.domain.AppSettings
import app.badgecheck.domain.BadgeAction
import app.badgecheck.domain.DayButton
import app.badgecheck.domain.DayView
import app.badgecheck.domain.Mood
import app.badgecheck.domain.Workday
import app.badgecheck.domain.alertOngoing
import app.badgecheck.domain.arrivalToConfirm
import app.badgecheck.domain.confirmedLate
import app.badgecheck.domain.dayView
import app.badgecheck.domain.isFree
import app.badgecheck.domain.missingDays
import app.badgecheck.domain.monday
import app.badgecheck.domain.text
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

internal val DATE = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ITALIAN)

internal fun String.capitalized() = replaceFirstChar { it.titlecase(Locale.ITALIAN) }

/** Maximum content width; from [TWO_COLUMNS] up the week sits alongside. */
internal val TODAY_COLUMN = 840.dp
internal val TWO_COLUMNS = 640.dp

/** Tells "still reading" from "nothing recorded", so the wrong buttons do not flash by. */
private class Loaded(val workday: Workday?)

@Composable
fun TodayScreen(mood: Mood?, time: LocalDateTime, nuggetInFlight: Boolean, onEditDay: (LocalDate) -> Unit, onCollection: () -> Unit, onGuide: () -> Unit) {
    val app = LocalContext.current.badgeApp
    val now by app.timeClock.now.collectAsStateWithLifecycle()
    val today = now.toLocalDate()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        app.timeClock.refreshNow()
        app.scope.launch {
            app.timeClock.activatePerimeter()
            app.timeClock.sync()
        }
    }
    val hourBank by app.timeClock.hourBank.collectAsStateWithLifecycle(null)
    val loadedToday by produceState<Loaded?>(null, today) {
        value = null
        app.timeClock.observe(today).collect { value = Loaded(it) }
    }

    val week by remember(today) { app.timeClock.week(today) }.collectAsStateWithLifecycle(null)
    val prefs by app.settings.flow.collectAsStateWithLifecycle(null)
    val glasses by remember(today) { app.water.observe(today) }.collectAsStateWithLifecycle(null)
    val reminder by app.settings.waterReminder.collectAsStateWithLifecycle(WaterReminder())
    val firstDay by app.timeClock.firstDay.collectAsStateWithLifecycle(null)
    val absences by produceState<Map<LocalDate, Absence>?>(null, today, prefs, now) {
        prefs?.let { value = app.timeClock.absences(today.monday, today, it) }
    }

    val todayPane: @Composable (Modifier) -> Unit = { space ->
        Column(space, Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    today.format(DATE).capitalized(),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                NuggetButton(today, nuggetInFlight, onCollection)
            }
            PermissionsNotice(onGuide)
            NewsNotice()
            loadedToday?.let { loaded ->
                DayStatus(
                    loaded.workday,
                    now,
                    time,
                    leisure = mood?.leisure == true,
                    prefs = prefs ?: AppSettings(),
                    onButton = { action -> app.scope.launch { app.timeClock.record(action) } },
                    onEditDay = { onEditDay(today) },
                    onDelete = { g -> app.scope.launch { app.timeClock.delete(g) } },
                )
            }
        }
    }
    val summaries: @Composable (Modifier) -> Unit = { space ->
        Column(space, Arrangement.spacedBy(12.dp)) {
            val drunk = glasses
            prefs?.takeIf { it.water || !drunk.isNullOrEmpty() }?.let { settings ->
                if (drunk != null) {
                    // While the day loads nobody knows yet whether its button will be the filled one.
                    val dayCalls = loadedToday?.let { dayView(it.workday, now, prefs ?: AppSettings()).calls(mood?.leisure == true) } ?: true
                    WaterSection(
                        drunk.size, settings.waterGoal, nextGlass(drunk, reminder, now, settings, settings.isFree(loadedToday?.workday, now.toLocalDate())), now, mayCall = !dayCalls,
                        onDrink = { app.scope.launch { app.water.drink(fromApp = true) } },
                        onUndo = { app.scope.launch { app.water.undo() } },
                    )
                }
            }
            week?.let { days ->
                val missing = prefs?.let { settings ->
                    absences?.let { missingDays(today.monday, today, days.map { it.date }.toSet(), it, firstDay, today, settings) }
                }.orEmpty()
                WeekSection(days, missing, prefs, now, onEditDay)
            }
            hourBank?.let { HourBankSection(it, onEditDay) }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize(), Alignment.TopCenter) {
        val sideBySide = maxWidth >= TWO_COLUMNS
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp, 12.dp, 24.dp, 24.dp),
            Arrangement.spacedBy(20.dp),
            Alignment.CenterHorizontally,
        ) {
            if (sideBySide) {
                Row(Modifier.widthIn(max = TODAY_COLUMN - 48.dp), Arrangement.spacedBy(32.dp)) {
                    todayPane(Modifier.weight(1f))
                    summaries(Modifier.weight(1f))
                }
            } else {
                todayPane(Modifier.fillMaxWidth())
                summaries(Modifier.fillMaxWidth())
            }
        }
    }
}

/** The clock-out time is what people open the app for: it is the only thing in pink. */
@Composable
private fun withAccent(text: String, time: String?): AnnotatedString = buildAnnotatedString {
    append(text)
    val start = time?.let(text::lastIndexOf) ?: -1
    if (start >= 0) addStyle(SpanStyle(MaterialTheme.colorScheme.accent), start, start + time!!.length)
}

/** Whether the first button of the day is the filled one. As in the widget: until it is time to leave, or on a day off, none should call for attention. */
private fun DayView.calls(leisure: Boolean): Boolean =
    !leisure && !dayOff && (alert || buttons.firstOrNull { it.action.snoozeMinutes == null }?.action.let { it != null && it != BadgeAction.CLOCK_OUT })

@Composable
private fun DayStatus(
    workday: Workday?,
    now: LocalDateTime,
    time: LocalDateTime,
    leisure: Boolean,
    prefs: AppSettings,
    onButton: (BadgeAction) -> Unit,
    onEditDay: () -> Unit,
    onDelete: (Workday) -> Unit,
) {
    var askConfirmation by rememberSaveable { mutableStateOf(false) }
    val dayView = dayView(workday, now, prefs)

    val typography = MaterialTheme.typography
    // While the day is open the expected clock-out matters; otherwise, alert included, the title does.
    val showsExit = workday?.isOpen == true && !workday.alertOngoing(now)
    Text(dayView.title, Modifier.asHeading(), style = if (showsExit) typography.headlineSmall else typography.displaySmall)
    dayView.detail?.let {
        val end = workday?.takeIf { g -> g.isOpen }?.expectedEnd?.toLocalTime()?.text()
        Text(withAccent(it, end), style = if (showsExit) typography.displaySmall else typography.headlineSmall)
    }
    if (workday?.isOpen == true) DayProgress(workday, time)
    val (snoozeButtons, usualButtons) = dayView.buttons.partition { it.action.snoozeMinutes != null }
    // Confirming late would move the clock-in, and the clock-out with it: which time counts has to be a choice.
    val arrival = workday?.arrivalToConfirm(time)?.takeIf { usualButtons.any { it.action == BadgeAction.CLOCK_IN } }
    val mainButtons = if (arrival == null) usualButtons else listOf(
        DayButton("Entrata alle ${arrival.text()}", BadgeAction.USE_ARRIVAL),
        DayButton("Entrata adesso, ${time.toLocalTime().text()}", BadgeAction.CLOCK_IN),
    )
    mainButtons.forEachIndexed { index, button ->
        val width = Modifier.fillMaxWidth()
        if (index == 0 && dayView.calls(leisure)) {
            PrimaryButton(button.label, width) { onButton(button.action) }
        } else {
            SecondaryButton(button.label, width) { onButton(button.action) }
        }
    }

    if (snoozeButtons.isNotEmpty()) {
        Text("Ricordamelo tra", Modifier.clearAndSetSemantics {}, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            snoozeButtons.forEach { button ->
                val minutes = button.action.snoozeMinutes!!
                val (short, full) = if (minutes == 60L) "1 ora" to "1 ora" else "$minutes min" to "$minutes minuti"
                SecondaryButton(short, Modifier.weight(1f).semantics { contentDescription = "Ricordamelo tra $full" }, tight = true) { onButton(button.action) }
            }
        }
    }

    // Undoing is a fallback: it sits among the small controls, and only here, not in the widget.
    FlowRow(Modifier.fillMaxWidth(), Arrangement.Center) {
        TextButton(onEditDay) { Text(if (workday == null) "Inserisci gli orari a mano" else "Correggi gli orari") }
        // Whoever confirmed from the widget or the notification had no choice: here it can still be made.
        if (workday?.confirmedLate == true) {
            TextButton({ onButton(BadgeAction.USE_ARRIVAL) }) { Text("Usa l’arrivo, ${workday.arrival!!.text()}") }
        }
        if (workday?.clockOut != null) TextButton({ onButton(BadgeAction.UNDO_CLOCK_OUT) }) { Text("Annulla uscita") }
        if (workday?.isOpen == true) TextButton({ askConfirmation = true }) { Text("Annulla entrata") }
    }

    if (askConfirmation && workday?.isOpen == true) {
        AlertDialog(
            onDismissRequest = { askConfirmation = false },
            title = { Text("Annullare l’entrata?") },
            text = { Text("L’orario di oggi viene cancellato e la giornata riparte da zero.") },
            confirmButton = {
                TextButton({ askConfirmation = false; onDelete(workday) }) { Text("Annulla entrata") }
            },
            dismissButton = { TextButton({ askConfirmation = false }) { Text("Tieni") } },
        )
    }
}
