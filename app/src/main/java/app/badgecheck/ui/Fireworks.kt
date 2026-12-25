package app.badgecheck.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.IntState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.badgecheck.animationsEnabled
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

/** Milliseconds of one show: the lights go down, the rockets go up one after the other, and after the finale the lights come back. */
private const val DIM = 500
private const val LIGHTS_BACK = 900
internal const val SHOW_END = 8_700

/** How long the sky rests before the first show and between one and the next. */
private const val FIRST_WAIT_MILLIS = 1_200L
private const val REST_MILLIS = 20_000L

private val CREAM = Color(0xFFFFF1C2)

/** Bright for the head of a spark, deep for its tail. */
private class Tint(val bright: Color, val deep: Color)

private val TINTS = listOf(
    Tint(Color(0xFFFF6B8B), Color(0xFFD92F5E)),
    Tint(Color(0xFF5B9BFF), Color(0xFF2C5FD6)),
    Tint(Color(0xFFFFC845), Color(0xFFE09A1F)),
    Tint(Color(0xFF5FD07A), Color(0xFF2C8F48)),
    Tint(Color(0xFFB58CFF), Color(0xFF7B4BD9)),
)

/** A rocket: when it bursts, how far along the sky, on which row, how wide and in which of the [TINTS]. */
private class Rocket(val at: Int, val x: Float, val row: Int, val radius: Float, val tint: Int)

private val ROCKETS = listOf(
    Rocket(600, 0.14f, 3, 10f, 0),
    Rocket(1_000, 0.90f, 0, 9f, 1),
    Rocket(1_550, 0.46f, 0, 11f, 4),
    Rocket(2_050, 0.05f, 5, 9f, 3),
    Rocket(2_450, 0.66f, -1, 10f, 0),
    Rocket(2_950, 0.18f, 2, 11f, 1),
    Rocket(3_400, 0.95f, 2, 10f, 2),
    Rocket(3_900, 0.60f, -2, 10f, 3),
    Rocket(4_300, 0.38f, 2, 11f, 4),
    Rocket(4_800, 0.80f, -1, 10f, 1),
    Rocket(5_250, 0.24f, 1, 11f, 0),
    // The grand finale.
    Rocket(5_800, 0.12f, 3, 12f, 2),
    Rocket(5_950, 0.90f, 1, 11f, 4),
    Rocket(6_150, 0.62f, -2, 11f, 0),
    Rocket(6_350, 0.44f, 3, 11f, 3),
    Rocket(6_500, 0.76f, -1, 11f, 1),
    Rocket(6_700, 0.17f, 0, 12f, 4),
)

/** How long a rocket climbs before it bursts, and how long the burst lasts. */
private const val CLIMB = 550
private const val BURST_LIFE = 1_350

/**
 * Where the time of the show is while it is [on] and the app is in view; -1 between one show and the next, and with animations turned off.
 * Read it only while drawing, or everything recomposes at each frame.
 */
@Composable
internal fun fireworksTime(on: Boolean): IntState {
    val time = remember { mutableIntStateOf(-1) }
    val viewContext = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(on, lifecycle) {
        time.intValue = -1
        if (!on || !viewContext.animationsEnabled) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            try {
                delay(FIRST_WAIT_MILLIS)
                while (true) {
                    val start = withFrameMillis { it }
                    while (time.intValue < SHOW_END) withFrameMillis { time.intValue = (it - start).toInt() }
                    time.intValue = -1
                    delay(REST_MILLIS)
                }
            } finally {
                time.intValue = -1
            }
        }
    }
    return time
}

/** How dark it gets around the mascot, from 0 to 1: fireworks need the night, even at three in the afternoon. */
internal fun fireworksDarkness(time: Int): Float = when {
    time < 0 -> 0f
    time < DIM -> time / DIM.toFloat()
    else -> ((SHOW_END - time) / LIGHTS_BACK.toFloat()).coerceIn(0f, 1f)
}

/** The light each burst throws on the sky, and how strong it still is. */
internal fun fireworksGlow(time: Int, light: (Color, Float) -> Unit) {
    if (time < 0) return
    ROCKETS.forEach { rocket ->
        val since = time - rocket.at
        if (since in 0 until 420) light(TINTS[rocket.tint].bright, 0.16f * (1f - since / 420f))
    }
}

/** The whole show at [time], in whole pixels, over all the [columns] and never below the [groundRow]. */
internal fun fireworks(time: Int, columns: Int, groundRow: Int, plot: (Color, Int, Int) -> Unit) {
    if (time < 0) return
    val sky = { color: Color, x: Float, y: Float -> if (y.roundToInt() < groundRow) plot(color, x.roundToInt(), y.roundToInt()) }
    ROCKETS.forEachIndexed { n, rocket ->
        val x = rocket.x * columns
        val tint = TINTS[rocket.tint]
        climb(time - rocket.at + CLIMB, x, rocket.row.toFloat(), groundRow, tint, sky)
        burst(time - rocket.at, x, rocket.row.toFloat(), rocket.radius, tint, TINTS[(rocket.tint + 2) % TINTS.size], n, sky)
    }
}

/** Fast at first, then slower and slower. */
private fun rise(time: Int, row: Float, groundRow: Int): Float {
    val left = 1f - time / CLIMB.toFloat()
    return row + (groundRow - row) * left * left
}

/** The trail of what goes up, with sparks that come off it. */
private fun climb(time: Int, x: Float, row: Float, groundRow: Int, tint: Tint, plot: (Color, Float, Float) -> Unit) {
    if (time !in 0 until CLIMB) return
    for (n in 0..7) {
        val before = time - n * 28
        if (before < 0) break
        val sway = if (n > 2) ((time / 40 + n) % 3 - 1).toFloat() else 0f
        plot(if (n == 0) CREAM else if (n < 4) tint.bright else tint.deep, x + sway, rise(before, row, groundRow) + n / 3)
    }
}

/** It opens at once, slows down, falls and goes out twinkling. Two circles, one inside the other, and each spark drags its tail. */
private fun burst(time: Int, x: Float, y: Float, radius: Float, tint: Tint, inner: Tint, seed: Int, plot: (Color, Float, Float) -> Unit) {
    if (time !in 0 until BURST_LIFE) return
    if (time < 90) {
        for (dy in -2..2) for (dx in -2..2) if (dx * dx + dy * dy <= 5) plot(Color.White, x + dx, y + dy)
        return
    }
    val rays = 28
    for (ray in 0 until rays) {
        val chance = Math.floorMod(ray * 37 + seed * 53, 19) / 19f
        val outer = ray % 2 == 0
        val reach = radius * if (outer) 0.94f + chance * 0.12f else 0.52f
        val sparkTint = if (outer) tint else inner
        val angle = 2 * PI.toFloat() * (ray + seed % 3 * 0.33f) / rays
        val dying = time > BURST_LIFE * (0.55f + chance * 0.3f)
        if (dying && (time / 70 + ray) % 2 == 0) continue
        for (tail in 3 downTo 0) {
            val seconds = (time - tail * 45) / 1000f
            if (seconds <= 0f || dying && tail > 0) continue
            val far = reach * (1 - exp(-4.2f * seconds))
            val color = if (tail == 0) (if (time < 260) CREAM else sparkTint.bright) else sparkTint.deep
            plot(color, x + cos(angle) * far, y + sin(angle) * far + 5.5f * seconds * seconds)
        }
    }
}
