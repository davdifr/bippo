package app.badgecheck.ui

import android.content.Context
import android.graphics.drawable.AnimationDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import android.view.ContextThemeWrapper
import android.widget.ImageView
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.IntState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.badgecheck.R
import app.badgecheck.animationsEnabled
import app.badgecheck.badgeApp
import app.badgecheck.domain.Decoration
import app.badgecheck.domain.MascotForm
import app.badgecheck.domain.MascotLook
import app.badgecheck.domain.Mood
import app.badgecheck.domain.displayed
import app.badgecheck.domain.Sky
import app.badgecheck.domain.sky
import app.badgecheck.widget.MASCOT_HEIGHT
import app.badgecheck.widget.MASCOT_WIDTH
import app.badgecheck.widget.pick
import app.badgecheck.widget.style
import java.time.LocalDateTime
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** One pixel of the artwork; on the unfolded screen the scene with the mascot grows. */
private val PIXEL = 6.dp
private val LARGE_PIXEL = 10.dp

/** The confetti: how many, over how many steps the shower runs out, and the colours of the mascot's objects. */
private const val CONFETTI = 48
private const val FALL_STEPS = 70
private val CONFETTI_COLORS = listOf(Palette.sun, Color(0xFFF0563A), Color(0xFF3F7CF0), Color(0xFF3F9F4F))

/** Rows of sky: with the mascot, and on the screens where it is only a frame. */
private const val TALL_SKY = 17
private const val SHORT_SKY = 5
private const val GROUND_ROWS = 2
private const val FADE_ROWS = 3

/** Columns between one cloud and the next, and groups of stars that dim in turn. */
private const val CLOUD_SPACING = 25
private const val STAR_GROUPS = 11

/** The time, minute after minute, while the screen is visible. */
@Composable
fun currentTime(): LocalDateTime {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val time by produceState(LocalDateTime.now(), lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = LocalDateTime.now()
                delay(60_000L - System.currentTimeMillis() % 60_000L)
            }
        }
    }
    return time
}

/** The widget's sky, at the top of every screen and up under the status bar. The mascot stands above the content, at most [column] wide.
 * The [nugget] found today is at that step of its [nuggetFlight], and the confetti wait for it. */
@Composable
fun Scene(mood: Mood?, look: MascotLook?, time: LocalDateTime, withMascot: Boolean, short: Boolean, column: Dp, decorations: Set<Decoration>, nugget: IntState) {
    val sky = sky(time)
    val night = sky == Sky.NIGHT
    val darkTheme = isSystemInDarkTheme()
    val window = LocalActivity.current?.window
    val view = LocalView.current
    SideEffect {
        window?.let { WindowCompat.getInsetsController(it, view).isAppearanceLightStatusBars = !sky.isDark && !darkTheme }
    }
    val density = LocalDensity.current
    val space = LocalWindowInfo.current.containerDpSize
    val large = withMascot && space.width >= TWO_COLUMNS && space.height >= 700.dp
    val pixel = with(density) { (if (large) LARGE_PIXEL else PIXEL).toPx().roundToInt() }
    val rows = if (withMascot) TALL_SKY + GROUND_ROWS else if (short) 0 else SHORT_SKY
    val topInset = WindowInsets.statusBars.getTop(density)
    val background = colorResource(sky.pick(R.color.sky_day_background, R.color.sky_sunset_background, R.color.sky_dusk_background, R.color.sky_evening_background))
    val ground = colorResource(sky.pick(R.color.sky_day_ground, R.color.sky_sunset_ground, R.color.sky_dusk_ground, R.color.sky_evening_ground))
    // On the short sky of the other screens there is no horizon, and the background is enough.
    val bands = if (withMascot) sky.bands.map { (color, rows) -> colorResource(color) to rows } else emptyList()
    val stars = colorResource(if (sky == Sky.DUSK) R.color.sky_dusk_stars else R.color.sky_stars)
    // At dusk the sun is gone and the moon is not there yet.
    val celestialBody = when (sky) {
        Sky.DAY -> R.drawable.sky_piece_sun
        Sky.SUNSET -> R.drawable.sky_piece_setting_sun
        Sky.DUSK -> null
        Sky.NIGHT -> R.drawable.sky_piece_moon
    }?.let { ImageBitmap.imageResource(it) }
    val shootingStar = ImageBitmap.imageResource(R.drawable.sky_piece_shooting_star)
    val motion = skyMotion(night)
    val frames = decorationFrames(decorations, sky.isDark)
    val fallStep = confettiFall(mood == Mood.PARTY && (nugget.intValue < 0 || nuggetCounted(nugget.intValue)))
    val clouds = when (sky) {
        Sky.SUNSET -> listOf(R.drawable.sky_piece_cloud_sunset, R.drawable.sky_piece_big_cloud_sunset)
        Sky.DUSK -> listOf(R.drawable.sky_piece_cloud_dusk, R.drawable.sky_piece_big_cloud_dusk)
        else -> listOf(R.drawable.sky_piece_cloud, R.drawable.sky_piece_big_cloud)
    }.map { ImageBitmap.imageResource(it) }
    BoxWithConstraints(Modifier.fillMaxWidth().height(with(density) { (topInset + (rows + FADE_ROWS) * pixel).toDp() })) {
        val columns = ceil(constraints.maxWidth / pixel.toFloat()).toInt()
        val usedColumns = with(density) { minOf(columns, column.roundToPx() / pixel) }
        val left = (columns - usedColumns) / 2
        val mascot = IntOffset(left + usedColumns - MASCOT_WIDTH - 4, TALL_SKY + 1 - MASCOT_HEIGHT)
        Box(
            Modifier.fillMaxWidth().height(maxHeight).drawBehind {
                val grid = PixelGrid(this, pixel, topInset)
                val groundRow = if (withMascot) TALL_SKY else rows
                drawRect(background, size = Size(size.width, (topInset + groundRow * pixel).toFloat()))
                grid.bands(bands, columns, groundRow)
                if (withMascot) drawRect(ground, Offset(0f, (topInset + groundRow * pixel).toFloat()), Size(size.width, (GROUND_ROWS * pixel).toFloat()))
                grid.fade(if (withMascot) ground else background, rows, columns)
                val obstacles = buildList {
                    if (withMascot) {
                        add(IntRect(mascot, IntSize(MASCOT_WIDTH, MASCOT_HEIGHT)))
                        if (celestialBody != null) {
                            val position = IntOffset(left + 4, if (night) 2 else if (sky == Sky.SUNSET) groundRow - celestialBody.height else 3)
                            add(IntRect(position, IntSize(celestialBody.width, celestialBody.height)))
                            grid.draw(celestialBody, position)
                        }
                        decorations.forEach { add(IntRect(it.position(mascot), IntSize(it.art.width, it.art.height))) }
                    }
                }
                if (night) {
                    grid.stars(stars, columns, groundRow, obstacles, motion.dimmedGroup)
                    if (motion.shootingStarStep >= 0) {
                        val position = IntOffset(columns / 3 + motion.shootingStarStep * 2, 1 + motion.shootingStarStep)
                        if (position.y < groundRow - 2) grid.draw(shootingStar, position)
                    }
                } else {
                    // The first ones to come out, high up.
                    if (sky == Sky.DUSK) grid.stars(stars, columns, groundRow, obstacles, dimmedGroup = -1, few = true)
                    // The sky repeats every two clouds: that is where it can start over unnoticed.
                    val steps = motion.step % (2 * CLOUD_SPACING)
                    for (n in -2 - (left + 2 * CLOUD_SPACING) / CLOUD_SPACING..columns / CLOUD_SPACING + 1) {
                        val cloud = clouds[if (withMascot) Math.floorMod(n, 2) else 0]
                        val position = IntOffset(left + 14 + steps + n * CLOUD_SPACING, if (!withMascot) Math.floorMod(n, 2) * 2 - 1 else if (n % 2 == 0) 1 else -3)
                        // Above the mascot's head: lower down, behind the tail, they would look like a smudge.
                        grid.draw(cloud, position)
                    }
                }
                if (withMascot) {
                    decorations.forEach { grid.draw(it.frames[frames[it] ?: 0].art, it.position(mascot), lit = sky.isDark) }
                }
                if (withMascot && fallStep >= 0) grid.confetti(fallStep, columns, groundRow)
            },
        )
        if (withMascot && mood != null && look != null) {
            Mascot(
                mood,
                look,
                pixel,
                Modifier
                    .offset { IntOffset(mascot.x * pixel, topInset + mascot.y * pixel) }
                    .size(with(density) { (MASCOT_WIDTH * pixel).toDp() }, with(density) { (MASCOT_HEIGHT * pixel).toDp() }),
            )
        }
        if (withMascot) {
            Canvas(Modifier.fillMaxWidth().height(maxHeight)) {
                nuggetFlight(nugget.intValue, mascot, look?.form == MascotForm.OCTOPUS, TALL_SKY, PixelGrid(this, pixel, topInset)::plot)
            }
        }
    }
}

private const val BAND_LAP = 31
private const val BAND_STEP = 11

private fun Sky.pick(day: Int, sunset: Int, dusk: Int, night: Int) = when (this) {
    Sky.DAY -> day
    Sky.SUNSET -> sunset
    Sky.DUSK -> dusk
    Sky.NIGHT -> night
}

/** Colours and rows, from the ground up; above them goes the background. */
private val Sky.bands: List<Pair<Int, Int>>
    get() = when (this) {
        Sky.SUNSET -> listOf(R.color.sky_sunset_band_0 to 4, R.color.sky_sunset_band_1 to 5, R.color.sky_sunset_band_2 to 6)
        Sky.DUSK -> listOf(R.color.sky_dusk_band_0 to 3, R.color.sky_dusk_band_1 to 4, R.color.sky_dusk_band_2 to 6)
        else -> emptyList()
    }

/** [step] moves the clouds, [dimmedGroup] is the group of dimmed stars, [shootingStarStep] the position of the shooting star; -1 means none. */
private class SkyMotion {
    var step by mutableIntStateOf(0)
    var dimmedGroup by mutableIntStateOf(-1)
    var shootingStarStep by mutableIntStateOf(-1)
}

/** Moves only while the screen is visible, and never when animations are turned off system-wide. */
@Composable
private fun skyMotion(night: Boolean): SkyMotion {
    val motion = remember { SkyMotion() }
    val viewContext = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(night, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            motion.dimmedGroup = -1
            motion.shootingStarStep = -1
            if (!viewContext.animationsEnabled) return@repeatOnLifecycle
            var round = 0
            while (true) {
                delay(1_500)
                if (!night) {
                    motion.step++
                    continue
                }
                motion.dimmedGroup = (motion.dimmedGroup.coerceAtLeast(0) + 1 + (0 until STAR_GROUPS - 1).random()) % STAR_GROUPS
                delay(450)
                motion.dimmedGroup = -1
                if (round++ % 6 == 1) {
                    for (pixel in 0..9) {
                        motion.shootingStarStep = pixel
                        delay(70)
                    }
                    motion.shootingStarStep = -1
                }
            }
        }
    }
    return motion
}

/** The frame each decoration is on, none when still. Like the sky, they move only while visible and if animations are on. */
@Composable
private fun decorationFrames(decorations: Set<Decoration>, dark: Boolean): Map<Decoration, Int> {
    val current = remember { mutableStateMapOf<Decoration, Int>() }
    val viewContext = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(decorations, dark, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            current.clear()
            if (!viewContext.animationsEnabled) return@repeatOnLifecycle
            // The lamp only flickers when it is lit.
            decorations.filter { it != Decoration.LAMP || dark }.forEach { decoration ->
                launch {
                    while (true) {
                        decoration.frames.forEachIndexed { index, frame ->
                            current[decoration] = index
                            delay(frame.duration)
                        }
                    }
                }
            }
        }
    }
    return current
}

/** The step of the confetti shower once the party starts; -1 when nothing is falling. */
@Composable
private fun confettiFall(party: Boolean): Int {
    var step by remember { mutableIntStateOf(-1) }
    val viewContext = LocalContext.current
    LaunchedEffect(party) {
        if (party && viewContext.animationsEnabled) {
            // Whether there is a nugget to wait for is known a moment after the party starts.
            delay(300)
            for (n in 0..FALL_STEPS) {
                step = n
                delay(80)
            }
        }
        step = -1
    }
    return step
}

/** Draws in whole pixels, starting from the status bar. */
private class PixelGrid(private val canvas: DrawScope, private val pixel: Int, private val topInset: Int) {
    fun plot(color: Color, x: Int, y: Int) =
        canvas.drawRect(color, Offset((x * pixel).toFloat(), (topInset + y * pixel).toFloat()), Size(pixel.toFloat(), pixel.toFloat()))

    fun draw(image: ImageBitmap, position: IntOffset) = canvas.drawImage(
        image,
        dstOffset = IntOffset(position.x * pixel, topInset + position.y * pixel),
        dstSize = IntSize(image.width * pixel, image.height * pixel),
        filterQuality = FilterQuality.None,
    )

    fun draw(art: PixelArt, position: IntOffset, lit: Boolean = false) =
        art.forEach(lit) { color, x, y -> plot(color, position.x + x, position.y + y) }

    /** They sway as they fall and rest on the ground for a moment. */
    fun confetti(step: Int, columns: Int, groundRow: Int) {
        for (n in 0 until CONFETTI) {
            val y = minOf(step - n * 7 % 32 - 4, groundRow - 1 + n % 2)
            val x = (n * 37 + 11) % columns + if (y < groundRow - 1) (step + n) / 3 % 2 else 0
            if (y >= -4) plot(CONFETTI_COLORS[n % CONFETTI_COLORS.size], x, y)
        }
    }

    /** From the ground up, as in tools/mascot.py: here and there one is a row taller, like a low cloud. */
    fun bands(bands: List<Pair<Color, Int>>, columns: Int, groundRow: Int) {
        var start = 0
        bands.forEachIndexed { n, (color, tall) ->
            for (up in start..start + tall) for (x in 0 until columns) {
                val step = Math.floorMod(columns - 1 - x + n * 13, BAND_LAP) < BAND_STEP
                val lower = n > 0 && up == start && Math.floorMod(columns - 1 - x + (n - 1) * 13, BAND_LAP) < BAND_STEP
                if (!lower && (up < start + tall || step)) plot(color, x, groundRow - 1 - up)
            }
            start += tall
        }
    }

    /** The same dithering that separates the sky from the text in the widget. */
    fun fade(color: Color, row: Int, columns: Int) {
        for (x in 0 until columns) {
            if (x % 4 != 1) plot(color, x, row)
            if (x % 2 == 0) plot(color, x, row + 1)
            if (x % 4 == 3) plot(color, x, row + 2)
        }
    }

    /** One per cell, scattered but always the same, never touching moon and mascot nor under the system clock. */
    fun stars(color: Color, columns: Int, groundRow: Int, obstacles: List<IntRect>, dimmedGroup: Int, few: Boolean = false) {
        for (a in 0..columns / 9) {
            for (b in 0..groundRow / 6) {
                val pseudoRandom = Math.floorMod((a * a + 3) * (b * 29 + 17) + a * 23, 54)
                val (x, y) = a * 9 + pseudoRandom % 9 to b * 6 + pseudoRandom / 9
                if (few && (pseudoRandom % 3 != 0 || y >= groundRow - 9)) continue
                if (Math.floorMod(a * 5 + b * 3, STAR_GROUPS) != dimmedGroup && y < groundRow - 1 && obstacles.none { it.inflate(1).contains(IntOffset(x, y)) }) plot(color, x, y)
            }
        }
    }
}

/** To the left of the [mascot], feet on the same ground. */
private fun Decoration.position(mascot: IntOffset) = IntOffset(mascot.x - distance, mascot.y + MASCOT_HEIGHT - art.height)

private fun IntRect.inflate(by: Int) = IntRect(left - by, top - by, right + by, bottom + by)

/** Animated, still, and the face it makes when tapped: each is an array, with one version per shape and marking. */
private class MascotArt(val animated: Int, val still: Int, val happy: Int)

private val Mood.art: MascotArt
    get() = when (this) {
        Mood.GREETING -> MascotArt(R.array.mascot_greeting, R.array.mascot_greeting_0, R.array.mascot_greeting_2)
        Mood.WORK -> MascotArt(R.array.mascot_work, R.array.mascot_work_0, R.array.mascot_work_0)
        Mood.LUNCH -> MascotArt(R.array.mascot_lunch, R.array.mascot_lunch_0, R.array.mascot_lunch_3)
        Mood.PARTY -> MascotArt(R.array.mascot_party, R.array.mascot_party_0, R.array.mascot_party_0)
        Mood.BALL -> MascotArt(R.array.mascot_ball, R.array.mascot_ball_0, R.array.mascot_ball_2)
        Mood.COFFEE -> MascotArt(R.array.mascot_coffee, R.array.mascot_coffee_0, R.array.mascot_coffee_2)
        Mood.GAME -> MascotArt(R.array.mascot_game, R.array.mascot_game_0, R.array.mascot_game_5)
        Mood.DRAWING -> MascotArt(R.array.mascot_drawing, R.array.mascot_drawing_0, R.array.mascot_drawing_5)
        Mood.BOOK -> MascotArt(R.array.mascot_book, R.array.mascot_book_0, R.array.mascot_book_4)
        Mood.HEADPHONES -> MascotArt(R.array.mascot_headphones, R.array.mascot_headphones_0, R.array.mascot_headphones_3)
        Mood.NIGHT -> MascotArt(R.array.mascot_sleep, R.array.mascot_sleep_0, R.array.mascot_annoyed_1)
    }

/** The mascot of this phone; null while the settings are loading. */
@Composable
fun currentMascot(): MascotLook? {
    val app = LocalContext.current.badgeApp
    val prefs by app.settings.flow.collectAsStateWithLifecycle(null)
    return prefs?.mascot
}

/** What stands next to the mascot. */
@Composable
fun currentDecorations(): Set<Decoration> {
    val app = LocalContext.current.badgeApp
    val prefs by app.settings.flow.collectAsStateWithLifecycle(null)
    return prefs?.displayed.orEmpty()
}

/** The mascot standing still and waving, [pixel] for each one of the artwork. */
@Composable
fun MascotPortrait(look: MascotLook, pixel: Dp) = key(look) {
    AndroidView(
        { mascotView(it, look).apply { setImageResource(look.pick(context, R.array.mascot_greeting_0)) } },
        Modifier.size(pixel * MASCOT_WIDTH, pixel * MASCOT_HEIGHT),
    )
}

/** Its theme gives the art the colours of the coat. */
private fun mascotView(context: Context, look: MascotLook) = ImageView(ContextThemeWrapper(context, look.color.style)).apply {
    scaleType = ImageView.ScaleType.FIT_XY
    importantForAccessibility = ImageView.IMPORTANT_FOR_ACCESSIBILITY_NO
}

/** Two hops: how many pixels up, and for how many milliseconds. */
private val HOPS = listOf(1 to 60, 2 to 60, 3 to 120, 2 to 60, 1 to 60, 0 to 140)

private class Pose(val drawing: Int, val duration: Long, val side: Int = 0)

/** A sleeper does not want to be bothered: a dirty look, a shake, the pulsing anger mark, and back to sleep. The octopus also squirts ink. */
private fun annoyance(form: MascotForm) = buildList {
    add(Pose(R.array.mascot_annoyed_0, 500))
    for (side in listOf(-1, 1, -1, 1)) add(Pose(R.array.mascot_annoyed_1, 70, side))
    repeat(3) {
        add(Pose(R.array.mascot_annoyed_1, 300))
        add(Pose(R.array.mascot_annoyed_2, 220))
    }
    if (form == MascotForm.OCTOPUS) {
        add(Pose(R.array.mascot_annoyed_3, 200))
        add(Pose(R.array.mascot_annoyed_4, 350))
        add(Pose(R.array.mascot_annoyed_5, 300))
    }
    add(Pose(R.array.mascot_annoyed_0, 700))
}

/** The same animations as the widget, still when they are turned off system-wide. It reacts when tapped. */
@Composable
private fun Mascot(mood: Mood, look: MascotLook, pixel: Int, modifier: Modifier) {
    key(mood, look) {
        val art = mood.art
        val animations = LocalContext.current.animationsEnabled
        val normalImage = if (animations) art.animated else art.still
        var shownImage by remember { mutableIntStateOf(normalImage) }
        var lift by remember { mutableIntStateOf(0) }
        var shift by remember { mutableIntStateOf(0) }
        var reaction by remember { mutableStateOf<Job?>(null) }
        val scope = rememberCoroutineScope()
        val haptics = LocalHapticFeedback.current

        suspend fun react() {
            when {
                mood == Mood.NIGHT && animations -> for (pose in annoyance(look.form)) {
                    shownImage = pose.drawing
                    shift = pose.side
                    delay(pose.duration)
                }
                else -> {
                    shownImage = art.happy
                    if (animations) {
                        repeat(2) {
                            for ((pixels, duration) in HOPS) {
                                lift = pixels
                                delay(duration.toLong())
                            }
                        }
                    }
                    delay(600)
                }
            }
            shownImage = normalImage
        }

        AndroidView(
            { mascotView(it, look) },
            modifier
                .offset { IntOffset(shift * pixel, -lift * pixel) }
                .semantics { contentDescription = "Mascotte" }
                .clickable(interactionSource = null, indication = null, onClickLabel = "Stuzzicala") {
                    if (reaction?.isActive != true) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        reaction = scope.launch { react() }
                    }
                },
        ) { view ->
            // Reloaded only when it changes: otherwise the animation would restart at every hop.
            if (view.tag != shownImage) {
                view.tag = shownImage
                view.setImageResource(look.pick(view.context, shownImage))
                // Its own copy: hiding the shadow here must not hide it wherever else the same art is shown.
                view.drawable?.mutate()
                (view.drawable as? AnimationDrawable)?.start()
            }
            view.drawable?.showShadow(lift == 0)
        }
    }
}

/** The shadow on the ground is part of the art, and the whole art rises when the mascot hops: in the air it is left out. */
private fun Drawable.showShadow(shown: Boolean) {
    when (this) {
        is AnimationDrawable -> for (n in 0 until numberOfFrames) getFrame(n).showShadow(shown)
        is LayerDrawable -> findDrawableByLayerId(R.id.mascot_shadow)?.alpha = if (shown) 255 else 0
    }
}
