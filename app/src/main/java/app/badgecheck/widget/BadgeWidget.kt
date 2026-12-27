package app.badgecheck.widget

import android.appwidget.AppWidgetManager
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
import androidx.glance.appwidget.LocalAppWidgetOptions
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
import androidx.glance.layout.fillMaxHeight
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
import app.badgecheck.domain.Break
import app.badgecheck.domain.BreakStep
import app.badgecheck.domain.DayButton
import app.badgecheck.domain.DayView
import app.badgecheck.domain.HourBank
import app.badgecheck.domain.MascotForm
import app.badgecheck.domain.MascotLook
import app.badgecheck.domain.Mood
import app.badgecheck.domain.Summary
import app.badgecheck.domain.dayView
import app.badgecheck.domain.duration
import app.badgecheck.domain.hasNugget
import app.badgecheck.domain.Sky
import app.badgecheck.domain.sky
import app.badgecheck.domain.mood
import app.badgecheck.domain.summary
import app.badgecheck.duringBackup
import app.badgecheck.ui.MainActivity
import app.badgecheck.ui.Palette
import app.badgecheck.ui.Screen
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first

/** The same colours as the app. The font stays the system one: widgets accept no other. */
internal object WidgetColors {
    val backdrop = ColorProvider(Palette.white, Palette.ink)
    val text = ColorProvider(Palette.ink, Palette.nightText)
    val secondary = ColorProvider(Palette.gray, Palette.nightGray)
    val button = ColorProvider(Palette.lilac, Palette.nightLilac)
    val accent = ColorProvider(Palette.pink, Palette.nightPink)
}

/**
 * The planned formats: at most 16, a limit of the system. Below 110dp of height the layout is a row; the tall
 * ones are close together because the system uses the one nearest to the space given by the Home screen, not
 * the largest: with none nearby, a 4×2 would get a row stretched in height.
 */
internal object WidgetFormats {
    val MINIMUM = DpSize(110.dp, 40.dp)
    val ROW = DpSize(230.dp, 40.dp)
    val ROW_MEDIUM = DpSize(320.dp, 40.dp)
    val ROW_MASCOT = DpSize(340.dp, 40.dp)
    val ROW_WIDE = DpSize(370.dp, 40.dp)
    val SQUARE = DpSize(110.dp, 110.dp)
    val EXPANDED = DpSize(250.dp, 110.dp)
    val SCENE_SMALL = DpSize(145.dp, 150.dp)
    val SCENE_WIDE = DpSize(370.dp, 150.dp)
    val SCENE_ROOMY = DpSize(180.dp, 225.dp)
    val all = setOf(
        MINIMUM, ROW, ROW_MEDIUM, ROW_MASCOT, ROW_WIDE, SQUARE, EXPANDED,
        SCENE_SMALL, DpSize(145.dp, 190.dp), DpSize(180.dp, 180.dp), SCENE_ROOMY,
        DpSize(250.dp, 150.dp), DpSize(250.dp, 190.dp),
        SCENE_WIDE, DpSize(370.dp, 190.dp), DpSize(370.dp, 225.dp),
    )

    /** The choice made by the system (RemoteViews): among those that fit, the nearest. */
    fun chosen(space: DpSize): DpSize = all.filter { it.width <= space.width && it.height <= space.height }.minByOrNull {
        val wide = (space.width - it.width).value
        val tall = (space.height - it.height).value
        wide * wide + tall * tall
    } ?: MINIMUM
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
            val party by timeClock.party.collectAsState()
            val pause by context.badgeApp.water.state.collectAsState()
            WidgetContent(dayView(workday, now, prefs), summary(week), hourBank, mood(workday, now, prefs, party), sky(now), prefs.mascot ?: MascotLook.ORIGINAL, context.animationsEnabled, pause, workday?.hasNugget == true)
        }
    }
}

@Composable
internal fun WidgetContent(dayView: DayView, week: Summary, hourBank: HourBank, mood: Mood, sky: Sky, look: MascotLook, animated: Boolean = true, pause: Break = Break(), nugget: Boolean = true) {
    val space = LocalSize.current
    val backdrop = GlanceModifier
        .fillMaxSize()
        .appWidgetBackground()
        .cornerRadius(android.R.dimen.system_app_widget_background_radius)
        .background(WidgetColors.backdrop)
        // Named, or an app left open on another screen would come back on that one.
        .clickable(actionStartActivity<MainActivity>(actionParametersOf(SCREEN to Screen.TODAY.name)))
    val mascot: @Composable (Dp) -> Unit = {
        when {
            pause.step.inOffice -> Mascot(mood, look, animated, it)
            pause.breakRoom == null -> DrinkingMascot(look, animated, it)
            else -> LeftBehind(mood, look.form, animated, it)
        }
    }
    val scene: @Composable (Int, Dp) -> Unit = { columns, height -> Scene(mood, look, sky, animated, columns, height, pause, nugget) }
    val panorama: @Composable (Dp, Int, GlanceModifier) -> Unit = { pixel, rows, place ->
        val art = if (nugget) NuggetArt.of(rows, narrow = space.width / pixel < NUGGET_COLUMNS) else null
        Panorama(mood, look, sky, animated, pixel, place, pause, art)
    }
    // On a day off clocking in is the exception, and clocking out is only needed at the end of the day: until then, no button should call for attention.
    val inviting = !mood.leisure && !dayView.dayOff && (dayView.alert || dayView.buttons.none { it.action == BadgeAction.CLOCK_OUT })
    // While the mascot is away nothing changes here: rebuilt at every step, what it left would start its gesture over each time.
    val step = pause.step.takeIf { it.inOffice || pause.breakRoom == null }
    Fresh(listOf(dayView, week, hourBank, mood, sky, look, animated, space, fontScale, nugget, step ?: "away")) {
        when {
            space.height < WidgetFormats.SQUARE.height ->
                RowLayout(dayView, space.width, inviting, scene, backdrop)
            space.height >= WidgetFormats.SCENE_SMALL.height -> SceneLayout(dayView, space, week, hourBank, inviting, panorama, backdrop)
            space.width < WidgetFormats.EXPANDED.width -> SquareLayout(dayView, inviting, mascot, backdrop.padding(12.dp, 10.dp))
            else -> ExpandedLayout(dayView, inviting, mascot, backdrop.padding(16.dp))
        }
    }
}

/**
 * Has the Home screen rebuild the widget whenever [shown] changes, and leave it running otherwise.
 *
 * Glance numbers the layouts so that a view is only reused for the same structure, but it forgets where it got to and
 * gives freed numbers out again at once. A Home screen that was hidden during an update then writes the new content over
 * views meant for something else, which keep their old size and margins: the mascot ended up in the confetti's box.
 */
@Composable
internal fun Fresh(shown: List<Any>, content: @Composable () -> Unit) {
    val packageName = LocalContext.current.packageName
    val frame = RemoteViews(packageName, R.layout.widget_frame).apply {
        removeAllViews(R.id.widget_frame)
        // With another stable id Android throws the old view away. Glance then puts the content inside the new one.
        addStableView(R.id.widget_frame, RemoteViews(packageName, R.layout.widget_content), shown.hashCode() and Int.MAX_VALUE)
    }
    AndroidRemoteViews(frame, R.id.widget_content, GlanceModifier.fillMaxSize(), content)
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
private fun Mascot(mood: Mood, look: MascotLook, animated: Boolean, height: Dp, withSky: Boolean = false) {
    val (frames, stillImage) = when (mood) {
        Mood.GREETING -> R.array.mascot_greeting_layouts to R.array.mascot_greeting_0
        Mood.WORK -> R.array.mascot_work_layouts to R.array.mascot_work_0
        Mood.LUNCH -> R.array.mascot_lunch_layouts to R.array.mascot_lunch_0
        Mood.PARTY -> R.array.mascot_party_layouts to R.array.mascot_party_0
        Mood.BALL -> R.array.mascot_ball_layouts to R.array.mascot_ball_0
        Mood.COFFEE -> R.array.mascot_coffee_layouts to R.array.mascot_coffee_0
        Mood.GAME -> R.array.mascot_game_layouts to R.array.mascot_game_0
        Mood.DRAWING -> R.array.mascot_drawing_layouts to R.array.mascot_drawing_0
        Mood.BOOK -> R.array.mascot_book_layouts to R.array.mascot_book_0
        Mood.HEADPHONES -> R.array.mascot_headphones_layouts to R.array.mascot_headphones_0
        Mood.GUITAR -> R.array.mascot_guitar_layouts to R.array.mascot_guitar_0
        Mood.BUBBLES -> R.array.mascot_bubbles_layouts to R.array.mascot_bubbles_0
        Mood.NIGHT ->
            if (withSky) R.array.mascot_sleep_layouts to R.array.mascot_sleep_0
            else R.array.mascot_night_layouts to R.array.mascot_night_0
    }
    MascotFigure(look, if (animated) frames else stillImage, animated, height)
}

/** [art] as in [mascotViews]. */
@Composable
internal fun MascotFigure(look: MascotLook, art: Int, animated: Boolean, height: Dp) {
    val (wide, tall) = crispSize(height, LocalContext.current.resources.displayMetrics.density)
    AndroidRemoteViews(mascotViews(LocalContext.current, look, art, animated), GlanceModifier.size(wide, tall))
}

/** Columns to the right of the classic mascot's, where this one holds the same things: left behind, they must not jump. */
internal fun MascotForm.shift(mood: Mood): Int = when {
    this == MascotForm.CLASSIC || mood == Mood.HEADPHONES || mood == Mood.BUBBLES -> 0
    mood == Mood.BALL -> -1
    else -> 1
}

/** What the mascot was busy with, as it stays on the ground while it is away: with its small gesture, if it has one, and still. */
internal fun leftBehind(mood: Mood, form: MascotForm): Pair<Int?, Int>? = when (mood) {
    Mood.WORK -> R.layout.mascot_left_motion_work to R.drawable.mascot_left_work
    Mood.LUNCH -> R.layout.mascot_left_motion_lunch to R.drawable.mascot_left_lunch
    Mood.BALL -> R.layout.mascot_left_motion_ball to R.drawable.mascot_left_ball
    Mood.COFFEE -> R.layout.mascot_left_motion_coffee to R.drawable.mascot_left_coffee
    Mood.BOOK -> R.layout.mascot_left_motion_book to R.drawable.mascot_left_book
    Mood.GAME -> R.layout.mascot_left_motion_game to R.drawable.mascot_left_game
    Mood.DRAWING -> null to R.drawable.mascot_left_drawing
    Mood.HEADPHONES -> when (form) {
        MascotForm.CLASSIC -> R.layout.mascot_left_motion_headphones to R.drawable.mascot_left_headphones
        MascotForm.OCTOPUS -> R.layout.mascot_left_motion_headphones_octopus to R.drawable.mascot_left_headphones_octopus
    }
    Mood.GUITAR -> R.layout.mascot_left_motion_guitar to R.drawable.mascot_left_guitar
    Mood.BUBBLES -> R.layout.mascot_left_motion_bubbles to R.drawable.mascot_left_bubbles
    Mood.GREETING, Mood.PARTY, Mood.NIGHT -> null
}

/** What stays on the ground while the mascot is away. [animated]: with its small gesture. */
@Composable
private fun LeftBehind(mood: Mood, form: MascotForm, animated: Boolean, height: Dp) {
    val (wide, tall) = crispSize(height, LocalContext.current.resources.displayMetrics.density)
    val size = GlanceModifier.size(wide, tall)
    val (motion, still) = leftBehind(mood, form) ?: return Spacer(size)
    if (animated && motion != null) AndroidRemoteViews(RemoteViews(LocalContext.current.packageName, motion), size)
    else Image(ImageProvider(still), null, size, ContentScale.FillBounds)
}

/** Moves [content] across all the room it is given: [layout] says how. Once, and only when the widget changes. */
@Composable
internal fun Walk(layout: Int, content: @Composable () -> Unit) {
    AndroidRemoteViews(RemoteViews(LocalContext.current.packageName, layout), R.id.widget_walk, GlanceModifier.fillMaxSize(), content)
}

/** The mascot in its place at the bottom right of a scene, or on its way out of it and back. */
@Composable
private fun InOffice(pause: Break, mood: Mood, look: MascotLook, animated: Boolean, pixel: Dp, right: Int) {
    val height = pixel * MASCOT_HEIGHT
    val step = pause.step

    @Composable
    fun Place(right: Int, content: @Composable () -> Unit) = Box(GlanceModifier.padding(end = pixel * right, bottom = pixel)) { content() }
    if (step == BreakStep.OFFICE) return Place(right) { Mascot(mood, look, animated, height, withSky = true) }
    if (pause.breakRoom == null) return Place(right) { DrinkingMascot(look, animated, height) }
    if (step.inOffice && animated) {
        val towardsRight = step.towardsRight(pause.breakRoom)
        val layout = when {
            step == BreakStep.LEAVING -> if (towardsRight) R.layout.widget_walk_out_right else R.layout.widget_walk_out_left
            towardsRight -> R.layout.widget_walk_in_from_left
            else -> R.layout.widget_walk_in_from_near_right
        }
        Walk(layout) {
            Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
                Place(if (towardsRight) right + MIRROR_SHIFT else right) { WalkingMascot(look, towardsRight, height) }
            }
        }
    }
    // In front, as when it works: hidden behind the mascot and then uncovered, they would seem to grow.
    // Still while it walks: it finds them where it left them.
    Place(right - look.form.shift(mood)) { LeftBehind(mood, look.form, animated && !step.inOffice, height) }
}

@Composable
internal fun DrinkingMascot(look: MascotLook, animated: Boolean, height: Dp) =
    MascotFigure(look, if (animated) R.array.mascot_drink_layouts else R.array.mascot_drink_0, animated, height)

/** The tail takes the free columns on one side only: mirrored, the body stands this many further to the right. */
internal const val MIRROR_SHIFT = 4

@Composable
internal fun WalkingMascot(look: MascotLook, towardsRight: Boolean, height: Dp) =
    MascotFigure(look, if (towardsRight) R.array.mascot_walk_right_layouts else R.array.mascot_walk_layouts, true, height)

/** Columns and rows of the skies in tools/mascot.py. */
private const val NARROW = 26
private const val MEDIUM = 33
private const val WIDE = 48
internal const val SKY_HEIGHT = 36
private const val FADE_COLUMNS = 3

/** The mascot under the sky, at the end of the 4×1. The artwork rests on the bottom and is taller than the widget, which cuts its top off. */
@Composable
private fun Scene(mood: Mood, look: MascotLook, sky: Sky, animated: Boolean, columns: Int, height: Dp, pause: Break, nugget: Boolean) {
    val (art, motion) = when {
        mood == Mood.NIGHT -> when (columns) {
            NARROW -> R.drawable.sky_night_26 to R.layout.sky_motion_night_26
            MEDIUM -> R.drawable.sky_night_33 to R.layout.sky_motion_night_33
            else -> R.drawable.sky_night_48 to R.layout.sky_motion_night_48
        }
        sky == Sky.NIGHT -> when (columns) {
            NARROW -> R.drawable.sky_evening_26 to R.layout.sky_motion_evening_26
            MEDIUM -> R.drawable.sky_evening_33 to R.layout.sky_motion_evening_33
            else -> R.drawable.sky_evening_48 to R.layout.sky_motion_evening_48
        }
        sky == Sky.DUSK -> when (columns) {
            NARROW -> R.drawable.sky_dusk_26 to R.layout.sky_motion_dusk_26
            MEDIUM -> R.drawable.sky_dusk_33 to R.layout.sky_motion_dusk_33
            else -> R.drawable.sky_dusk_48 to R.layout.sky_motion_dusk_48
        }
        sky == Sky.SUNSET -> when (columns) {
            NARROW -> R.drawable.sky_sunset_26 to R.layout.sky_motion_sunset_26
            MEDIUM -> R.drawable.sky_sunset_33 to R.layout.sky_motion_sunset_33
            else -> R.drawable.sky_sunset_48 to R.layout.sky_motion_sunset_48
        }
        else -> when (columns) {
            NARROW -> R.drawable.sky_day_26 to R.layout.sky_motion_day_26
            MEDIUM -> R.drawable.sky_day_33 to R.layout.sky_motion_day_33
            else -> R.drawable.sky_day_48 to R.layout.sky_motion_day_48
        }
    }
    val pixel = crispSize(height, LocalContext.current.resources.displayMetrics.density).height / MASCOT_HEIGHT
    Image(ImageProvider(art), contentDescription = null, GlanceModifier.size(pixel * columns, pixel * SKY_HEIGHT), ContentScale.FillBounds)
    // Cloud and stars move only where the sky is full, not in the fade towards the text.
    if (animated) {
        AndroidRemoteViews(
            RemoteViews(LocalContext.current.packageName, motion),
            GlanceModifier.size(pixel * (columns - FADE_COLUMNS), pixel * SKY_HEIGHT),
        )
        if (mood == Mood.PARTY) {
            Box(GlanceModifier.size(pixel * (columns - FADE_COLUMNS), pixel * SKY_HEIGHT), contentAlignment = Alignment.BottomEnd) { Confetti(pixel) }
        }
    }
    // Only as wide as the sky, or it would walk over text and buttons.
    Box(GlanceModifier.width(pixel * columns).fillMaxHeight(), contentAlignment = Alignment.BottomEnd) {
        InOffice(pause, mood, look, animated, pixel, right = 2)
        // Only in the widest sky "+1" fits between the moon and the mascot. Half a row less does not show.
        val nuggetArt = if (nugget && mood == Mood.PARTY) NuggetArt.of((actualHeight / pixel).roundToInt(), narrow = columns != WIDE) else null
        if (nuggetArt != null) Nugget(look, nuggetArt, animated, pixel, right = 2)
    }
}

/** Columns and rows of the wide sky in tools/mascot.py, with the pieces that stand on their own. */
internal const val PANORAMA = 200
private const val CLOUD_STRIP = 250
private const val CLOUD_ROWS = 7
private const val FRINGE_ROWS = 3
private const val GROUND_ROWS = 2

/** The wide sky at each time of day. By night no clouds, only stars. */
private enum class PanoramaArt(val background: Int, val panorama: Int, val motion: Int, val fringe: Int, val clouds: Int?) {
    DAY(R.color.sky_day_background, R.drawable.sky_day_panorama, R.layout.sky_motion_day_panorama, R.drawable.sky_day_fringe, R.drawable.sky_clouds),
    SUNSET(R.color.sky_sunset_background, R.drawable.sky_sunset_panorama, R.layout.sky_motion_sunset_panorama, R.drawable.sky_sunset_fringe, R.drawable.sky_clouds_sunset),
    DUSK(R.color.sky_dusk_background, R.drawable.sky_dusk_panorama, R.layout.sky_motion_dusk_panorama, R.drawable.sky_dusk_fringe, R.drawable.sky_clouds_dusk),
    NIGHT(R.color.sky_evening_background, R.drawable.sky_evening_panorama, R.layout.sky_motion_evening_panorama, R.drawable.sky_evening_fringe, null);

    companion object {
        fun of(sky: Sky) = valueOf(sky.name)
    }
}

/**
 * The top of the app: sun or moon on the left, the mascot on the right, grass that thins out towards the text.
 * The sky fills the height left over by the rest; the artwork rests on the ground and is cut on the left and at the top.
 */
@Composable
private fun Panorama(mood: Mood, look: MascotLook, sky: Sky, animated: Boolean, pixel: Dp, modifier: GlanceModifier, pause: Break, nugget: NuggetArt?) {
    val art = PanoramaArt.of(if (mood == Mood.NIGHT) Sky.NIGHT else sky)
    val size = GlanceModifier.size(pixel * PANORAMA, pixel * SKY_HEIGHT)
    val background = ImageProvider(art.background)
    Column(modifier.fillMaxWidth()) {
        Box(GlanceModifier.fillMaxWidth().defaultWeight().background(background), contentAlignment = Alignment.BottomEnd) {
            Image(ImageProvider(art.panorama), null, size, ContentScale.FillBounds)
            if (art == PanoramaArt.DAY) Celestial(R.drawable.sky_sun, pixel, 8, 8, bottom = 6)
            if (art == PanoramaArt.SUNSET) Celestial(R.drawable.sky_setting_sun, pixel, 8, 5, bottom = GROUND_ROWS)
            if (animated) {
                AndroidRemoteViews(RemoteViews(LocalContext.current.packageName, art.motion), size)
            } else if (art.clouds != null) {
                Box(GlanceModifier.padding(bottom = pixel * (GROUND_ROWS + 20 - CLOUD_ROWS))) {
                    Image(ImageProvider(art.clouds), null, GlanceModifier.size(pixel * CLOUD_STRIP, pixel * CLOUD_ROWS), ContentScale.FillBounds)
                }
            }
            // Its own patch of sky keeps the stars out of the crescent.
            if (art == PanoramaArt.NIGHT) Celestial(R.drawable.sky_moon, pixel, 11, 12, bottom = 3, GlanceModifier.background(background))
            if (animated && mood == Mood.PARTY) Confetti(pixel)
            InOffice(pause, mood, look, animated, pixel, right = 3)
            if (nugget != null && mood == Mood.PARTY) Nugget(look, nugget, animated, pixel, right = 3)
        }
        Box(GlanceModifier.fillMaxWidth().height(pixel * FRINGE_ROWS), contentAlignment = Alignment.TopEnd) {
            Image(
                ImageProvider(art.fringe), null,
                GlanceModifier.size(pixel * PANORAMA, pixel * FRINGE_ROWS), ContentScale.FillBounds,
            )
        }
    }
}

/** The same shower as in the app, behind the mascot. The artwork is wider than any widget, which cuts it on the left and at the top. */
@Composable
private fun Confetti(pixel: Dp) {
    AndroidRemoteViews(
        RemoteViews(LocalContext.current.packageName, R.layout.sky_confetti),
        GlanceModifier.size(pixel * PANORAMA, pixel * SKY_HEIGHT),
    )
}

/** Columns and rows of the nugget in tools/mascot.py, and how many a panorama needs to keep "+1" clear of the moon. */
private const val NUGGET_WIDTH = 30
private const val NUGGET_COLUMNS = 47

/** Where the nugget stops, by the room there is: [narrow] skies would put "+1" on the moon, low ones would cut it. */
private enum class NuggetArt(val motion: Int, val still: Int) {
    WIDE(R.layout.sky_nugget, R.drawable.sky_nugget_still),
    NARROW(R.layout.sky_nugget_narrow, R.drawable.sky_nugget_narrow_still),
    WIDE_LOW(R.layout.sky_nugget_low, R.drawable.sky_nugget_low_still),
    NARROW_LOW(R.layout.sky_nugget_narrow_low, R.drawable.sky_nugget_narrow_low_still);

    companion object {
        /** None where not even the low one would be seen whole. */
        fun of(rows: Int, narrow: Boolean): NuggetArt? = when {
            rows >= 19 -> if (narrow) NARROW else WIDE
            rows >= 17 -> if (narrow) NARROW_LOW else WIDE_LOW
            else -> null
        }
    }
}

/** The height the Home screen really gives, which can be well above the one of the format. */
private val actualHeight: Dp
    @Composable get() = maxOf(LocalSize.current.height, LocalAppWidgetOptions.current.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).dp)

/** The nugget of the day passes in front of the mascot and stops above its head, next to "+1". Without animations it just stays there. */
@Composable
private fun Nugget(look: MascotLook, art: NuggetArt, animated: Boolean, pixel: Dp, right: Int) {
    val size = GlanceModifier.size(pixel * NUGGET_WIDTH, pixel * SKY_HEIGHT)
    // The octopus has its head one pixel further to the right.
    val end = pixel * (if (look.form == MascotForm.OCTOPUS) right - 1 else right)
    Box(GlanceModifier.fillMaxSize().padding(end = end), contentAlignment = Alignment.BottomEnd) {
        if (animated) AndroidRemoteViews(RemoteViews(LocalContext.current.packageName, art.motion), size)
        else Image(ImageProvider(art.still), null, size, ContentScale.FillBounds)
    }
}

/** Sun or moon, on the left, [bottom] rows above the grass. */
@Composable
private fun Celestial(image: Int, pixel: Dp, columns: Int, rows: Int, bottom: Int, patch: GlanceModifier = GlanceModifier) {
    Box(GlanceModifier.fillMaxWidth().padding(start = pixel * 3, bottom = pixel * (GROUND_ROWS + bottom)), contentAlignment = Alignment.BottomStart) {
        Image(ImageProvider(image), null, patch.size(pixel * columns, pixel * rows), ContentScale.FillBounds)
    }
}

/** With enlarged fonts the mascot goes first, then the detail: time and buttons must stay whole. */
private const val ENLARGED = 1.16f
private const val LARGE = 1.31f
private const val HUGE = 1.51f

/** Next to a button, a detail this many letters long does not fit: the short one is used. */
private const val LONG_TEXT = 20

internal val fontScale: Float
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
        // On the narrowest phones "+1h" gives way as soon as the text grows, or "Uscita?" would be cut.
        atLeastMedium && scale < (if (width < WidgetFormats.ROW_MASCOT.width) 1.05f else ENLARGED) -> dayView.buttons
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
    val brief = if (buttons.isEmpty()) !atLeastMedium else snoozeButtons || start || !wide || scale >= ENLARGED || (dayView.highlight?.below?.length ?: LONG_TEXT) >= (if (scale > 1.1f) LONG_TEXT - 3 else LONG_TEXT)
    val tall = if (start && !wide) 44.dp else 56.dp
    val columns = when {
        buttons.size > 1 || !atLeastMedium || scale >= ENLARGED -> NARROW
        buttons.isEmpty() && wide -> WIDE
        buttons.isEmpty() || wide -> MEDIUM
        else -> NARROW
    }
    val edge = if (wide) 16.dp else 14.dp
    // Room for the button to stand clear of the sky, taken from the button: on a narrow phone the text has none to spare.
    val gap = when {
        buttons.isEmpty() -> 2.dp
        buttons.size > 1 -> 6.dp
        else -> if (wide) 10.dp else 8.dp
    }
    Box(modifier, contentAlignment = Alignment.BottomEnd) {
        if (withMascot) scene(columns, tall)
        Row(GlanceModifier.fillMaxSize().padding(edge, 4.dp, if (withMascot) 0.dp else edge, 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!buttonsOnly) {
                val fontSize = if (start) (if (wide) 17.sp else 16.sp) else if (atLeastMedium) 19.sp else 16.sp
                WidgetTexts(dayView, brief, scale < HUGE, fontSize, GlanceModifier.defaultWeight(), wrap = start, briefFontSize = fontSize)
            }
            buttons.forEachIndexed { index, button ->
                if (!buttonsOnly || index > 0) Spacer(GlanceModifier.width(if (!wide) 4.dp else if (buttons.size > 1) 6.dp else 8.dp))
                val size = when {
                    button.action.snoozeMinutes != null -> if (wide) 48.dp else 42.dp
                    button.action == BadgeAction.REMOTE -> 72.dp
                    wide -> if (start) 76.dp else 80.dp
                    withMascot -> if (start) 78.dp else 76.dp
                    else -> 82.dp
                }
                val label = if (button.action == BadgeAction.REMOTE) "Da casa" else button.label
                val space = if (buttonsOnly) GlanceModifier.defaultWeight() else GlanceModifier.width(size * (1f + (scale - 1f).coerceAtLeast(0f) * 0.4f))
                WidgetButton(button, index == 0 && inviting, space, 48.dp, label)
            }
            if (withMascot) {
                // Text and buttons stop where the sky begins.
                val pixel = crispSize(tall, LocalContext.current.resources.displayMetrics.density).height / MASCOT_HEIGHT
                Spacer(GlanceModifier.width(pixel * columns + gap))
            }
        }
    }
}

/** What the scene needs to look right: rows from the mascot's feet to just above its head, and columns to keep it clear of the sun. */
internal const val SCENE_ROWS = 20
internal const val SCENE_COLUMNS = 35
internal val SMALLEST_PIXEL = 2.dp
internal val LARGEST_PIXEL = 6.5.dp

/** Height of a line of text, with the user's font size. */
@Composable
internal fun line(sp: Int): Dp = (sp * 1.35f * fontScale).dp

/**
 * 2×2 and 4×2, like the Today screen: the scene on top, text and buttons below. In the 4×2 they stand side by side.
 * The text and the buttons take what they need, and the mascot is as large as what is left allows.
 */
@Composable
private fun SceneLayout(
    dayView: DayView,
    space: DpSize,
    week: Summary,
    hourBank: HourBank,
    inviting: Boolean,
    panorama: @Composable (Dp, Int, GlanceModifier) -> Unit,
    modifier: GlanceModifier,
) {
    val scale = fontScale
    val beside = space.width >= WidgetFormats.SCENE_WIDE.width
    val roomy = space.height >= WidgetFormats.SCENE_ROOMY.height
    val start = dayView.buttons.any { it.action == BadgeAction.REMOTE }
    // Clock-in and working from home stand side by side, unless there is height to spare.
    val oneRow = beside || space.width >= WidgetFormats.EXPANDED.width || (start && !roomy)
    val rows = if (dayView.buttons.isEmpty()) emptyList() else if (oneRow) listOf(dayView.buttons) else {
        listOf(dayView.buttons.take(1), dayView.buttons.drop(1)).filter { it.isNotEmpty() }
    }
    val stacked = !beside && roomy && rows.size == 1 && dayView.highlight != null
    // "Assente, Ferie" is longer than two times: in the narrow 2×2 it takes two lines.
    val longTitle = !beside && rows.isEmpty() && !dayView.isClosed
    val wrap = longTitle && space.width < 180.dp
    val fontSize = if (!longTitle && (rows.isEmpty() || (beside && rows[0].size == 1))) 22 else 19
    // In the smallest 2×2 two full rows would push the text out.
    val low = rows.size > 1 && space.height < 180.dp
    val buttonsHeight = if (rows.isEmpty()) 0.dp else if (low) 42.dp + 6.dp + 38.dp else 48.dp * rows.size + 6.dp * (rows.size - 1)
    val title = if (stacked) line(13) + line(24) else line(fontSize) * (if (wrap) 2 else 1)
    // The short 2×2 with a button leaves out the detail, or the mascot would shrink to nothing.
    val withDetail = scale < HUGE && rows.size < 2 && (beside || rows.isEmpty() || space.height >= 180.dp)
    val texts = title + if (withDetail) line(13) else 0.dp
    val withWeek = beside && space.height >= 190.dp && scale < LARGE
    val padding = if (beside) 18.dp else 14.dp
    val below = (if (beside) maxOf(texts, buttonsHeight) else texts + buttonsHeight + if (rows.isEmpty()) 0.dp else 8.dp) +
        (if (withWeek) line(13) + 8.dp else 0.dp) + 4.dp + padding
    // With huge fonts and two rows of buttons the text goes: the buttons tell the status.
    val withText = below <= space.height
    val pixel = minOf((space.height - below) / SCENE_ROWS, space.width / SCENE_COLUMNS, LARGEST_PIXEL)
    val withScene = pixel >= SMALLEST_PIXEL

    @Composable
    fun Buttons(buttons: List<DayButton>, first: Boolean, modifier: GlanceModifier) = Row(modifier) {
        buttons.forEachIndexed { index, button ->
            if (index > 0) Spacer(GlanceModifier.width(6.dp))
            val snooze = button.action.snoozeMinutes != null
            val width = when {
                beside -> GlanceModifier.width((if (snooze) 48.dp else 92.dp) * (1f + (scale - 1f).coerceAtLeast(0f) * 0.4f))
                // Next to the main button the snooze ones stay small.
                snooze && first -> GlanceModifier.width(48.dp)
                else -> GlanceModifier.defaultWeight()
            }
            val label = if (button.action == BadgeAction.REMOTE && oneRow) "Da casa" else button.label
            WidgetButton(button, first && index == 0 && inviting, width, if (!low) 48.dp else if (first) 42.dp else 38.dp, label)
        }
    }

    Column(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (withScene) {
            val density = LocalContext.current.resources.displayMetrics.density
            val crisp = (floor(pixel.value * density) / density).dp
            panorama(crisp, ((actualHeight - below) / crisp).toInt() - FRINGE_ROWS, GlanceModifier.defaultWeight())
        }
        Column(GlanceModifier.fillMaxWidth().padding(padding, 4.dp, padding, padding)) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (withText) {
                    val brief = !beside || rows.isNotEmpty() && (rows[0].size > 1 || scale >= ENLARGED)
                    WidgetTexts(dayView, brief, withDetail, fontSize.sp, GlanceModifier.defaultWeight(), stacked, wrap, briefFontSize = fontSize.sp)
                    if (!withDetail && dayView.alert && scale < LARGE) Text(dayView.shortDetail.orEmpty(), maxLines = 1, style = TextStyle(WidgetColors.secondary, 13.sp))
                }
                if (beside) rows.forEach { Buttons(it, true, GlanceModifier) }
            }
            if (!beside) {
                rows.forEachIndexed { index, buttons ->
                    Spacer(GlanceModifier.height(if (index == 0) 8.dp else 6.dp))
                    Buttons(buttons, index == 0, GlanceModifier.fillMaxWidth())
                }
            }
            if (withWeek) {
                Spacer(GlanceModifier.height(8.dp))
                Text("Settimana ${duration(week.minutes)}, contatore ${hourBank.text}", maxLines = 1, style = TextStyle(WidgetColors.secondary, 13.sp))
            }
        }
    }
}

/** A 2×2 too low for the scene: text on top, main button at full width, the others below. */
@Composable
private fun SquareLayout(dayView: DayView, inviting: Boolean, mascot: @Composable (Dp) -> Unit, modifier: GlanceModifier) {
    val primary = dayView.buttons.firstOrNull()
    val scale = fontScale
    val others = dayView.buttons.drop(1).take(if (scale < HUGE) 3 else 2)
    // Two rows of buttons leave room for a single line of text; with huge fonts not even that, and the buttons tell the status.
    val detail = others.isEmpty() && scale < HUGE
    val buttonsOnly = scale >= HUGE && others.any { it.action == BadgeAction.REMOTE }
    if (primary == null) {
        Column(modifier, verticalAlignment = Alignment.CenterVertically) {
            WidgetTexts(dayView, true, true, 16.sp, GlanceModifier.fillMaxWidth(), wrap = true)
            if (scale < HUGE) {
                Spacer(GlanceModifier.height(6.dp))
                Box(GlanceModifier.fillMaxWidth(), contentAlignment = Alignment.BottomEnd) { mascot(38.dp) }
            }
        }
        return
    }
    Column(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (!buttonsOnly) {
            WidgetTexts(dayView, true, detail, 16.sp, GlanceModifier.fillMaxWidth(), stacked = true)
            Spacer(GlanceModifier.height(6.dp))
        }
        WidgetButton(primary, inviting, GlanceModifier.fillMaxWidth(), if (others.isEmpty()) 48.dp else 42.dp)
        if (others.isNotEmpty()) {
            Spacer(GlanceModifier.height(6.dp))
            Row(GlanceModifier.fillMaxWidth()) {
                others.forEachIndexed { index, button ->
                    if (index > 0) Spacer(GlanceModifier.width(4.dp))
                    val label = if (button.action == BadgeAction.REMOTE && scale >= ENLARGED) "Da casa" else button.label
                    WidgetButton(button, false, GlanceModifier.defaultWeight(), 38.dp, label)
                }
            }
        }
    }
}

/** Wide but too low for the scene: there is room for the full texts. */
@Composable
private fun ExpandedLayout(dayView: DayView, inviting: Boolean, mascot: @Composable (Dp) -> Unit, modifier: GlanceModifier) {
    val scale = fontScale
    Column(modifier, verticalAlignment = Alignment.CenterVertically) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            WidgetTexts(dayView, false, scale < HUGE, 22.sp, GlanceModifier.defaultWeight())
            if (dayView.buttons.isEmpty() || scale < LARGE) mascot(if (dayView.buttons.isEmpty()) 76.dp else 48.dp)
        }
        if (dayView.buttons.isNotEmpty()) Spacer(GlanceModifier.height(6.dp))
        Row(GlanceModifier.fillMaxWidth()) {
            dayView.buttons.forEachIndexed { index, button ->
                if (index > 0) Spacer(GlanceModifier.width(6.dp))
                val width = GlanceModifier.run { if (button.action.snoozeMinutes != null) width(48.dp) else defaultWeight() }
                WidgetButton(button, index == 0 && inviting, width, 48.dp)
            }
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

internal val SCREEN = ActionParameters.Key<String>(MainActivity.SCREEN)
private val ACTION = ActionParameters.Key<String>("action")

class ClockAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val action = parameters[ACTION]?.let(BadgeAction::valueOf) ?: return
        context.badgeApp.timeClock.record(action)
    }
}

/** During a backup the widget stays as it is: it redraws at the next update. */
abstract class BaseWidgetReceiver(override val glanceAppWidget: GlanceAppWidget = BadgeWidget()) : GlanceAppWidgetReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (context.duringBackup) retryAfterBackup(context, alarmIntent(context)) else super.onReceive(context, intent)
    }
}

/** The 2×2. Both receivers keep their original names, or the widgets already on the Home screen would be lost. */
class BadgeWidgetReceiver : BaseWidgetReceiver()

/** The same widget, offered in the list already as a 4×1. */
class BadgeWidgetRigaReceiver : BaseWidgetReceiver()
