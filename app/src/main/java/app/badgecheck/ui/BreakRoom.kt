package app.badgecheck.ui

import android.content.Context
import android.graphics.drawable.AnimationDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.view.LayoutInflater
import android.widget.ProgressBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.badgecheck.R
import app.badgecheck.animationsEnabled
import app.badgecheck.badgeApp
import app.badgecheck.domain.Break
import app.badgecheck.domain.BreakStep
import app.badgecheck.domain.Sky
import app.badgecheck.domain.coolerLevel
import java.time.LocalDate
import kotlinx.coroutines.delay

/** Milliseconds the break room takes to slide over the office, and back. */
internal const val ROOM_SLIDE_MILLIS = 320

/**
 * The break room of the widget as it is right now, for the scene at the top of the app: the [room] itself and, once the
 * glasses of the day are known, the [water] left in the cooler. See [app.badgecheck.data.WaterBreak].
 */
internal class RoomArt(val room: ImageBitmap, val water: ImageBitmap?) {
    /** Whether the wall is light enough for dark icons in the status bar. */
    val light: Boolean get() = room.toPixelMap(0, 0, 1, 1)[0, 0].luminance() > 0.5f
}

/** One of the widget's animations, frame by frame and with how long each lasts. An empty frame shows what is underneath. */
private typealias Film = List<Pair<ImageBitmap?, Long>>

private fun Drawable?.film(): Film = (this as AnimationDrawable).let { frames ->
    List(frames.numberOfFrames) { (frames.getFrame(it) as? BitmapDrawable)?.bitmap?.asImageBitmap() to frames.getDuration(it).toLong() }
}

/** In a widget only a ProgressBar animates on its own: the animation is what it spins. */
private fun Context.film(layout: Int): Film = (LayoutInflater.from(this).inflate(layout, null) as ProgressBar).indeterminateDrawable.film()

private fun Context.image(drawable: Int): ImageBitmap = (getDrawable(drawable) as BitmapDrawable).bitmap.asImageBitmap()

private fun Context.pick(levels: Int, level: Int): Int = resources.obtainTypedArray(levels).use { it.getResourceId(level, 0) }

/** The frame of [film] to show now. It plays once, from when it is given, and stays on its last frame. */
@Composable
private fun playing(film: Film?): ImageBitmap? {
    var frame by remember(film) { mutableIntStateOf(0) }
    LaunchedEffect(film) {
        film?.forEachIndexed { n, (_, millis) ->
            frame = n
            delay(millis)
        }
    }
    return film?.getOrNull(frame)?.first
}

/**
 * Drawn as in the widget, with one difference: here the room only shows while the mascot is in it, so after dark the light
 * is always on. It flickers on as the mascot walks in, and the water goes down while it drinks.
 */
@Composable
internal fun roomArt(pause: Break, sky: Sky, today: LocalDate): RoomArt {
    val context = LocalContext.current
    // The dark theme has its own art.
    val theme = LocalConfiguration.current.uiMode
    val app = context.badgeApp
    val animated = context.animationsEnabled
    val glasses = remember(today) { app.water.observe(today) }.collectAsStateWithLifecycle(null).value?.count { it.date == today }
    val goal = app.settings.flow.collectAsStateWithLifecycle(null).value?.waterGoal
    val dusk = sky == Sky.DUSK
    val switchingOn = animated && sky.isDark && pause.step == BreakStep.ARRIVING
    val drinking = pause.step == BreakStep.DRINKING

    val still = remember(sky, theme) {
        context.image(
            when (sky) {
                Sky.DAY -> R.drawable.room
                Sky.SUNSET -> R.drawable.room_sunset
                Sky.DUSK -> R.drawable.room_lit_dusk
                Sky.NIGHT -> R.drawable.room_lit
            },
        )
    }
    val switch = remember(switchingOn, dusk, theme) {
        if (switchingOn) context.getDrawable(if (dusk) R.drawable.room_motion_on_dusk else R.drawable.room_motion_on).film() else null
    }
    val room = playing(switch) ?: still
    if (glasses == null || goal == null) return RoomArt(room, null)

    val before = coolerLevel(pause.glassesBefore ?: glasses, goal)
    val level = if (drinking) coolerLevel(glasses, goal) else before
    val stillWater = remember(sky, theme, level) {
        context.image(context.pick(if (sky.isDark) R.array.cooler_lit else if (sky == Sky.SUNSET) R.array.cooler_sunset else R.array.cooler_day, level))
    }
    // The level of before on top: when it goes, there is the new one.
    val motion = when {
        !animated -> null
        drinking -> if (sky.isDark) R.array.cooler_drink_lit else if (sky == Sky.SUNSET) R.array.cooler_drink_sunset else R.array.cooler_drink_day
        switchingOn -> if (dusk) R.array.cooler_on_dusk else R.array.cooler_on
        else -> null
    }
    val waterMotion = remember(motion, before, theme) { motion?.let { context.film(context.pick(it, before)) } }
    return RoomArt(room, playing(waterMotion) ?: stillWater)
}
