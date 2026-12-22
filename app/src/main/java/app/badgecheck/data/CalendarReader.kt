package app.badgecheck.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Instances
import app.badgecheck.domain.CalendarEvent
import app.badgecheck.domain.PhoneCalendar
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.JulianFields
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Reads the calendars already synced on the phone. Returns empty lists without the permission. */
class CalendarReader(private val context: Context) {
    val permission: Boolean
        get() = context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    suspend fun calendars(): List<PhoneCalendar> = withContext(Dispatchers.IO) {
        if (!permission) return@withContext emptyList()
        val projection = arrayOf(Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.ACCOUNT_NAME)
        buildList {
            context.contentResolver.query(Calendars.CONTENT_URI, projection, null, null, Calendars.CALENDAR_DISPLAY_NAME)
                ?.use { while (it.moveToNext()) add(PhoneCalendar(it.getLong(0), it.getString(1).orEmpty(), it.getString(2).orEmpty())) }
        }
    }

    suspend fun events(calendar: Long, date: LocalDate): List<CalendarEvent> =
        events(calendar, date, date)[date].orEmpty()

    /** The events day by day, both ends included: a long one shows up on every day it touches. */
    suspend fun events(calendar: Long, from: LocalDate, until: LocalDate): Map<LocalDate, List<CalendarEvent>> =
        withContext(Dispatchers.IO) {
            if (!permission) return@withContext emptyMap()
            // By day and not by instant: all-day events are stored in UTC.
            val uri = Instances.CONTENT_BY_DAY_URI.buildUpon()
                .appendPath("${from.getLong(JulianFields.JULIAN_DAY)}")
                .appendPath("${until.getLong(JulianFields.JULIAN_DAY)}")
                .build()
            val projection = arrayOf(
                Instances.TITLE, Instances.ALL_DAY, Instances.BEGIN, Instances.END,
                Instances.START_DAY, Instances.END_DAY,
            )
            val events = mutableMapOf<LocalDate, MutableList<CalendarEvent>>()
            context.contentResolver.query(uri, projection, "${Instances.CALENDAR_ID} = ?", arrayOf("$calendar"), null)
                ?.use {
                    while (it.moveToNext()) {
                        val title = it.getString(0) ?: continue
                        var day = maxOf(day(it.getLong(4)), from)
                        val last = minOf(day(it.getLong(5)), until)
                        while (!day.isAfter(last)) {
                            val event = if (it.getInt(1) == 1) {
                                CalendarEvent(title, null)
                            } else {
                                portionOf(day, title, it.getLong(2), it.getLong(3))
                            }
                            if (event != null) events.getOrPut(day) { mutableListOf() } += event
                            day = day.plusDays(1)
                        }
                    }
                }
            events
        }

    private fun day(julianDay: Long): LocalDate = LocalDate.ofEpochDay(0).with(JulianFields.JULIAN_DAY, julianDay)

    /** The part of a timed event that falls on [day], null if it does not touch it. */
    private fun portionOf(day: LocalDate, title: String, start: Long, end: Long): CalendarEvent? {
        fun midnight(date: LocalDate) = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val since = maxOf(start, midnight(day))
        val minutes = ((minOf(end, midnight(day.plusDays(1))) - since) / 60_000).toInt()
        if (minutes <= 0) return null
        val time = Instant.ofEpochMilli(since).atZone(ZoneId.systemDefault()).toLocalTime()
        return CalendarEvent(title, minutes, time.toSecondOfDay() / 60)
    }
}
