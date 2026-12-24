package app.badgecheck.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.badgecheck.R
import app.badgecheck.badgeApp
import app.badgecheck.domain.Mood
import app.badgecheck.domain.Workday
import app.badgecheck.domain.mood
import app.badgecheck.duringBackup
import java.time.LocalDate
import java.time.LocalDateTime

enum class Screen(val title: String, @param:DrawableRes val icon: Int) {
    TODAY("Oggi", R.drawable.ic_today),
    HISTORY("Storico", R.drawable.ic_history),
    SETTINGS("Impostazioni", R.drawable.ic_settings),
}

class MainActivity : ComponentActivity() {
    /** Screen requested by widget or notification, consumed on first composition. */
    private var request by mutableStateOf<Screen?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (duringBackup) return finish()
        if (savedInstanceState == null) read(intent)
        enableEdgeToEdge()
        setContent {
            BippoTheme { App(request) { request = null } }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        read(intent)
    }

    private fun read(intent: Intent) {
        val name = intent.getStringExtra(SCREEN)
        request = Screen.entries.find { it.name == name }
    }

    companion object {
        const val SCREEN = "screen"
    }
}

@Composable
private fun App(request: Screen?, onOpened: () -> Unit) {
    var screen by rememberSaveable { mutableStateOf(Screen.TODAY) }
    // The day being edited covers the screen it was opened from.
    var day by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var collection by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    var guide by rememberSaveable { mutableStateOf(!context.guideSeen()) }
    fun closeGuide() {
        context.markGuideSeen()
        guide = false
    }
    // Leaving a day with unsaved edits asks first, and remembers where it was headed: null is the screen underneath.
    var edited by rememberSaveable { mutableStateOf(false) }
    var asking by rememberSaveable { mutableStateOf(false) }
    var destination by rememberSaveable { mutableStateOf<Screen?>(null) }
    fun open(target: Screen?) {
        day = null
        edited = false
        asking = false
        if (target != null) {
            screen = target
            collection = false
        }
    }
    fun leaveFor(target: Screen?) {
        if (day != null && edited) {
            destination = target
            asking = true
        } else {
            open(target)
        }
    }
    // Keeps the month and the scroll position of History while a day covers it.
    val screenStates = rememberSaveableStateHolder()
    if (request != null) {
        LaunchedEffect(request) {
            leaveFor(request)
            onOpened()
        }
    }
    BackHandler(day == null && screen != Screen.TODAY) { screen = Screen.TODAY }
    BackHandler(collection) { collection = false }
    BackHandler(day != null) { leaveFor(null) }
    BackHandler(guide) { closeGuide() }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text("Scartare le modifiche?") },
            text = { Text("Quello che hai cambiato in questa giornata non è ancora salvato.") },
            confirmButton = { TextButton({ open(destination) }) { Text("Scarta") } },
            dismissButton = { TextButton({ asking = false }) { Text("Continua a modificare") } },
        )
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                Screen.entries.forEach { item ->
                    NavigationBarItem(
                        selected = item == screen,
                        onClick = { leaveFor(item); if (guide) closeGuide() },
                        icon = { Icon(painterResource(item.icon), contentDescription = null) },
                        label = {
                            // Beyond 17dp "Impostazioni" does not fit in its third of the screen.
                            val fontSize = with(LocalDensity.current) { minOf(13.sp.toDp(), 17.dp).toSp() }
                            Text(item.title, maxLines = 1, softWrap = false, fontSize = fontSize)
                        },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    )
                }
            }
        },
    ) { insets ->
        val direction = LocalLayoutDirection.current
        // No inset at the top: the sky reaches under the status bar.
        val margins = PaddingValues(insets.calculateStartPadding(direction), 0.dp, insets.calculateEndPadding(direction), insets.calculateBottomPadding())
        Column {
            val opened = day
            val onToday = !guide && opened == null && screen == Screen.TODAY
            val time = currentTime()
            val mood = currentMood(time)
            val today = time.toLocalDate()
            // On a short screen, such as a phone held sideways, the mascot would steal room from the buttons.
            val short = LocalWindowInfo.current.containerDpSize.height < 480.dp
            val withMascot = onToday && !short
            val nugget = nuggetFlight(withMascot && mood == Mood.PARTY && currentMine(today)?.today == true)
            // From the party itself: the mood changes a moment later, and the count would already show it.
            val party by LocalContext.current.badgeApp.timeClock.party.collectAsStateWithLifecycle()
            val inFlight by remember(nugget, withMascot) { derivedStateOf { withMascot && party && !nuggetCounted(nugget.intValue) } }
            Scene(mood, currentMascot(), time, withMascot, short, TODAY_COLUMN, currentDecorations(), currentLavaColor(), nugget)
            Column(Modifier.weight(1f).padding(margins).consumeWindowInsets(insets)) {
                when {
                    guide -> GuideScreen(onClose = ::closeGuide)
                    opened != null -> DayScreen(opened, onEdited = { edited = it }, onClose = { open(null) })
                    collection -> CollectionScreen(today, onClose = { collection = false })
                    screen == Screen.TODAY -> TodayScreen(mood, time, inFlight, onEditDay = { day = it }, onCollection = { collection = true }, onGuide = { guide = true })
                    screen == Screen.HISTORY -> screenStates.SaveableStateProvider(Screen.HISTORY) { HistoryScreen(onDay = { day = it }) }
                    else -> SettingsScreen(onGuide = { guide = true })
                }
            }
        }
    }
}

/** Same as in the widget; null until the day has been read, so the wrong mascot does not flash by. */
@Composable
private fun currentMood(time: LocalDateTime): Mood? {
    val app = LocalContext.current.badgeApp
    val today = time.toLocalDate()
    val prefs by app.settings.flow.collectAsStateWithLifecycle(null)
    val workday by produceState<Pair<LocalDate, Workday?>?>(null, today) {
        app.timeClock.observe(today).collect { value = today to it }
    }
    val party by app.timeClock.party.collectAsStateWithLifecycle()
    val loaded = workday?.takeIf { it.first == today } ?: return null
    return prefs?.let { mood(loaded.second, time, it, party) }
}
