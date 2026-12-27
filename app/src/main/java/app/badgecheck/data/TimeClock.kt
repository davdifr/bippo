package app.badgecheck.data

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.room.withTransaction
import app.badgecheck.alerts.Alerts
import app.badgecheck.domain.Absence
import app.badgecheck.domain.AlertType
import app.badgecheck.domain.AppSettings
import app.badgecheck.domain.BadgeAction
import app.badgecheck.domain.DWELL_MINUTES
import app.badgecheck.domain.DayEdit
import app.badgecheck.domain.Decoration
import app.badgecheck.domain.HourBank
import app.badgecheck.domain.Mine
import app.badgecheck.domain.Mood
import app.badgecheck.domain.PARTY_SECONDS
import app.badgecheck.domain.Pastime
import app.badgecheck.domain.Perimeter
import app.badgecheck.domain.WorkMode
import app.badgecheck.domain.Workday
import app.badgecheck.domain.absence
import app.badgecheck.domain.alertOngoing
import app.badgecheck.domain.absences
import app.badgecheck.domain.applyAction
import app.badgecheck.domain.applyEdit
import app.badgecheck.domain.applyPerimeter
import app.badgecheck.domain.clockOutBackdated
import app.badgecheck.domain.confirmedLate
import app.badgecheck.domain.currentAlert
import app.badgecheck.domain.estimatedClosing
import app.badgecheck.domain.buy
import app.badgecheck.domain.hourBank
import app.badgecheck.domain.mine
import app.badgecheck.domain.monday
import app.badgecheck.domain.mood
import app.badgecheck.domain.nextAlarm
import app.badgecheck.domain.nextMoodChange
import app.badgecheck.domain.questionTime
import app.badgecheck.domain.selectedCalendar
import app.badgecheck.domain.withLeave
import app.badgecheck.office.OfficeGeofence
import app.badgecheck.widget.BadgeWidget
import app.badgecheck.widget.CoffeeWidget
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** How far back the calendar is checked again for hours of leave. */
private const val RECHECKED_DAYS = 31L

/** The only place that writes to the history: every change brings widget, notifications and alarm back in sync. */
class TimeClock(
    private val context: Context,
    private val db: BadgeDatabase,
    private val settings: SettingsStore,
    private val calendar: CalendarReader,
    private val alerts: Alerts,
    private val geofence: OfficeGeofence,
    private val water: WaterBreak,
    private val scope: CoroutineScope,
) {
    /** Keeps two syncs at once from leaving the older alarm in place. */
    private val mutex = Mutex()
    private val _now = MutableStateFlow(LocalDateTime.now())

    /**
     * Time of the last update. It is observable because a widget session that is still active does not
     * redraw on updateAll alone: some state has to change.
     */
    val now: StateFlow<LocalDateTime> = _now.asStateFlow()

    private val _party = MutableStateFlow(false)
    private var partyJob: Job? = null

    /** True for a few seconds after clocking out. It is not saved: whoever comes back later finds the mascot already at leisure. */
    val party: StateFlow<Boolean> = _party.asStateFlow()

    private fun celebrate() {
        partyJob?.cancel()
        _party.value = true
        partyJob = scope.launch {
            delay(PARTY_SECONDS * 1000)
            _party.value = false
            sync()
        }
    }

    fun refreshNow() {
        _now.value = LocalDateTime.now()
    }

    fun observe(date: LocalDate): Flow<Workday?> = db.workdays().observe(date)

    fun observe(from: LocalDate, until: LocalDate): Flow<List<Workday>> = db.workdays().observe(from, until)

    /** Monday to Sunday of the week containing [date]. */
    fun week(date: LocalDate): Flow<List<Workday>> = observe(date.monday, date.monday.plusDays(6))

    /** The extra hours built up so far, updated on every change to the history. */
    val hourBank: Flow<HourBank> = db.workdays().all().map(::hourBank)

    /** The first day on record, null if there is none yet. */
    val firstDay: Flow<LocalDate?> = db.workdays().all().map { days -> days.minOfOrNull { it.date } }

    /** The nuggets found up to [today]. */
    fun mine(today: LocalDate): Flow<Mine> = combine(db.workdays().all(), db.glasses().all()) { days, glasses -> mine(days, today, glasses) }

    /** Only the app shows them: the widget does not need to know. */
    suspend fun buy(decoration: Decoration) {
        val mined = mine(LocalDate.now()).first().nuggets
        settings.edit { it.buy(decoration, mined) }
    }

    /** The widget shows these: it may change pastime right away. */
    suspend fun buy(pastime: Pastime) {
        val mined = mine(LocalDate.now()).first().nuggets
        updateSettings { it.buy(pastime, mined) }
    }

    /** Put away, a pastime leaves the rotation; taken out, it comes back. */
    suspend fun putAway(pastime: Pastime, away: Boolean) =
        updateSettings { it.copy(pastimesAway = if (away) it.pastimesAway + pastime else it.pastimesAway - pastime) }

    /** Vacation and leave from the selected calendar, including days still to come. */
    suspend fun absences(from: LocalDate, until: LocalDate, prefs: AppSettings): Map<LocalDate, Absence> =
        calendarId(prefs)?.let { absences(calendar.events(it, from, until), prefs) }.orEmpty()

    /** Ties the settings to the right calendar: needed for old selections and after a restore. */
    private suspend fun calendarId(prefs: AppSettings): Long? {
        if (prefs.calendar == null) return null
        val match = selectedCalendar(prefs, calendar.calendars()) ?: return null
        if (match.id != prefs.calendar || match.key != prefs.calendarKey) {
            settings.edit {
                // The user may have picked another one in the meantime.
                if (it.calendar != prefs.calendar) it else it.copy(calendar = match.id, calendarKey = match.key)
            }
        }
        return match.id
    }

    suspend fun record(action: BadgeAction) {
        val now = LocalDateTime.now()
        val prefs = settings.read()
        val today = now.toLocalDate()
        val leave = leaveOn(today, prefs)
        val updated = db.withTransaction {
            applyAction(action, db.workdays().read(today), now, prefs.durationOn(today) - leave, leave, prefs.isWorkingDay(today))
                ?.also {
                    // Before saving, or for an instant the mascot would already be at leisure.
                    if (action == BadgeAction.CLOCK_OUT && !it.clockOutBackdated(now)) celebrate()
                    db.workdays().save(it)
                }
        }
        when {
            updated == null -> Unit
            action == BadgeAction.CLOCK_OUT && updated.clockOutBackdated(now) -> alerts.showOfficeExit(updated)
            action == BadgeAction.CLOCK_IN && updated.confirmedLate -> alerts.showLateClockIn(updated)
            else -> alerts.cancelLate()
        }
        // Even if nothing changed: the tap may come from a widget that was out of date.
        sync()
    }

    suspend fun onPerimeter(event: Perimeter) {
        val now = LocalDateTime.now()
        val today = now.toLocalDate()
        val prefs = settings.read()
        // Between entering and dwelling the arrival time is kept aside: it could be someone just passing by.
        val pendingArrival = settings.readArrival()?.takeIf { it.toLocalDate() == today }
        when (event) {
            Perimeter.ENTERED -> if (pendingArrival == null) settings.saveArrival(now)
            Perimeter.EXITED -> settings.saveArrival(null)
            Perimeter.DWELLED -> Unit
        }
        val arrival = pendingArrival ?: maxOf(now.minusMinutes(DWELL_MINUTES), today.atStartOfDay())
        val leave = leaveOn(today, prefs)
        sync() // Records any vacation first, which makes the arrival irrelevant.
        val justArrived = db.withTransaction {
            val before = db.workdays().read(today)
            val after = applyPerimeter(event, before, now, arrival, prefs.isWorkingDay(today), prefs.durationOn(today) - leave, leave)
            when {
                after == before -> Unit
                after == null -> db.workdays().delete(before!!)
                else -> db.workdays().save(after)
            }
            after?.arrival != null && before?.arrival == null
        }
        sync { type ->
            when (event) {
                Perimeter.ENTERED -> false
                Perimeter.DWELLED -> type == AlertType.ARRIVAL && justArrived
                Perimeter.EXITED -> type == AlertType.AWAY || type == AlertType.CLOCK_OUT
            }
        }
        if (event == Perimeter.DWELLED) settings.saveArrival(null)
    }

    /** Times entered by hand, even for a day that was never recorded. */
    suspend fun edit(date: LocalDate, edit: DayEdit) {
        val prefs = settings.read()
        val leave = leaveOn(date, prefs)
        db.withTransaction {
            db.workdays().save(
                applyEdit(edit, db.workdays().read(date), date, prefs.durationOn(date) - leave, leave, prefs.isWorkingDay(date)),
            )
        }
        alerts.cancelLate()
        sync()
    }

    /** Removes the day from the history. */
    suspend fun delete(workday: Workday) {
        db.workdays().delete(workday)
        alerts.cancelLate()
        sync()
    }

    suspend fun updateSettings(edit: (AppSettings) -> AppSettings) {
        val before = settings.read()
        val after = settings.edit(edit)
        if (before.office != after.office || before.radius != after.radius) geofence.activate(after)
        if (after.water && !before.water) water.onTurnedOn(after)
        sync()
    }

    /** Only has an effect the first time: from then on the mascot stays the same. */
    suspend fun assignMascot() = settings.assignMascot(hasHistory = db.workdays().all().first().isNotEmpty())

    suspend fun activatePerimeter() = geofence.activate(settings.read())

    /** In the morning and after every reboot: the midnight alarm goes through here. */
    suspend fun onAlarm() {
        activatePerimeter()
        sync { true }
    }

    /**
     * Brings everything in line with data and time: closes forgotten days, records vacation from the
     * calendar, removes outdated notifications, schedules the next alarm and redraws the widget.
     * [show] decides whether the alert due now should ring.
     */
    suspend fun sync(show: (AlertType) -> Boolean = { false }) = mutex.withLock {
        val now = LocalDateTime.now()
        val today = now.toLocalDate()
        val saved = settings.read()
        val start = today.minusDays(RECHECKED_DAYS)
        // Null if the calendar cannot be read: the hours of leave already recorded then stay.
        val events = calendarId(saved)?.let { calendar.events(it, start, today) }
        val prefs = saved.copy(morningTime = questionTime(events?.get(today).orEmpty(), saved))
        val vacation = events?.get(today)?.let { absence(it, prefs.durationOn(today)) }?.takeIf { it.minutes == null && prefs.isWorkingDay(today) }
        val workday = db.withTransaction {
            val dao = db.workdays()
            // Leave added, moved or removed after clocking in counts just the same.
            if (events != null) {
                dao.read(start, today).forEach { before ->
                    val after = before.withLeave(events[before.date].orEmpty())
                    if (after != before) dao.save(after)
                }
            }
            dao.leftOpen(today).forEach { dao.save(estimatedClosing(it)) }
            dao.read(today) ?: vacation?.let {
                Workday(today, WorkMode.ABSENT, expectedMinutes = prefs.durationOn(today), note = it.reason)
                    .also { absent -> dao.save(absent) }
            }
        }
        val alert = currentAlert(workday, now, prefs)
        alerts.cancelAllExcept(alert)
        if (alert != null && show(alert)) alerts.show(workday, alert, arrivalActive = !geofence.isBroken(prefs))
        alerts.schedule(nextAlarm(workday, now, prefs))
        val mood = mood(workday, now, prefs, party.value)
        // The party also ends on its own: the alarm is for when Android has closed the app in the meantime.
        alerts.scheduleMood(nextMoodChange(now, mood, prefs), onTime = mood == Mood.PARTY)
        water.sync(prefs, busy = workday?.alertOngoing(now) == true)
        refreshNow()
        BadgeWidget().updateAll(context)
        CoffeeWidget().updateAll(context)
    }

    private suspend fun absenceOn(date: LocalDate, prefs: AppSettings): Absence? =
        calendarId(prefs)?.let { absence(calendar.events(it, date), prefs.durationOn(date)) }

    /** Minutes of leave in the calendar, to be taken off the expected duration. */
    private suspend fun leaveOn(date: LocalDate, prefs: AppSettings): Int = absenceOn(date, prefs)?.minutes ?: 0
}
