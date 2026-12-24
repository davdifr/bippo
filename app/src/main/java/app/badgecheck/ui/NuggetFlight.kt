package app.badgecheck.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.IntState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import app.badgecheck.animationsEnabled
import kotlinx.coroutines.delay

/** The row of the nugget at each step: from the ground it passes in front of the mascot, goes a little too far and settles above its head.
 * It is over the eyes for a single step. */
private val RISE = intArrayOf(17, 14, 10, 6, 3, 1, -1, -2, -2, -1)
private const val STEP_MILLIS = 50L
private const val READING_MILLIS = 1_100L
private const val LEAVING_STEPS = 4

private const val NOT_FOUND = -1
private val SETTLED = RISE.size
private val GONE = SETTLED + LEAVING_STEPS

/** Without animations it stays there for the whole party. */
private val STILL = GONE + 1

/** As tall as the nugget. Thin strokes with the shade on one side only: with an edge all around the plus turns into a diamond. */
private val PLUS_ONE = listOf(
    "..#.....#.",
    "..#....##.",
    "#####...#.",
    "..#.....#.",
    "..#....###",
)
private val WRITING = Color(0xFFFFC845)
private val WRITING_LOW = Color(0xFFE09A1F)
private val WRITING_SHADE = Color(0xFF7A4312)

/** The step of the nugget [found] at the clock-out, from the ground to the count next to the date. */
@Composable
fun nuggetFlight(found: Boolean): IntState {
    val step = remember(found) { mutableIntStateOf(if (found) 0 else NOT_FOUND) }
    val viewContext = LocalContext.current
    LaunchedEffect(found) {
        if (!found) return@LaunchedEffect
        if (!viewContext.animationsEnabled) {
            step.intValue = STILL
            return@LaunchedEffect
        }
        delay(150)
        for (n in 1 until SETTLED) {
            step.intValue = n
            delay(STEP_MILLIS)
        }
        step.intValue = SETTLED
        delay(READING_MILLIS)
        for (n in SETTLED + 1..GONE) {
            step.intValue = n
            delay(STEP_MILLIS)
        }
    }
    return step
}

/** From here on it is in the count, and the confetti can fall. */
fun nuggetCounted(step: Int): Boolean = step >= GONE

/** The nugget found by the [mascot], to be drawn in front of it, and on the same line what it is worth. */
internal fun nuggetFlight(step: Int, mascot: IntOffset, octopus: Boolean, groundRow: Int, plot: (Color, Int, Int) -> Unit) {
    if (step <= 0 || step == GONE) return
    val leaving = if (step in SETTLED until GONE) step - SETTLED else 0
    val row = if (step < SETTLED) RISE[step] else RISE.last() - leaving
    val alpha = 1f - leaving / LEAVING_STEPS.toFloat()
    // In the middle of the head, which is not in the same place for both.
    val left = mascot.x + if (octopus) 5 else 4
    NUGGET.forEach { color, x, y -> if (row + y <= groundRow) plot(color.copy(alpha = alpha), left + x, row + y) }
    if (step < SETTLED) return
    val writing = left - 3 - PLUS_ONE.first().length
    fun filled(x: Int, y: Int) = PLUS_ONE.getOrNull(y)?.getOrNull(x) == '#'
    for (y in PLUS_ONE.indices) for (x in 0..PLUS_ONE.first().length) {
        val color = when {
            filled(x, y) -> if (y < PLUS_ONE.lastIndex) WRITING else WRITING_LOW
            filled(x - 1, y) || filled(x, y - 1) || filled(x - 1, y - 1) -> WRITING_SHADE
            else -> continue
        }
        plot(color.copy(alpha = alpha), writing + x, row + y)
    }
}
