package app.badgecheck.ui

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.badgecheck.badgeApp
import app.badgecheck.domain.AppSettings
import app.badgecheck.domain.Office
import app.badgecheck.office.OfficeStatus
import java.util.Locale
import kotlinx.coroutines.launch

private val LOCATION_PERMISSIONS = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

/** Office and permissions, one step at a time: Android does not let you ask for "Always" along with the rest. */
@Composable
fun OfficeSection(prefs: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val app = context.badgeApp
    val scope = rememberCoroutineScope()
    var round by remember { mutableIntStateOf(0) }
    var searching by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var disclosing by rememberSaveable { mutableStateOf(false) }

    fun refresh() {
        round++
        app.scope.launch { app.timeClock.activatePerimeter() }
    }
    // A refusal is respected. After two Android no longer shows the request: the system settings are what is left.
    fun openSettingsIfBlocked(permission: String) {
        if (activity?.shouldShowRequestPermissionRationale(permission) == false) context.openAppSettings()
    }
    val askLocation = rememberLauncherForActivityResult(RequestMultiplePermissions()) { outcome ->
        if (outcome[Manifest.permission.ACCESS_FINE_LOCATION] != true) openSettingsIfBlocked(Manifest.permission.ACCESS_FINE_LOCATION)
        refresh()
    }
    val askBackground = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        if (!granted) openSettingsIfBlocked(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        refresh()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh() }

    fun useLocation() {
        searching = true
        error = null
        scope.launch {
            val office = app.geofence.currentLocation()
            searching = false
            if (office == null) error = "Posizione non trovata. Controlla che sia accesa e riprova." else onUpdate { it.copy(office = office) }
        }
    }

    val status = remember(round, prefs) { app.geofence.status(prefs) }
    if (disclosing) {
        LocationDisclosure(
            onDismiss = { disclosing = false },
            onContinue = {
                disclosing = false
                if (status == OfficeStatus.NO_LOCATION) {
                    askLocation.launch(LOCATION_PERMISSIONS)
                } else {
                    askBackground.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                }
            },
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Arrivo in sede", Modifier.asHeading(), style = MaterialTheme.typography.titleMedium)
        Text(
            when (status) {
                OfficeStatus.NO_LOCATION -> "Serve il permesso per la posizione precisa."
                OfficeStatus.NO_OFFICE -> "Indica dove si trova la sede."
                OfficeStatus.NO_BACKGROUND -> "Scegli “Consenti sempre”: altrimenti l’arrivo non viene rilevato ad app chiusa."
                OfficeStatus.LOCATION_OFF -> "La posizione del telefono è spenta."
                OfficeStatus.ACTIVE -> "Attivo: l’arrivo viene rilevato anche ad app chiusa."
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when (status) {
            // Grey pills, like the other steps of the guide: the filled one is for the action that closes a screen.
            OfficeStatus.NO_LOCATION -> SecondaryButton("Consenti la posizione") { disclosing = true }
            OfficeStatus.NO_BACKGROUND -> SecondaryButton("Consenti sempre") { disclosing = true }
            OfficeStatus.LOCATION_OFF -> SecondaryButton("Accendi la posizione") {
                context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            }
            OfficeStatus.NO_OFFICE, OfficeStatus.ACTIVE -> Unit
        }
        if (status != OfficeStatus.NO_LOCATION) {
            SecondaryButton(
                if (searching) "Ricerca in corso…" else "Sono in sede: usa la posizione attuale",
                active = !searching,
                onClick = ::useLocation,
            )
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        OfficeCoordinates(prefs.office) { office -> onUpdate { it.copy(office = office) } }
        if (prefs.office != null) {
            Stepper("Raggio", "Più ampio se l’arrivo sfugge.", "${prefs.radius} m", prefs.radius, 100..500, 50) { newValue ->
                onUpdate { it.copy(radius = newValue) }
            }
        }
    }
}

/** Google Play requires it before every location request, with this wording: what for, and that it also works with the app closed. */
@Composable
private fun LocationDisclosure(onDismiss: () -> Unit, onContinue: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Uso della posizione") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                Text(
                    "Bippo raccoglie i dati sulla posizione per riconoscere quando arrivi in sede e quando te ne vai, e ricordarti " +
                        "di timbrare, anche quando l’app è chiusa o non in uso.",
                )
                Text("Bippo non li invia a nessuno. È facoltativo: senza, gli avvisi basati sull’orario funzionano lo stesso.")
                PrivacyLink()
            }
        },
        confirmButton = { TextButton(onContinue) { Text("Continua") } },
        dismissButton = { TextButton(onDismiss) { Text("Non ora") } },
    )
}

/** To set the office from afar, pasting the coordinates copied from Google Maps. */
@Composable
private fun OfficeCoordinates(office: Office?, onSave: (Office) -> Unit) {
    var text by rememberSaveable(office) {
        mutableStateOf(office?.coordinate.orEmpty())
    }
    val loaded = parseCoordinates(text)
    val focusManager = LocalFocusManager.current
    OutlinedTextField(
        text,
        { text = it },
        Modifier.fillMaxWidth(),
        label = { Text("Coordinate della sede") },
        placeholder = { Text("45.464200, 9.190000") },
        supportingText = { Text("Da Google Maps: tieni premuto sul punto e copia i due numeri.") },
        isError = text.isNotBlank() && loaded == null,
        singleLine = true,
    )
    if (loaded != null && text != office?.coordinate) {
        PrimaryButton("Salva coordinate") { focusManager.clearFocus(); onSave(loaded) }
    }
}

private val Office.coordinate: String get() = "%.6f, %.6f".format(Locale.ROOT, latitude, longitude)

private fun parseCoordinates(text: String): Office? {
    val numbers = text.trim().split(Regex("""\s*,\s*|\s+""")).map { it.toDoubleOrNull() ?: return null }
    if (numbers.size != 2 || numbers[0] !in -90.0..90.0 || numbers[1] !in -180.0..180.0) return null
    return Office(numbers[0], numbers[1])
}
