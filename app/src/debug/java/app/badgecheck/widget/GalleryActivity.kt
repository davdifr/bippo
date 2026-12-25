package app.badgecheck.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.compose
import androidx.glance.appwidget.provideContent
import androidx.lifecycle.lifecycleScope
import app.badgecheck.domain.AppSettings
import app.badgecheck.domain.BadgeAction
import app.badgecheck.domain.Break
import app.badgecheck.domain.BreakStep
import app.badgecheck.domain.DayView
import app.badgecheck.domain.HourBank
import app.badgecheck.domain.MascotForm
import app.badgecheck.domain.MascotLook
import app.badgecheck.domain.Mood
import app.badgecheck.domain.NextGlass
import app.badgecheck.domain.Origin
import app.badgecheck.domain.Side
import app.badgecheck.domain.Summary
import app.badgecheck.domain.WorkMode
import app.badgecheck.domain.Workday
import app.badgecheck.domain.applyAction
import app.badgecheck.domain.dayView
import app.badgecheck.domain.Sky
import app.badgecheck.domain.sky
import app.badgecheck.domain.mood
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.launch

/**
 * Debug build only: every widget state at an exact size.
 * `adb shell am start -n app.badgecheck/.widget.GalleryActivity --ei width 396 --ei height 66`
 * With `--es step WAITING` the mascot is on its water break; with `--ez coffee true` it is the break room, in several coats.
 * With `--ez party true` only the clock-out.
 */
@OptIn(ExperimentalLayoutApi::class)
class GalleryActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.getBooleanExtra("add", false)) {
            val receiver = when {
                intent.getBooleanExtra("coffee", false) -> CoffeeWidgetReceiver::class.java
                intent.getBooleanExtra("row", false) -> BadgeWidgetRigaReceiver::class.java
                else -> BadgeWidgetReceiver::class.java
            }
            AppWidgetManager.getInstance(this).requestPinAppWidget(ComponentName(this, receiver), null, null)
            return
        }
        val size = DpSize(intent.getIntExtra("width", 190).dp, intent.getIntExtra("height", 150).dp)
        val format = WidgetFormats.chosen(size)
        val first = intent.getIntExtra("mascot", 0)
        val looks = if (intent.getBooleanExtra("octopus", false)) MascotLook.all.filter { it.form == MascotForm.OCTOPUS } else MascotLook.all
        val animated = !intent.getBooleanExtra("still", false)
        val pause = intent.getStringExtra("step")?.let { Break(BreakStep.valueOf(it), Side.RIGHT) } ?: Break()
        val coffee = intent.getBooleanExtra("coffee", false)
        val options = Bundle().apply { putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, size.height.value.toInt()) }
        val party = intent.getBooleanExtra("party", false)
        val forced = intent.getStringExtra("sky")?.let(Sky::valueOf)
        lifecycleScope.launch {
            val samples = if (coffee) List(8) { n ->
                CoffeeSample(n, pause, forced ?: Sky.DAY, looks[(first + n * 7) % looks.size], animated).compose(this@GalleryActivity, options = options, size = format)
            } else states().filter { !party || it.second == Mood.PARTY }.mapIndexed { n, (dayView, mood, itsSky) ->
                val sky = forced ?: itsSky
                // Steps of 7 go through every coat and marking.
                Sample(dayView, mood, sky, looks[(first + n * 7) % looks.size], animated, pause).compose(this@GalleryActivity, options = options, size = format)
            }
            setContent {
                FlowRow(
                    Modifier.fillMaxSize().background(Color(0xFF3A4A5A)).verticalScroll(rememberScrollState()).padding(12.dp, 48.dp),
                    Arrangement.spacedBy(12.dp),
                    Arrangement.spacedBy(12.dp),
                ) {
                    samples.forEach { views ->
                        AndroidView(
                            { viewContext -> FrameLayout(viewContext).apply { addView(views.apply(viewContext, this)) } },
                            Modifier.size(size),
                        )
                    }
                }
            }
        }
    }

    private fun states(): List<Triple<DayView, Mood, Sky>> {
        val today = LocalDate.of(2026, 12, 22)
        fun at(time: String) = today.atTime(LocalTime.parse(time))
        val office = applyAction(BadgeAction.CLOCK_IN, null, at("08:30"))!!
        val home = applyAction(BadgeAction.REMOTE, null, at("08:30"))!!
        val arrival = office.copy(clockIn = LocalTime.of(8, 28), clockInOrigin = Origin.ESTIMATED)
        fun status(workday: Workday?, now: LocalDateTime) = Triple(dayView(workday, now), mood(workday, now, AppSettings()), sky(now))
        return listOf(
            status(null, at("08:00")),
            status(arrival, at("08:30")),
            status(office, at("10:00")),
            status(home, at("10:00")),
            status(office, at("13:00")),
            status(office, at("17:15")),
            status(home, at("17:15")),
            status(applyAction(BadgeAction.SNOOZE_30, office, at("17:15")), at("17:20")),
            status(applyAction(BadgeAction.CLOCK_OUT, office, at("17:20")), at("17:20")).copy(second = Mood.PARTY),
            status(applyAction(BadgeAction.CLOCK_OUT, office, at("15:20")), at("15:20")).copy(second = Mood.PARTY),
            status(Workday(today, WorkMode.ABSENT, note = "PAR"), at("10:00")),
            status(applyAction(BadgeAction.CLOCK_OUT, office, at("15:20")), at("15:20")),
            status(applyAction(BadgeAction.CLOCK_OUT, office, at("17:20")), at("23:00")),
        ) + Mood.entries.filter { it.leisure }.map { it to if (it.ordinal % 2 == 1 && it != Mood.BALL) Sky.NIGHT else Sky.DAY }.map { (mood, sky) ->
            status(applyAction(BadgeAction.CLOCK_OUT, office, at("17:20")), at("17:20")).copy(second = mood, third = sky)
        }
    }
}

private class Sample(
    private val dayView: DayView, private val mood: Mood, private val sky: Sky, private val look: MascotLook, private val animated: Boolean, private val pause: Break,
) : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent {
        WidgetContent(dayView, Summary(3, 1, 0, 1055, 25), HourBank(45, emptyList()), mood, sky, look, animated, pause)
    }
}

private class CoffeeSample(private val n: Int, private val pause: Break, private val sky: Sky, private val look: MascotLook, private val animated: Boolean) : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent {
        // Every text the widget can show, one after the other.
        val next = listOf(NextGlass.At(LocalDateTime.of(2026, 12, 22, 11, 10)), NextGlass.Now, NextGlass.Tomorrow, NextGlass.Done, NextGlass.Free)
        CoffeeContent(pause, n + if (n == 7) 1 else 0, 8, next[n % 4], sky, look, animated)
    }
}
