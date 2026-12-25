package app.badgecheck.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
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
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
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
import app.badgecheck.animationsEnabled
import app.badgecheck.badgeApp
import app.badgecheck.domain.Break
import app.badgecheck.domain.BreakStep
import app.badgecheck.domain.MascotLook
import app.badgecheck.domain.NextGlass
import app.badgecheck.domain.coolerLevel
import app.badgecheck.domain.glassCount
import app.badgecheck.domain.isFree
import app.badgecheck.domain.Sky
import app.badgecheck.domain.sky
import app.badgecheck.domain.nextGlass
import app.badgecheck.domain.text
import app.badgecheck.ui.MainActivity
import app.badgecheck.ui.Screen
import androidx.glance.unit.ColorProvider
import kotlin.math.floor
import kotlinx.coroutines.flow.first

/** The break room, where the mascot turns up when it is time to drink. See [app.badgecheck.data.WaterBreak]. */
class CoffeeWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(WidgetFormats.all.filter { it.height >= WidgetFormats.SQUARE.height }.toSet())

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val settings = context.badgeApp.settings
        val initialPrefs = settings.read()
        val water = context.badgeApp.water
        val timeClock = context.badgeApp.timeClock
        timeClock.refreshNow()
        val initialGlasses = water.observe(timeClock.now.value.toLocalDate()).first()
        val initialReminder = settings.readWater()
        val initialWorkday = timeClock.observe(timeClock.now.value.toLocalDate()).first()
        provideContent {
            val state by water.state.collectAsState()
            val now by timeClock.now.collectAsState()
            val today = now.toLocalDate()
            // Filtered, or just after midnight yesterday's would show for an instant.
            val glasses = remember(today) { water.observe(today) }.collectAsState(initialGlasses).value.filter { it.date == today }
            val prefs by settings.flow.collectAsState(initialPrefs)
            val reminder by settings.waterReminder.collectAsState(initialReminder)
            val workday = remember(today) { timeClock.observe(today) }.collectAsState(initialWorkday).value?.takeIf { it.date == today }
            CoffeeContent(state, glasses.size, prefs.waterGoal, nextGlass(glasses, reminder, now, prefs, prefs.isFree(workday, today)), sky(now), prefs.mascot ?: MascotLook.ORIGINAL, context.animationsEnabled)
        }
    }
}

/** Columns to the left of the mascot: just past the cooler. */
internal const val BESIDE_COOLER = 9

/** Rows of the room in tools/mascot.py. The last ones are the edge of the floor, which thins out like the grass next door. */
internal const val ROOM_HEIGHT = 39
internal const val EDGE_ROWS = 3

/** Rows that always show: the snacks, a bit of wall above and the edge below. */
private const val ROOM_ROWS = 22

/** Narrower than this, beside the button or alone, the large title would be cut short. */
private val ROOMY_BESIDE = 320.dp
private val ROOMY_ALONE = 180.dp

@Composable
internal fun CoffeeContent(state: Break, glasses: Int, goal: Int, next: NextGlass, sky: Sky, look: MascotLook, animated: Boolean) {
    val space = LocalSize.current
    val beside = space.width >= WidgetFormats.EXPANDED.width
    val padding = if (beside) 18.dp else 14.dp
    val below = (if (beside) maxOf(line(19) + line(13), 48.dp) else line(19) + line(13) + 8.dp + 48.dp) + 4.dp + padding
    val pixel = minOf((space.height - below) / ROOM_ROWS, space.width / SCENE_COLUMNS, LARGEST_PIXEL)
    val due = next == NextGlass.Now
    val roomy = space.width >= if (beside) ROOMY_BESIDE else ROOMY_ALONE
    val titleSize = if (roomy) 19 else 16

    // Same words as in the other widget: what comes next, and below how the day is going.
    @Composable
    fun Texts(modifier: GlanceModifier) = Column(modifier) {
        Row {
            when (next) {
                NextGlass.Now -> Title("Ora di bere", titleSize, WidgetColors.accent)
                is NextGlass.At -> {
                    Title("Acqua ", titleSize)
                    Title(next.moment.toLocalTime().text(), titleSize, WidgetColors.accent)
                }
                NextGlass.Tomorrow -> Title("Acqua domani", titleSize)
                NextGlass.Done -> Title("Fatto per oggi", titleSize)
                NextGlass.Free -> Title("Giorno libero", titleSize)
            }
        }
        Text("${glassCount(glasses, goal)} bicchieri", maxLines = 1, style = TextStyle(WidgetColors.secondary, 13.sp))
    }

    // Always there, or the scene would change size at every step.
    @Composable
    fun Button(modifier: GlanceModifier) {
        val place = modifier.height(48.dp).cornerRadius(24.dp).background(if (due) WidgetColors.text else WidgetColors.button)
        Box(if (state.step.isStill) place.clickable(actionRunCallback<BreakAction>()) else place, contentAlignment = Alignment.Center) {
            Text("Ho bevuto", maxLines = 1, style = TextStyle(if (due) WidgetColors.backdrop else WidgetColors.text, 14.sp, FontWeight.Medium))
        }
    }

    Fresh(listOf(state, glasses, goal, next, sky, look, animated, space, fontScale)) {
        Column(
            GlanceModifier.fillMaxSize().appWidgetBackground().cornerRadius(android.R.dimen.system_app_widget_background_radius).background(WidgetColors.backdrop)
                .clickable(actionStartActivity<MainActivity>(actionParametersOf(SCREEN to Screen.TODAY.name))),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (pixel >= SMALLEST_PIXEL) {
                val density = LocalContext.current.resources.displayMetrics.density
                Room(state, glasses, goal, sky, look, animated, (floor(pixel.value * density) / density).dp, GlanceModifier.fillMaxWidth().defaultWeight())
            }
            Column(GlanceModifier.fillMaxWidth().padding(padding, 4.dp, padding, padding)) {
                if (beside) {
                    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Texts(GlanceModifier.defaultWeight())
                        Button(GlanceModifier.width(if (roomy) 132.dp else 100.dp))
                    }
                } else {
                    Texts(GlanceModifier.fillMaxWidth())
                    Spacer(GlanceModifier.height(8.dp))
                    Button(GlanceModifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun Title(text: String, size: Int, color: ColorProvider = WidgetColors.text) =
    Text(text, maxLines = 1, style = TextStyle(color, size.sp, FontWeight.Bold))

/** The bottle of the cooler in tools/mascot.py: columns, rows, and where it is from the left and from the edge of the floor. */
internal const val BOTTLE_WIDTH = 6
internal const val BOTTLE_HEIGHT = 7
internal const val BOTTLE_LEFT = 3
internal const val BOTTLE_BOTTOM = 11

/** The water left. It changes light with the room, and goes down while the mascot drinks. */
@Composable
private fun Cooler(state: Break, glasses: Int, goal: Int, sky: Sky, animated: Boolean, size: GlanceModifier) {
    val context = LocalContext.current
    fun pick(levels: Int, level: Int) = context.resources.obtainTypedArray(levels).use { it.getResourceId(level, 0) }
    val before = coolerLevel(state.glassesBefore ?: glasses, goal)
    val drinking = state.step == BreakStep.DRINKING
    val still = when {
        sky.isDark && state.inBreakRoom -> R.array.cooler_lit
        sky == Sky.DAY -> R.array.cooler_day
        sky == Sky.SUNSET -> R.array.cooler_sunset
        sky == Sky.DUSK -> R.array.cooler_dusk
        else -> R.array.cooler_night
    }
    Image(ImageProvider(pick(still, if (drinking) coolerLevel(glasses, goal) else before)), null, size, ContentScale.FillBounds)
    val motion = when {
        !animated || state.breakRoom == null -> null
        // The level of before on top: when it goes, there is the new one.
        drinking -> if (sky.isDark) R.array.cooler_drink_lit else if (sky == Sky.SUNSET) R.array.cooler_drink_sunset else R.array.cooler_drink_day
        sky.isDark && state.step == BreakStep.ARRIVING -> if (sky == Sky.DUSK) R.array.cooler_on_dusk else R.array.cooler_on
        sky.isDark && state.step == BreakStep.COMING_BACK -> if (sky == Sky.DUSK) R.array.cooler_off_dusk else R.array.cooler_off
        else -> null
    }
    if (motion != null) AndroidRemoteViews(RemoteViews(context.packageName, pick(motion, before)), size)
}

/** Left to right: cooler, coffee, snacks, drinks. The mascot stops next to the cooler; without animations it is simply there. */
@Composable
private fun Room(state: Break, glasses: Int, goal: Int, sky: Sky, look: MascotLook, animated: Boolean, pixel: Dp, modifier: GlanceModifier) {
    val step = state.step
    val height = pixel * MASCOT_HEIGHT

    @Composable
    fun Place(left: Int, content: @Composable () -> Unit) = Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
        Box(GlanceModifier.padding(start = pixel * left, bottom = pixel * (EDGE_ROWS + 1))) { content() }
    }

    @Composable
    fun Figure(art: Int, still: Int) = Place(BESIDE_COOLER) { MascotFigure(look, if (animated) art else still, animated, height) }
    Box(modifier, contentAlignment = Alignment.BottomStart) {
        val size = GlanceModifier.size(pixel * PANORAMA, pixel * ROOM_HEIGHT)
        val dusk = sky == Sky.DUSK
        val background = when (sky) {
            Sky.DAY -> R.drawable.room
            Sky.SUNSET -> R.drawable.room_sunset
            Sky.DUSK -> if (state.inBreakRoom) R.drawable.room_lit_dusk else R.drawable.room_dusk
            Sky.NIGHT -> if (state.inBreakRoom) R.drawable.room_lit else R.drawable.room_night
        }
        Image(ImageProvider(background), "Area caffè", size, ContentScale.FillBounds)
        // After dark the light goes on when the mascot comes in, and off once it has left.
        val lights = when {
            !sky.isDark || !animated -> null
            step == BreakStep.ARRIVING -> if (dusk) R.layout.room_motion_on_dusk else R.layout.room_motion_on
            step == BreakStep.COMING_BACK && state.breakRoom != null -> if (dusk) R.layout.room_motion_off_dusk else R.layout.room_motion_off
            state.inBreakRoom || dusk -> null
            else -> R.layout.room_motion_night
        }
        if (lights != null) AndroidRemoteViews(RemoteViews(LocalContext.current.packageName, lights), size)
        Box(GlanceModifier.padding(start = pixel * BOTTLE_LEFT, bottom = pixel * (EDGE_ROWS + BOTTLE_BOTTOM))) {
            Cooler(state, glasses, goal, sky, animated, GlanceModifier.size(pixel * BOTTLE_WIDTH, pixel * BOTTLE_HEIGHT))
        }
        when (step) {
            BreakStep.WAITING -> Figure(R.array.mascot_greeting_layouts, R.array.mascot_greeting_0)
            BreakStep.DRINKING -> if (state.breakRoom != null) Place(BESIDE_COOLER) { DrinkingMascot(look, animated, height) }
            BreakStep.CHEERING -> Figure(R.array.mascot_party_layouts, R.array.mascot_party_0)
            BreakStep.ARRIVING, BreakStep.GOING_BACK -> if (animated) {
                val towardsRight = step.towardsRight(state.breakRoom)
                val layout = when {
                    step == BreakStep.GOING_BACK -> if (towardsRight) R.layout.widget_walk_out_right else R.layout.widget_walk_out_left
                    towardsRight -> R.layout.widget_walk_in_from_left
                    else -> R.layout.widget_walk_in_from_right
                }
                Walk(layout) { Place(if (towardsRight) BESIDE_COOLER - MIRROR_SHIFT else BESIDE_COOLER) { WalkingMascot(look, towardsRight, height) } }
            }
            else -> Unit
        }
    }
}

class BreakAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) = context.badgeApp.water.drink()
}

class CoffeeWidgetReceiver : BaseWidgetReceiver(CoffeeWidget())

/** Whether the break room is on the Home screen. */
fun Context.hasBreakRoom(): Boolean =
    AppWidgetManager.getInstance(this).getAppWidgetIds(ComponentName(this, CoffeeWidgetReceiver::class.java)).isNotEmpty()
