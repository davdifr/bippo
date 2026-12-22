package app.badgecheck.office

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.util.Log
import app.badgecheck.alerts.retryAfterBackup
import app.badgecheck.domain.AppSettings
import app.badgecheck.domain.DWELL_MINUTES
import app.badgecheck.domain.Office
import app.badgecheck.domain.Perimeter
import app.badgecheck.duringBackup
import app.badgecheck.runInBackground
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/** What is missing for the arrival to be detected with the app closed. */
enum class OfficeStatus { NO_OFFICE, NO_LOCATION, NO_BACKGROUND, LOCATION_OFF, ACTIVE }

private const val TAG = "Bippo"

/** The office perimeter, handled by Google's location services. */
class OfficeGeofence(private val context: Context) {
    private val client = LocationServices.getGeofencingClient(context)
    private val pendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, GeofenceReceiver::class.java),
        // Mutable because the system adds the event to it; the intent is explicit.
        PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun status(prefs: AppSettings): OfficeStatus = when {
        !isGranted(Manifest.permission.ACCESS_FINE_LOCATION) -> OfficeStatus.NO_LOCATION
        prefs.office == null -> OfficeStatus.NO_OFFICE
        !isGranted(Manifest.permission.ACCESS_BACKGROUND_LOCATION) -> OfficeStatus.NO_BACKGROUND
        !context.getSystemService(LocationManager::class.java).isLocationEnabled -> OfficeStatus.LOCATION_OFF
        else -> OfficeStatus.ACTIVE
    }

    /** The office is set, but something prevents the arrival from being detected. */
    fun isBroken(prefs: AppSettings): Boolean = prefs.office != null && status(prefs) != OfficeStatus.ACTIVE

    /** Can be repeated: it replaces the previous geofence. Has to be done again after every reboot. */
    @SuppressLint("MissingPermission")
    fun activate(prefs: AppSettings) {
        if (status(prefs) != OfficeStatus.ACTIVE) return
        val office = prefs.office!!
        val geofence = Geofence.Builder()
            .setRequestId("sede")
            .setCircularRegion(office.latitude, office.longitude, prefs.radius.toFloat())
            .setExpirationDuration(Geofence.NEVER_EXPIRE)
            .setLoiteringDelay((DWELL_MINUTES * 60_000).toInt())
            .setTransitionTypes(
                Geofence.GEOFENCE_TRANSITION_ENTER or
                    Geofence.GEOFENCE_TRANSITION_DWELL or
                    Geofence.GEOFENCE_TRANSITION_EXIT,
            )
            .build()
        val request = GeofencingRequest.Builder()
            // If we are already at the office when it is activated, the arrival must be detected anyway.
            .setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER or GeofencingRequest.INITIAL_TRIGGER_DWELL)
            .addGeofence(geofence)
            .build()
        client.addGeofences(request, pendingIntent).addOnFailureListener { Log.w(TAG, "Geofence not activated", it) }
    }

    @SuppressLint("MissingPermission")
    suspend fun currentLocation(): Office? = suspendCancellableCoroutine { continuation ->
        LocationServices.getFusedLocationProviderClient(context)
            .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
            .addOnCompleteListener { task ->
                val location = if (task.isSuccessful) task.result else null
                continuation.resume(location?.let { Office(it.latitude, it.longitude) })
            }
    }

    private fun isGranted(permission: String) =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
}

class GeofenceReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (context.duringBackup) return retryAfterBackup(context, intent)
        val event = GeofencingEvent.fromIntent(intent) ?: return
        if (event.hasError()) {
            // Usually location is off: the geofence is activated again at the next chance.
            Log.w(TAG, "Geofence error: ${event.errorCode}")
            return
        }
        val transition = when (event.geofenceTransition) {
            Geofence.GEOFENCE_TRANSITION_ENTER -> Perimeter.ENTERED
            Geofence.GEOFENCE_TRANSITION_DWELL -> Perimeter.DWELLED
            Geofence.GEOFENCE_TRANSITION_EXIT -> Perimeter.EXITED
            else -> return
        }
        runInBackground(context) { onPerimeter(transition) }
    }
}
