package app.badgecheck.widget

import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.badgecheck.R
import app.badgecheck.alerts.alarmIntent
import app.badgecheck.alerts.retryAfterBackup
import app.badgecheck.animationsEnabled
import app.badgecheck.badgeApp
import app.badgecheck.domain.BadgeAction
import app.badgecheck.domain.DayButton
import app.badgecheck.domain.DayView
import app.badgecheck.domain.HourBank
import app.badgecheck.domain.Mood
import app.badgecheck.domain.Summary
import app.badgecheck.domain.dayView
import app.badgecheck.domain.duration
import app.badgecheck.domain.isDark
import app.badgecheck.domain.mood
import app.badgecheck.domain.summary
import app.badgecheck.duringBackup
import app.badgecheck.ui.MainActivity
import app.badgecheck.ui.Palette
import app.badgecheck.ui.Screen
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first

/** The same colours as the app. The font stays the system one: widgets accept no other. */
private object WidgetColors {
    val backdrop = ColorProvider(Palette.white, Palette.ink)
    val text = ColorProvider(Palette.ink, Palette.nightText)
    val secondary = ColorProvider(Palette.gray, Palette.nightGray)
    val button = ColorProvider(Palette.lilac, Palette.nightLilac)
    val accent = ColorProvider(Palette.pink, Palette.nightPink)
}

/** The planned formats. The system uses the largest that fits the space given by the Home screen. */
internal object WidgetFormats {
    val MINIMUM = DpSize(110.dp, 40.dp)
    val SQUARE = DpSize(110.dp, 110.dp)
    val SQUARE_TALL = DpSize(110.dp, 170.dp)
    val SQUARE_MASCOT = DpSize(145.dp, 150.dp)
    val SQUARE_ROOMY = DpSize(170.dp, 170.dp)
    val ROW = DpSize(230.dp, 40.dp)
    val ROW_MEDIUM = DpSize(320.dp, 40.dp)
    val ROW_MASCOT = DpSize(340.dp, 40.dp)
    val ROW_WIDE = DpSize(370.dp, 40.dp)
    val EXPANDED = DpSize(250.dp, 110.dp)
    val EXPANDED_TALL = DpSize(250.dp, 170.dp)
    val all = setOf(
        MINIMUM, SQUARE, SQUARE_TALL, SQUARE_MASCOT, SQUARE_ROOMY,
        ROW, ROW_MEDIUM, ROW_MASCOT, ROW_WIDE, EXPANDED, EXPANDED_TALL,
    )
}

class BadgeWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(WidgetFormats.all)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val timeClock = context.badgeApp.timeClock
        timeClock.refreshNow()
        val initialDays = timeClock.week(timeClock.now.value.toLocalDate()).first()
        val initialHourBank = timeClock.hourBank.first()
        val settings = context.badgeApp.settings
        val initialPrefs = settings.read()
        provideContent {
            val now by timeClock.now.collectAsState()
            val today = now.toLocalDate()
            val week by remember(today) { timeClock.week(today) }.collectAsState(initialDays)
            val hourBank by timeClock.hourBank.collectAsState(initialHourBank)
            // Never show yesterday's day, not even for an instant.
            val workday = week.find { it.date == today }
            val prefs by settings.flow.collectAsState(initialPrefs)
            WidgetContent(dayView(workday, now), summary(week), hourBank, mood(workday, now, prefs), isDark(now), context.animationsEnabled)
        }
    }
}

@Composable
internal fun WidgetContent(dayView: DayView, week: Summary, hourBank: HourBank, mood: Mood, isDark: Boolean, animated: Boolean = true) {
    // Once the day is closed the widget asks for nothing more: to undo, you enter the app, straight on Today.
    val screen = if (dayView.isClosed) Screen.TODAY else Screen.HISTORY
    val space = LocalSize.current
    val backdrop = GlanceModifier
        .fillMaxSize()
        .appWidgetBackground()
        .cornerRadius(android.R.dimen.system_app_widget_background_radius)
        .background(WidgetColors.backdrop)
        .clickable(actionStartActivity<MainActivity>(actionParametersOf(SCREEN to screen.name)))
    val mascot: @Composable (Dp) -> Unit = { Mascot(mood, animated, it) }
    val scene: @Composable (Int, Dp) -> Unit = { columns, height -> Scene(mood, isDark, animated, columns, height) }
    // On a day off clocking in is the exception, and clocking out is only needed at the end of the day: until then, no button should call for attention.
    val inviting = !mood.leisure && (dayView.alert || dayView.buttons.none { it.action == BadgeAction.CLOCK_OUT })
    when {
        space.height < WidgetFormats.SQUARE.height ->
            RowLayout(dayView, space.width, inviting, scene, backdrop)
        space.width < WidgetFormats.EXPANDED.width -> SquareLayout(dayView, space, inviting, mascot, backdrop.padding(12.dp, 10.dp))
        else -> ExpandedLayout(
            dayView, week.takeIf { space.height >= WidgetFormats.EXPANDED_TALL.height }, hourBank, inviting, mascot,
            backdrop.padding(16.dp),
        )
    }
}

/** Pixels of the artwork in tools/mascot.py. */
internal const val MASCOT_WIDTH = 19
internal const val MASCOT_HEIGHT = 14

/** The size with the height closest to [height] at which each pixel of the artwork takes a whole number of screen pixels. */
internal fun crispSize(height: Dp, density: Float): DpSize {
    val multiplier = (height.value * density / MASCOT_HEIGHT).roundToInt().coerceAtLeast(1)
    return DpSize((MASCOT_WIDTH * multiplier / density).dp, (MASCOT_HEIGHT * multiplier / density).dp)
}

@Composable
private fun Mascot(mood: Mood, animated: Boolean, height: Dp, withSky: Boolean = false) {
    val (frames, stillImage) = when (mood) {
        Mood.GREETING -> R.layout.mascot_greeting to R.drawable.mascot_greeting_still
        Mood.WORK -> R.layout.mascot_work to R.drawable.mascot_work_still
        Mood.PARTY -> R.layout.mascot_party to R.drawable.mascot_party_still
        Mood.BALL -> R.layout.mascot_ball to R.drawable.mascot_ball_still
        Mood.COFFEE -> R.layout.mascot_coffee to R.drawable.mascot_coffee_still
        Mood.GAME -> R.layout.mascot_game to R.drawable.mascot_game_still
        Mood.DRAWING -> R.layout.mascot_drawing to R.drawable.mascot_drawing_still
        Mood.BOOK -> R.layout.mascot_book to R.drawable.mascot_book_still
        Mood.HEADPHONES -> R.layout.mascot_headphones to R.drawable.mascot_headphones_still
        Mood.NIGHT ->
            if (withSky) R.layout.mascot_sleep to R.drawable.mascot_sleep_still
            else R.layout.mascot_night to R.drawable.mascot_night_still
    }
    val (wide, tall) = crispSize(height, LocalContext.current.resources.displayMetrics.density)
    val size = GlanceModifier.size(wide, tall)
    if (animated) {
        AndroidRemoteViews(RemoteViews(LocalContext.current.packageName, frames), size)
    } else {
        Image(ImageProvider(stillImage), contentDescription = null, size)
    }
}

/** Columns and rows of the skies in tools/mascot.py. */
private const val NARROW = 26
private const val MEDIUM = 33
private const val WIDE = 48
private const val SKY_HEIGHT = 36
private const val FADE_COLUMNS = 3

/** The mascot under the sky, at the end of the 4×1. The artwork rests on the bottom and is taller than the widget, which cuts its top off. */
@Composable
private fun Scene(mood: Mood, isDark: Boolean, animated: Boolean, columns: Int, height: Dp) {
    val (sky, motion) = when {
        mood == Mood.NIGHT -> when (columns) {
            NARROW -> R.drawable.sky_night_26 to R.layout.sky_motion_night_26
            MEDIUM -> R.drawable.sky_night_33 to R.layout.sky_motion_night_33
            else -> R.drawable.sky_night_48 to R.layout.sky_motion_night_48
        }
        isDark -> when (columns) {
            NARROW -> R.drawable.sky_evening_26 to R.layout.sky_motion_evening_26
            MEDIUM -> R.drawable.sky_evening_33 to R.layout.sky_motion_evening_33
            else -> R.drawable.sky_evening_48 to R.layout.sky_motion_evening_48
        }
        else -> when (columns) {
            NARROW -> R.drawable.sky_day_26 to R.layout.sky_motion_day_26
            MEDIUM -> R.drawable.sky_day_33 to R.layout.sky_motion_day_33
            else -> R.drawable.sky_day_48 to R.layout.sky_motion_day_48
        }
    }
    val pixel = crispSize(height, LocalContext.current.resources.displayMetrics.density).height / MASCOT_HEIGHT
    Image(ImageProvider(sky), contentDescription = null, GlanceModifier.size(pixel * columns, pixel * SKY_HEIGHT), ContentScale.FillBounds)
    // Cloud and stars move only where the sky is full, not in the fade towards the text.
    if (animated) {
        AndroidRemoteViews(
            RemoteViews(LocalContext.current.packageName, motion),
            GlanceModifier.size(pixel * (columns - FADE_COLUMNS), pixel * SKY_HEIGHT),
        )
    }
    Box(GlanceModifier.padding(end = pixel * 2, bottom = pixel)) { Mascot(mood, animated, height, withSky = true) }
}

/** With enlarged fonts the mascot goes first, then the detail: time and buttons must stay whole. */
private const val ENLARGED = 1.16f
private const val LARGE = 1.31f
private const val HUGE = 1.51f

/** Next to a button, a detail this many letters long does not fit: the short one is used. */
private const val LONG_TEXT = 20

private val fontScale: Float
    @Composable get() = LocalContext.current.resources.configuration.fontScale

/** 4×1: text on the left, then the buttons, the mascot under the sky at the end. The narrower it is, the shorter everything gets. */
@Composable
private fun RowLayout(
    dayView: DayView,
    width: Dp,
    inviting: Boolean,
    scene: @Composable (Int, Dp) -> Unit,
    modifier: GlanceModifier,
) {
    val wide = width >= WidgetFormats.ROW_WIDE.width
    val atLeastMedium = width >= WidgetFormats.ROW_MEDIUM.width
    val snoozeButtons = dayView.buttons.any { it.action.snoozeMinutes != null }
    val start = dayView.buttons.any { it.action == BadgeAction.REMOTE }
    val scale = fontScale
    val buttons = when {
        atLeastMedium && scale < ENLARGED -> dayView.buttons
        atLeastMedium && scale < HUGE -> dayView.buttons.take(3)
        width >= WidgetFormats.ROW.width -> dayView.buttons.take(2)
        else -> dayView.buttons.take(1)
    }
    // Where the buttons take up everything the text disappears: the buttons themselves tell the status.
    val buttonsOnly = buttons.isNotEmpty() && (width < WidgetFormats.ROW.width || (start && (!atLeastMedium || scale >= HUGE)))
    // The snooze buttons take the mascot's place: at that moment they matter more.
    val withMascot = !snoozeButtons && when {
        buttons.isEmpty() -> width >= WidgetFormats.ROW.width
        else -> width >= WidgetFormats.ROW_MASCOT.width && scale < (if (wide && !start) LARGE else ENLARGED)
    }
    // With the snooze buttons, or little space, the text keeps its short version.
    val brief = if (buttons.isEmpty()) !atLeastMedium else snoozeButtons || start || !wide || scale >= ENLARGED || (dayView.highlight?.below?.length ?: LONG_TEXT) >= LONG_TEXT
    val tall = if (start && !wide) 44.dp else 56.dp
    val columns = when {
        buttons.size > 1 || !atLeastMedium || scale >= ENLARGED -> NARROW
        buttons.isEmpty() && wide -> WIDE
        buttons.isEmpty() || wide -> MEDIUM
        else -> NARROW
    }
    val edge = if (wide) 16.dp else 14.dp
    Box(modifier, contentAlignment = Alignment.BottomEnd) {
        if (withMascot) scene(columns, tall)
        Row(GlanceModifier.fillMaxSize().padding(edge, 4.dp, if (withMascot) 0.dp else edge, 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!buttonsOnly) {
                val fontSize = if (start) (if (wide) 17.sp else 16.sp) else if (atLeastMedium) 19.sp else 16.sp
                WidgetTexts(dayView, brief, scale < HUGE, fontSize, GlanceModifier.defaultWeight(), wrap = start, briefFontSize = fontSize)
            }
            buttons.forEachIndexed { index, button ->
                if (!buttonsOnly || index > 0) Spacer(GlanceModifier.width(if (wide) 8.dp else 4.dp))
                val size = when {
                    button.action.snoozeMinutes != null -> if (wide) 48.dp else 42.dp
                    button.action == BadgeAction.REMOTE -> 72.dp
                    else -> if (wide && !start) 88.dp else 82.dp
                }
                val label = if (button.action == BadgeAction.REMOTE) "Da casa" else button.label
                val space = if (buttonsOnly) GlanceModifier.defaultWeight() else GlanceModifier.width(size * (1f + (scale - 1f).coerceAtLeast(0f) * 0.4f))
                WidgetButton(button, index == 0 && inviting, space, 48.dp, label)
            }
            if (withMascot) {
                // Text and buttons stop where the sky begins.
                val pixel = crispSize(tall, LocalContext.current.resources.displayMetrics.density).height / MASCOT_HEIGHT
                Spacer(GlanceModifier.width(pixel * columns + 2.dp))
            }
        }
    }
}

/** 2×2: text on top, main button at full width, the others below. */
@Composable
private fun SquareLayout(
    dayView: DayView,
    space: DpSize,
    inviting: Boolean,
    mascot: @Composable (Dp) -> Unit,
    modifier: GlanceModifier,
) {
    val primary = dayView.buttons.firstOrNull()
    val scale = fontScale
    val others = dayView.buttons.drop(1).take(if (scale < HUGE) 3 else 2)
    val withMascot = space.width >= WidgetFormats.SQUARE_MASCOT.width && space.height >= WidgetFormats.SQUARE_MASCOT.height
    // Two rows of buttons in a short 2×2 leave room for a single line of text.
    val detail = if (scale >= ENLARGED) others.isEmpty() && scale < HUGE else others.isEmpty() || space.height >= WidgetFormats.SQUARE_TALL.height || (withMascot && dayView.alert)
    val roomy = space.width >= WidgetFormats.SQUARE_ROOMY.width && space.height >= WidgetFormats.SQUARE_ROOMY.height
    // Two rows of buttons and huge fonts leave no room for the text: the buttons tell the status.
    val buttonsOnly = scale >= HUGE && others.any { it.action == BadgeAction.REMOTE }
    if (primary == null) {
        Column(modifier, verticalAlignment = Alignment.CenterVertically) {
            val fontSize = if (withMascot) 19.sp else 16.sp
            WidgetTexts(dayView, true, true, fontSize, GlanceModifier.fillMaxWidth(), wrap = true, briefFontSize = fontSize)
            if (scale < HUGE) {
                Spacer(GlanceModifier.height(6.dp))
                Box(GlanceModifier.fillMaxWidth(), contentAlignment = Alignment.BottomEnd) { mascot(if (withMascot) 76.dp else 38.dp) }
            }
        }
        return
    }
    Column(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (!buttonsOnly) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                WidgetTexts(dayView, true, detail, if (withMascot) 19.sp else 16.sp, GlanceModifier.defaultWeight(), stacked = true)
                if (withMascot && scale < ENLARGED) {
                    if (roomy) Spacer(GlanceModifier.width(6.dp))
                    mascot(if (others.isEmpty()) (if (roomy) 48.dp else 36.dp) else (if (roomy) 36.dp else 30.dp))
                }
            }
            Spacer(GlanceModifier.height(6.dp))
        }
        WidgetButton(primary, inviting, GlanceModifier.fillMaxWidth(), if (roomy || others.isEmpty()) 48.dp else 42.dp)
        if (others.isNotEmpty()) {
            Spacer(GlanceModifier.height(6.dp))
            Row(GlanceModifier.fillMaxWidth()) {
                others.forEachIndexed { index, button ->
                    if (index > 0) Spacer(GlanceModifier.width(4.dp))
                    val label = if (button.action == BadgeAction.REMOTE && scale >= ENLARGED) "Da casa" else button.label
                    WidgetButton(button, false, GlanceModifier.defaultWeight(), if (roomy) 48.dp else 38.dp, label)
                }
            }
        }
    }
}

/** Above this size there is room for the full texts and, in height, for the week. */
@Composable
private fun ExpandedLayout(
    dayView: DayView,
    week: Summary?,
    hourBank: HourBank,
    inviting: Boolean,
    mascot: @Composable (Dp) -> Unit,
    modifier: GlanceModifier,
) {
    val scale = fontScale
    Column(modifier, verticalAlignment = Alignment.CenterVertically) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            WidgetTexts(dayView, false, scale < HUGE, 22.sp, GlanceModifier.defaultWeight())
            if (dayView.buttons.isEmpty() || scale < LARGE) mascot(if (dayView.buttons.isEmpty()) 76.dp else if (week != null) 56.dp else 48.dp)
        }
        if (dayView.buttons.isNotEmpty()) Spacer(GlanceModifier.height(6.dp))
        Row(GlanceModifier.fillMaxWidth()) {
            dayView.buttons.forEachIndexed { index, button ->
                if (index > 0) Spacer(GlanceModifier.width(6.dp))
                val width = GlanceModifier.run { if (button.action.snoozeMinutes != null) width(48.dp) else defaultWeight() }
                WidgetButton(button, index == 0 && inviting, width, 48.dp)
            }
        }
        if (week != null) {
            Spacer(GlanceModifier.height(10.dp))
            Text(
                "Settimana ${duration(week.minutes)}, contatore ${hourBank.text}",
                maxLines = 1,
                style = TextStyle(WidgetColors.secondary, 13.sp),
            )
        }
    }
}

/** Below 19sp pink is not readable: it stays ink. */
@Composable
private fun WidgetTexts(
    dayView: DayView,
    brief: Boolean,
    withDetail: Boolean,
    fontSize: TextUnit,
    modifier: GlanceModifier,
    stacked: Boolean = false,
    wrap: Boolean = stacked,
    /** Font size of the short title. Above a row of buttons there is only room for 16sp. */
    briefFontSize: TextUnit = 16.sp,
) {
    val accent = if (fontSize.value >= 19f) WidgetColors.accent else WidgetColors.text
    val highlight = dayView.highlight
    val below = when {
        highlight == null -> if (brief) dayView.shortDetail else dayView.detail
        brief -> highlight.shortBelow
        else -> highlight.below
    }
    Column(modifier) {
        if (highlight != null && stacked && fontSize.value >= 19f) {
            Text(highlight.label, maxLines = 1, style = TextStyle(WidgetColors.secondary, 13.sp))
            Text(highlight.time, maxLines = 1, style = TextStyle(accent, 24.sp, FontWeight.Bold))
        } else if (highlight != null) {
            Row {
                Text("${highlight.label} ", maxLines = 1, style = TextStyle(WidgetColors.text, fontSize, FontWeight.Bold))
                Text(highlight.time, maxLines = 1, style = TextStyle(accent, fontSize, FontWeight.Bold))
            }
        } else {
            Text(
                // If "8:30–17:20" does not fit, it wraps after the dash and not in the middle of a time.
                (if (brief) dayView.shortTitle else dayView.title).replace("–", "–\u200B"),
                maxLines = if (wrap) 2 else 1,
                style = TextStyle(
                    if (dayView.alert) accent else WidgetColors.text,
                    if (dayView.alert || !brief) fontSize else briefFontSize,
                    FontWeight.Bold,
                ),
            )
        }
        below?.takeIf { withDetail }?.let { Text(it, maxLines = 1, style = TextStyle(WidgetColors.secondary, 13.sp)) }
    }
}

@Composable
private fun WidgetButton(
    button: DayButton,
    primary: Boolean,
    modifier: GlanceModifier,
    height: Dp,
    label: String = button.label,
) {
    val onClick = actionRunCallback<ClockAction>(actionParametersOf(ACTION to button.action.name))
    Box(
        modifier
            .height(height)
            .cornerRadius(height / 2)
            .background(if (primary) WidgetColors.text else WidgetColors.button)
            .clickable(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            maxLines = 1,
            style = TextStyle(
                if (primary) WidgetColors.backdrop else WidgetColors.text,
                14.sp,
                FontWeight.Medium,
            ),
        )
    }
}

private val SCREEN = ActionParameters.Key<String>(MainActivity.SCREEN)
private val ACTION = ActionParameters.Key<String>("action")

class ClockAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val action = parameters[ACTION]?.let(BadgeAction::valueOf) ?: return
        context.badgeApp.timeClock.record(action)
    }
}

/** During a backup the widget stays as it is: it redraws at the next update. */
abstract class BaseWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BadgeWidget()

    override fun onReceive(context: Context, intent: Intent) {
        if (context.duringBackup) retryAfterBackup(context, alarmIntent(context)) else super.onReceive(context, intent)
    }
}

/** The 2×2. Both receivers keep their original names, or the widgets already on the Home screen would be lost. */
class BadgeWidgetReceiver : BaseWidgetReceiver()

/** The same widget, offered in the list already as a 4×1. */
class BadgeWidgetRigaReceiver : BaseWidgetReceiver()
