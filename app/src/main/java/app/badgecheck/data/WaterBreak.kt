package app.badgecheck.data

import android.content.Context
import androidx.glance.appwidget.updateAll
import app.badgecheck.alerts.Alerts
import app.badgecheck.domain.AppSettings
import app.badgecheck.domain.Break
import app.badgecheck.domain.BreakStep
import app.badgecheck.domain.Glass
import app.badgecheck.domain.Trip
import app.badgecheck.domain.WAIT_MINUTES
import app.badgecheck.domain.WATER_LATER_MINUTES
import app.badgecheck.domain.WaterReminder
import app.badgecheck.domain.at
import app.badgecheck.domain.isFree
import app.badgecheck.domain.isWaiting
import app.badgecheck.domain.nextDrink
import app.badgecheck.domain.waterInterval
import app.badgecheck.widget.BadgeWidget
import app.badgecheck.widget.CoffeeWidget
import app.badgecheck.widget.hasBreakRoom
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** While it is time to clock out the mascot stays at its desk: the reminder tries again after this long. */
private const val BUSY_MINUTES = 15L

/** Long enough for any trip to be over. */
private const val CHECK_MINUTES = 1L

/** Two taps this close on a widget or a notification are one glass. */
private const val DOUBLE_TAP_SECONDS = 3L

/**
 * The glasses of water: the only place that writes them, and that takes the mascot from one widget to the other and back.
 * What matters is saved. The trip is not: if Android closes the app halfway, the next sync puts the mascot where it belongs.
 */
class WaterBreak(
    private val context: Context,
    private val glasses: GlassDao,
    private val workdays: WorkdayDao,
    private val settings: SettingsStore,
    private val alerts: Alerts,
    private val scope: CoroutineScope,
) {
    private val mutex = Mutex()
    private val lock = Any()
    private var trip = Trip()
    private var walking = false
    private val _state = MutableStateFlow(Break())

    val state: StateFlow<Break> = _state.asStateFlow()

    fun observe(date: LocalDate): Flow<List<Glass>> = glasses.observe(date)

    /** [fromApp]: there each tap is meant, and can be undone. */
    suspend fun drink(fromApp: Boolean = false) = mutex.withLock {
        val now = LocalDateTime.now()
        val prefs = settings.read()
        val before = glasses.read(now.toLocalDate())
        val last = before.lastOrNull()?.moment
        if (!fromApp && last != null && Duration.between(last, now).abs().seconds < DOUBLE_TAP_SECONDS) return@withLock
        keepWater(prefs, before.size, fromApp)
        glasses.add(Glass(now.truncatedTo(ChronoUnit.SECONDS), prefs.waterGoal))
        alerts.cancelWater()
        move(prefs, Trip::drink, fromApp)
        plan(now, prefs, busy = false)
        redraw()
    }

    /** Takes back the last glass of today. */
    suspend fun undo() = mutex.withLock {
        val now = LocalDateTime.now()
        glasses.read(now.toLocalDate()).lastOrNull()?.let { glasses.delete(it) }
        plan(now, settings.read(), busy = false)
        redraw()
    }

    suspend fun later() = mutex.withLock {
        val now = LocalDateTime.now()
        settings.saveWater(settings.readWater().copy(snoozedUntil = now.plusMinutes(WATER_LATER_MINUTES)))
        alerts.cancelWater()
        plan(now, settings.read(), busy = false)
    }

    /** Just turned on: the first reminder comes after an interval, not while still in the settings. */
    suspend fun onTurnedOn(prefs: AppSettings) = mutex.withLock {
        settings.saveWater(WaterReminder(snoozedUntil = LocalDateTime.now().plus(prefs.waterInterval)))
    }

    /** [busy]: it is time to clock out, and that comes first. */
    suspend fun sync(prefs: AppSettings, busy: Boolean) = mutex.withLock {
        // Read here: with two syncs at once, the second must not be older than what the first saved.
        plan(LocalDateTime.now(), prefs, busy)
    }

    /** Asks if it is time to, sets the next alarm and puts the mascot where it belongs. */
    private suspend fun plan(now: LocalDateTime, prefs: AppSettings, busy: Boolean) {
        val today = glasses.read(now.toLocalDate())
        val reminder = settings.readWater()
        val free = prefs.isFree(workdays.read(now.toLocalDate()), now.toLocalDate())
        val next = nextDrink(today, reminder, now, prefs, free)
        // A day that has just become free takes back what it had asked.
        if (next == null || free) alerts.cancelWater()
        if (next != null && next <= now && !busy) {
            val asked = WaterReminder(asked = now)
            settings.saveWater(asked)
            alerts.showWater(today.size, prefs.waterGoal)
            move(prefs, Trip::call)
            return schedule(now.plusMinutes(WAIT_MINUTES), now)
        }
        val waiting = next != null && !busy && !free && reminder.isWaiting(today, now)
        if (waiting) restore(prefs) else move(prefs, Trip::giveUp)
        val moment = when {
            // Turned off nobody asks, but the break room says when the next glass is: at that time it has to change.
            next == null -> nextDrink(today, reminder, now, prefs.copy(water = true), free)?.let { due ->
                if (due > now) due else now.toLocalDate().atTime(prefs.waterEnd)
            }?.takeIf { it > now && context.hasBreakRoom() }
            next <= now -> now.plusMinutes(BUSY_MINUTES)
            waiting -> minOf(next, reminder.asked!!.plusMinutes(WAIT_MINUTES))
            else -> next
        }
        // Then the reminder is due, or due again once the clocking out is done.
        schedule(moment, now, asks = next != null && moment != null && moment >= next)
    }

    /**
     * During a trip it also comes back soon after: if Android closed the app halfway, the widgets would stay as they were.
     * [asks]: at that [moment] the reminder comes, so the phone has to wake up for it.
     */
    private fun schedule(moment: LocalDateTime?, now: LocalDateTime, asks: Boolean = false) {
        val check = now.plusMinutes(CHECK_MINUTES).takeIf { synchronized(lock) { walking } }
        alerts.scheduleWater(listOfNotNull(moment, check).minOrNull(), asks && (check == null || moment!! <= check))
    }

    /** After the app was closed: it was next to the cooler, and there it is again, without walking. */
    private fun restore(prefs: AppSettings) {
        val room = room(prefs) ?: return
        synchronized(lock) {
            if (walking || trip.step != BreakStep.OFFICE) return
            trip = Trip(BreakStep.WAITING)
            _state.value = Break(BreakStep.WAITING, room)
        }
    }

    /** Without the break room widget the mascot only drinks, at its desk; unless the app is [watching], which shows the room itself. */
    private fun room(prefs: AppSettings, watching: Boolean = false) = prefs.breakRoom.takeIf { watching || context.hasBreakRoom() }

    /** The glass counts right away, but the water of the cooler goes down when the mascot drinks. */
    private fun keepWater(prefs: AppSettings, glasses: Int, watching: Boolean) = synchronized(lock) {
        if (room(prefs, watching) != null && _state.value.glassesBefore == null && BreakStep.DRINKING in trip.drink().ahead) {
            _state.value = _state.value.copy(glassesBefore = glasses)
        }
    }

    private fun move(prefs: AppSettings, request: (Trip) -> Trip, watching: Boolean = false) {
        val room = room(prefs, watching)
        synchronized(lock) {
            val asked = request(trip)
            if (asked == trip) return
            trip = if (room != null || trip.step != BreakStep.OFFICE) asked else when {
                BreakStep.DRINKING in asked.ahead -> Trip(ahead = listOf(BreakStep.DRINKING, BreakStep.OFFICE))
                else -> return
            }
            if (walking) return
            walking = true
            if (trip.step == BreakStep.OFFICE) _state.value = _state.value.copy(breakRoom = room)
        }
        scope.launch { walk() }
    }

    private suspend fun walk() {
        while (true) {
            val step = synchronized(lock) {
                if (trip.ahead.isEmpty()) {
                    walking = false
                    return
                }
                trip = trip.next()
                _state.value = _state.value.at(trip)
                trip.step
            }
            redraw()
            step.seconds(_state.value.breakRoom)?.let { delay(it.seconds) }
        }
    }

    private suspend fun redraw() {
        BadgeWidget().updateAll(context)
        CoffeeWidget().updateAll(context)
    }
}
