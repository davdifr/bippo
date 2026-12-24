package app.badgecheck.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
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
import app.badgecheck.domain.glassCount
import app.badgecheck.ui.MainActivity
import app.badgecheck.ui.Screen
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
        provideContent {
            val state by water.state.collectAsState()
            val now by timeClock.now.collectAsState()
            val today = now.toLocalDate()
            // Filtered, or just after midnight yesterday's would show for an instant.
            val glasses = remember(today) { water.observe(today) }.collectAsState(initialGlasses).value.count { it.date == today }
            val prefs by settings.flow.collectAsState(initialPrefs)
            CoffeeContent(state, glasses, prefs.waterGoal, prefs.mascot ?: MascotLook.ORIGINAL, context.animationsEnabled)
        }
    }
}

/** Columns to the left of the mascot: just past the cooler. */
private const val BESIDE_COOLER = 9

@Composable
internal fun CoffeeContent(state: Break, glasses: Int, goal: Int, look: MascotLook, animated: Boolean) {
    val space = LocalSize.current
    val beside = space.width >= WidgetFormats.EXPANDED.width
    val padding = if (beside) 18.dp else 14.dp
    val below = (if (beside) maxOf(line(19) + line(13), 48.dp) else line(19) + 8.dp + 48.dp) + 4.dp + padding
    val pixel = minOf((space.height - below) / SCENE_ROWS, space.width / SCENE_COLUMNS, LARGEST_PIXEL)
    val step = state.step
    val count = glassCount(glasses, goal)
    val title = when (step) {
        BreakStep.OFFICE -> if (beside) "Area caffè" else "Acqua $count"
        BreakStep.LEAVING, BreakStep.ARRIVING -> "Bippo arriva"
        BreakStep.WAITING -> "Ora di bere"
        BreakStep.DRINKING -> "Glu glu glu"
        BreakStep.CHEERING -> "Ben fatto!"
        BreakStep.GOING_BACK, BreakStep.COMING_BACK -> "A dopo!"
    }
    val button = when (step) {
        BreakStep.OFFICE -> "Ho bevuto"
        BreakStep.WAITING -> "Bevuto"
        // A number alone would mean nothing on a button.
        else -> if (glasses > goal) "$count bicchieri" else count
    }

    @Composable
    fun Texts(modifier: GlanceModifier) = Column(modifier) {
        Text(title, maxLines = 1, style = TextStyle(if (step == BreakStep.WAITING) WidgetColors.accent else WidgetColors.text, 19.sp, FontWeight.Bold))
        if (beside) Text("$count bicchieri", maxLines = 1, style = TextStyle(WidgetColors.secondary, 13.sp))
    }

    // Always there, or the scene would change size at every step.
    @Composable
    fun Button(modifier: GlanceModifier) {
        val inviting = step == BreakStep.WAITING
        val place = modifier.height(48.dp).cornerRadius(24.dp).background(if (inviting) WidgetColors.text else WidgetColors.button)
        Box(if (step.isStill) place.clickable(actionRunCallback<BreakAction>()) else place, contentAlignment = Alignment.Center) {
            Text(button, maxLines = 1, style = TextStyle(if (inviting) WidgetColors.backdrop else WidgetColors.text, 14.sp, FontWeight.Medium))
        }
    }

    Fresh(listOf(state, glasses, goal, look, animated, space, fontScale)) {
        Column(
            GlanceModifier.fillMaxSize().appWidgetBackground().cornerRadius(android.R.dimen.system_app_widget_background_radius).background(WidgetColors.backdrop)
                .clickable(actionStartActivity<MainActivity>(actionParametersOf(SCREEN to Screen.TODAY.name))),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (pixel >= SMALLEST_PIXEL) {
                val density = LocalContext.current.resources.displayMetrics.density
                Room(state, look, animated, (floor(pixel.value * density) / density).dp, GlanceModifier.fillMaxWidth().defaultWeight())
            }
            Column(GlanceModifier.fillMaxWidth().padding(padding, 4.dp, padding, padding)) {
                if (beside) {
                    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Texts(GlanceModifier.defaultWeight())
                        Button(GlanceModifier.width(132.dp))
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

/** Left to right: cooler, coffee, snacks, drinks. The mascot stops next to the cooler; without animations it is simply there. */
@Composable
private fun Room(state: Break, look: MascotLook, animated: Boolean, pixel: Dp, modifier: GlanceModifier) {
    val step = state.step
    val height = pixel * MASCOT_HEIGHT

    @Composable
    fun Place(left: Int, content: @Composable () -> Unit) = Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
        Box(GlanceModifier.padding(start = pixel * left, bottom = pixel)) { content() }
    }

    @Composable
    fun Figure(art: Int, still: Int) = Place(BESIDE_COOLER) { MascotFigure(look, if (animated) art else still, animated, height) }
    Box(modifier, contentAlignment = Alignment.BottomStart) {
        Image(ImageProvider(R.drawable.room), "Area caffè", GlanceModifier.size(pixel * PANORAMA, pixel * SKY_HEIGHT), ContentScale.FillBounds)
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
