package app.badgecheck.data

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.badgecheck.domain.AppSettings
import app.badgecheck.domain.Decoration
import app.badgecheck.domain.LavaColor
import app.badgecheck.domain.MascotColor
import app.badgecheck.domain.MascotForm
import app.badgecheck.domain.MascotLook
import app.badgecheck.domain.MascotMark
import app.badgecheck.domain.Office
import app.badgecheck.domain.Pastime
import app.badgecheck.domain.Side
import app.badgecheck.domain.WATER_GOALS
import app.badgecheck.domain.WaterReminder
import app.badgecheck.domain.firstMascot
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.MonthDay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** File and keys keep their original Italian names, so the settings already saved on phones stay readable. */
private val Context.dataStore by preferencesDataStore("impostazioni")
private val DURATION = intPreferencesKey("durata")
private val DURATION_BY_DAY = booleanPreferencesKey("durata_per_giorno")
/** One "FRIDAY=300" for each day that differs. */
private val DURATIONS = stringSetPreferencesKey("durate_giorni")
private val HEADS_UP = booleanPreferencesKey("preavviso")
private val LEAD_MINUTES = intPreferencesKey("anticipo")
private val LATITUDE = doublePreferencesKey("latitudine")
private val LONGITUDE = doublePreferencesKey("longitudine")
private val RADIUS = intPreferencesKey("raggio")
private val WORKING_DAYS = stringSetPreferencesKey("giorni")
/** Like "--12-07". */
private val PATRON = stringPreferencesKey("patrono")
private val MORNING_QUESTION = booleanPreferencesKey("domanda_mattina")
private val MORNING_TIME = stringPreferencesKey("ora_mattina")
private val LUNCH = booleanPreferencesKey("pranzo")
private val LUNCH_START = stringPreferencesKey("pranzo_inizio")
private val LUNCH_END = stringPreferencesKey("pranzo_fine")
/** Like "TERRACOTTA STRIPES". */
private val MASCOT = stringPreferencesKey("mascotte")
private val OWNED = stringSetPreferencesKey("oggetti")
private val HIDDEN = stringSetPreferencesKey("oggetti_nascosti")
private val PASTIMES = stringSetPreferencesKey("passatempi")
private val PASTIMES_AWAY = stringSetPreferencesKey("passatempi_via")
private val LAVA_COLOR = stringPreferencesKey("lava_colore")
private val WATER = booleanPreferencesKey("acqua")
private val WATER_GOAL = intPreferencesKey("acqua_obiettivo")
private val WATER_START = stringPreferencesKey("acqua_inizio")
private val WATER_END = stringPreferencesKey("acqua_fine")
private val WATER_ASKED = stringPreferencesKey("acqua_chiesto")
private val WATER_SNOOZED = stringPreferencesKey("acqua_rimandato")
private val BREAK_ROOM = stringPreferencesKey("area_caffe")
private val CALENDAR = longPreferencesKey("calendario")
private val CALENDAR_KEY = stringPreferencesKey("calendario_chiave")
private val ARRIVAL = stringPreferencesKey("arrivo_in_attesa")

class SettingsStore(private val context: Context) {
    val flow: Flow<AppSettings> = context.dataStore.data.map(::settings)

    suspend fun read(): AppSettings = flow.first()

    /** Reads and writes in one go, so two quick taps cannot overwrite each other. */
    suspend fun edit(edit: (AppSettings) -> AppSettings): AppSettings {
        val saved = context.dataStore.edit { preferences ->
            val updatedSettings = edit(settings(preferences))
            preferences[DURATION] = updatedSettings.duration
            preferences[DURATION_BY_DAY] = updatedSettings.durationByDay
            preferences[DURATIONS] = updatedSettings.durations.map { (day, minutes) -> "$day=$minutes" }.toSet()
            preferences[HEADS_UP] = updatedSettings.headsUp
            preferences[LEAD_MINUTES] = updatedSettings.leadMinutes
            preferences.put(LATITUDE, updatedSettings.office?.latitude)
            preferences.put(LONGITUDE, updatedSettings.office?.longitude)
            preferences[RADIUS] = updatedSettings.radius
            preferences[WORKING_DAYS] = updatedSettings.workingDays.map { it.name }.toSet()
            preferences.put(PATRON, updatedSettings.patron?.toString())
            preferences[MORNING_QUESTION] = updatedSettings.morningQuestion
            preferences[MORNING_TIME] = updatedSettings.morningTime.toString()
            preferences[LUNCH] = updatedSettings.lunch
            preferences[LUNCH_START] = updatedSettings.lunchStart.toString()
            preferences[LUNCH_END] = updatedSettings.lunchEnd.toString()
            preferences.put(MASCOT, updatedSettings.mascot?.stored)
            preferences[OWNED] = updatedSettings.owned.map { it.name }.toSet()
            preferences[HIDDEN] = updatedSettings.hidden.map { it.name }.toSet()
            preferences[PASTIMES] = updatedSettings.pastimes.map { it.name }.toSet()
            preferences[PASTIMES_AWAY] = updatedSettings.pastimesAway.map { it.name }.toSet()
            preferences[LAVA_COLOR] = updatedSettings.lavaColor.name
            preferences[WATER] = updatedSettings.water
            preferences[WATER_GOAL] = updatedSettings.waterGoal
            preferences[WATER_START] = updatedSettings.waterStart.toString()
            preferences[WATER_END] = updatedSettings.waterEnd.toString()
            preferences[BREAK_ROOM] = updatedSettings.breakRoom.name
            preferences.put(CALENDAR, updatedSettings.calendar)
            preferences.put(CALENDAR_KEY, updatedSettings.calendarKey)
        }
        return settings(saved)
    }

    /** Draws the mascot at the very first start. Any setting already saved, or [hasHistory], means the app was in use before. */
    suspend fun assignMascot(hasHistory: Boolean) {
        context.dataStore.edit { preferences ->
            if (preferences[MASCOT]?.let(::mascot) == null) {
                preferences[MASCOT] = firstMascot(alreadyInUse = hasHistory || preferences.asMap().isNotEmpty()).stored
            }
        }
    }

    suspend fun readArrival(): LocalDateTime? =
        context.dataStore.data.first()[ARRIVAL]?.let(LocalDateTime::parse)

    suspend fun saveArrival(arrival: LocalDateTime?) {
        context.dataStore.edit { it.put(ARRIVAL, arrival?.toString()) }
    }

    val waterReminder: Flow<WaterReminder> = context.dataStore.data.map {
        WaterReminder(it[WATER_ASKED]?.let(LocalDateTime::parse), it[WATER_SNOOZED]?.let(LocalDateTime::parse))
    }

    suspend fun readWater(): WaterReminder = waterReminder.first()

    suspend fun saveWater(reminder: WaterReminder) {
        context.dataStore.edit {
            it.put(WATER_ASKED, reminder.asked?.toString())
            it.put(WATER_SNOOZED, reminder.snoozedUntil?.toString())
        }
    }
}

/** The classic shape is left out, as it was before the others came. */
internal val MascotLook.stored: String get() = if (form == MascotForm.CLASSIC) "$color $mark" else "$color $mark $form"

/** Null if it comes from a newer version that has more of them. */
internal fun mascot(stored: String): MascotLook? {
    val parts = stored.split(' ')
    val form = if (parts.size < 3) MascotForm.CLASSIC else MascotForm.entries.find { it.name == parts[2] } ?: return null
    val color = form.colors.find { it.name == parts[0] } ?: return null
    val mark = form.marks.find { it.name == parts.getOrNull(1) } ?: return null
    return MascotLook(color, mark, form)
}

/** Skips those of a newer version. */
private fun decorations(stored: Set<String>?): Set<Decoration> =
    Decoration.entries.filter { it.name in stored.orEmpty() }.toSet()

private fun pastimes(stored: Set<String>?): Set<Pastime> =
    Pastime.entries.filter { it.name in stored.orEmpty() }.toSet()

private fun settings(preferences: Preferences): AppSettings {
    val defaults = AppSettings()
    val latitude = preferences[LATITUDE]
    val longitude = preferences[LONGITUDE]
    return AppSettings(
        duration = preferences[DURATION] ?: defaults.duration,
        durationByDay = preferences[DURATION_BY_DAY] ?: defaults.durationByDay,
        durations = preferences[DURATIONS]?.associate {
            DayOfWeek.valueOf(it.substringBefore('=')) to it.substringAfter('=').toInt()
        } ?: defaults.durations,
        headsUp = preferences[HEADS_UP] ?: defaults.headsUp,
        leadMinutes = preferences[LEAD_MINUTES] ?: defaults.leadMinutes,
        office = if (latitude != null && longitude != null) Office(latitude, longitude) else null,
        radius = preferences[RADIUS] ?: defaults.radius,
        workingDays = preferences[WORKING_DAYS]?.map(DayOfWeek::valueOf)?.toSet() ?: defaults.workingDays,
        patron = preferences[PATRON]?.let { runCatching { MonthDay.parse(it) }.getOrNull() },
        morningQuestion = preferences[MORNING_QUESTION] ?: defaults.morningQuestion,
        morningTime = preferences[MORNING_TIME]?.let(LocalTime::parse) ?: defaults.morningTime,
        lunch = preferences[LUNCH] ?: defaults.lunch,
        lunchStart = preferences[LUNCH_START]?.let(LocalTime::parse) ?: defaults.lunchStart,
        lunchEnd = preferences[LUNCH_END]?.let(LocalTime::parse) ?: defaults.lunchEnd,
        mascot = preferences[MASCOT]?.let(::mascot),
        owned = decorations(preferences[OWNED]),
        hidden = decorations(preferences[HIDDEN]),
        pastimes = pastimes(preferences[PASTIMES]),
        pastimesAway = pastimes(preferences[PASTIMES_AWAY]),
        lavaColor = LavaColor.entries.find { it.name == preferences[LAVA_COLOR] } ?: defaults.lavaColor,
        water = preferences[WATER] ?: defaults.water,
        waterGoal = preferences[WATER_GOAL]?.takeIf { it in WATER_GOALS } ?: defaults.waterGoal,
        waterStart = preferences[WATER_START]?.let(LocalTime::parse) ?: defaults.waterStart,
        waterEnd = preferences[WATER_END]?.let(LocalTime::parse) ?: defaults.waterEnd,
        breakRoom = Side.entries.find { it.name == preferences[BREAK_ROOM] } ?: defaults.breakRoom,
        calendar = preferences[CALENDAR],
        calendarKey = preferences[CALENDAR_KEY],
    )
}

private fun <T> MutablePreferences.put(key: Preferences.Key<T>, value: T?) {
    if (value == null) remove(key) else set(key, value)
}
