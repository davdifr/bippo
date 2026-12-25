package app.badgecheck

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.provider.Settings
import androidx.room.Room
import app.badgecheck.alerts.Alerts
import app.badgecheck.data.BadgeDatabase
import app.badgecheck.data.CalendarReader
import app.badgecheck.data.SettingsStore
import app.badgecheck.data.TimeClock
import app.badgecheck.data.WaterBreak
import app.badgecheck.office.OfficeGeofence
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class BadgeApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val db by lazy { Room.databaseBuilder(this, BadgeDatabase::class.java, "badgecheck.db").build() }
    private val alerts by lazy { Alerts(this) }

    val water by lazy { WaterBreak(this, db.glasses(), db.workdays(), settings, alerts, scope) }
    val timeClock by lazy { TimeClock(this, db, settings, calendar, alerts, geofence, water, scope) }

    val settings by lazy { SettingsStore(this) }
    val calendar by lazy { CalendarReader(this) }
    val geofence by lazy { OfficeGeofence(this) }

    override fun onCreate() {
        super.onCreate()
        // Also covers a forced stop, which clears the alarms without notice.
        scope.launch {
            timeClock.assignMascot()
            timeClock.sync()
        }
    }
}

val Context.badgeApp: BadgeApp get() = applicationContext as BadgeApp

/** False when animations are turned off system-wide: mascot and sky stay still. */
val Context.animationsEnabled: Boolean
    get() = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f

/** Runs a short piece of [work] off the main thread: Android keeps the process alive until it is done. */
fun BroadcastReceiver.runInBackground(context: Context, work: suspend TimeClock.() -> Unit) {
    val app = context.badgeApp
    val pending = goAsync()
    app.scope.launch {
        try {
            app.timeClock.work()
        } finally {
            pending.finish()
        }
    }
}

/**
 * While backing up or restoring, Android starts the process without [BadgeApp] and may still deliver
 * broadcasts to it. Data must not be touched here, and an error would make the restore fail.
 */
val Context.duringBackup: Boolean get() = applicationContext !is BadgeApp
