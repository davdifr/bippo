package app.badgecheck.ui

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.badgecheck.badgeApp
import app.badgecheck.domain.AppSettings
import kotlinx.coroutines.launch

private fun Context.notificationsEnabled(): Boolean =
    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

fun Context.openAppSettings() =
    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))

private fun Context.alertsOnTime(): Boolean = getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

private fun Context.ignoresBatteryOptimizations(): Boolean =
    getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)

private const val PREFERENCES = "guida"
private const val SEEN = "vista"

/** Left out of the backup on purpose: after a restore the permissions are missing and the guide has to come back. */
fun Context.guideSeen(): Boolean = getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).getBoolean(SEEN, false)

fun Context.markGuideSeen() =
    getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit { putBoolean(SEEN, true) }

/** What keeps alerts from coming through. The arrival only matters if the office is set. */
private fun Context.missingRequirements(prefs: AppSettings): List<String> = buildList {
    if (!notificationsEnabled()) add("Le notifiche sono disattivate: nessun avviso può arrivare.")
    if (badgeApp.geofence.isBroken(prefs)) add("Posizione non disponibile: l’arrivo in sede non viene rilevato.")
    if (!alertsOnTime()) add("Gli avvisi possono arrivare anche un’ora dopo.")
}

/** A number that changes on every return to the app: permissions are granted outside of it. */
@Composable
private fun resumeCount(): Int {
    var round by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { round++ }
    return round
}

/** On Today, only if something is missing. */
@Composable
fun PermissionsNotice(onGuide: () -> Unit) {
    val context = LocalContext.current
    val prefs by context.badgeApp.settings.flow.collectAsStateWithLifecycle(null)
    val round = resumeCount()
    val missingRequirements = remember(round, prefs) { prefs?.let(context::missingRequirements).orEmpty() }
    if (missingRequirements.isEmpty()) return
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(4.dp)) {
            missingRequirements.forEach { Text(it) }
            TextButton(onGuide) { Text("Sistema i permessi") }
        }
    }
}

/** Everything needed for alerts to come through. Opens on its own the first time. */
@Composable
fun GuideScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val app = context.badgeApp
    val prefs by app.settings.flow.collectAsStateWithLifecycle(null)
    val round = resumeCount()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp, 12.dp, 24.dp, 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
            Text("Prepara Bippo", style = MaterialTheme.typography.displaySmall)
            SectionCard { NotificationsStep(round) }
            SectionCard { OnTimeStep(round) }
            SectionCard { BatteryStep(round) }
            prefs?.let { currentPrefs ->
                SectionCard {
                    OfficeSection(currentPrefs) { edit -> app.scope.launch { app.timeClock.updateSettings(edit) } }
                }
            }
            Text(
                "Ferie e PAR dal calendario si attivano nelle Impostazioni. Il widget si aggiunge tenendo premuto sulla Home.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            PrimaryButton("Fine", Modifier.fillMaxWidth(), onClick = onClose)
        }
    }
}

@Composable
private fun NotificationsStep(round: Int) {
    val context = LocalContext.current
    var answers by remember { mutableIntStateOf(0) }
    val request = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        answers++
        // After two refusals Android no longer shows the request.
        if (!granted) {
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
            )
        }
    }
    val granted = remember(round, answers) { context.notificationsEnabled() }
    Step("Notifiche", "Servono per tutti gli avvisi.", granted, "Consenti le notifiche") {
        request.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

@Composable
private fun OnTimeStep(round: Int) {
    val context = LocalContext.current
    val allowed = remember(round) { context.alertsOnTime() }
    Step("Avvisi puntuali", "Senza questo permesso Android può ritardarli anche di un’ora.", allowed, "Consenti gli avvisi puntuali") {
        context.startActivity(
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.fromParts("package", context.packageName, null)),
        )
    }
}

@Composable
private fun BatteryStep(round: Int) {
    val context = LocalContext.current
    val excluded = remember(round) { context.ignoresBatteryOptimizations() }
    Step(
        "Risparmio energetico",
        "Se arrivo e uscita dalla sede sfuggono, apri “Batteria” e scegli “Senza restrizioni”.",
        excluded,
        "Apri le impostazioni di Bippo",
    ) { context.openAppSettings() }
}

@Composable
private fun Step(title: String, explanation: String, done: Boolean, button: String, onButtonClick: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(if (done) "Fatto." else explanation, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!done) SecondaryButton(button, onClick = onButtonClick)
    }
}
