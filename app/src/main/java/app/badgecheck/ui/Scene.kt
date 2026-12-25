package app.badgecheck.ui

import android.content.Context
import android.graphics.drawable.AnimationDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import android.view.ContextThemeWrapper
import android.widget.ImageView
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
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
import app.badgecheck.domain.Break
import app.badgecheck.domain.BreakStep
import app.badgecheck.domain.Decoration
import app.badgecheck.domain.LavaColor
import app.badgecheck.domain.Festivity
import app.badgecheck.domain.MascotForm
import app.badgecheck.domain.festivity
import app.badgecheck.domain.MascotLook
import app.badgecheck.domain.Mood
import app.badgecheck.domain.Side
import app.badgecheck.domain.displayed
import app.badgecheck.domain.Sky
import app.badgecheck.domain.sky
import app.badgecheck.widget.BESIDE_COOLER
import app.badgecheck.widget.BOTTLE_BOTTOM
import app.badgecheck.widget.BOTTLE_HEIGHT
import app.badgecheck.widget.BOTTLE_LEFT
import app.badgecheck.widget.EDGE_ROWS
import app.badgecheck.widget.MASCOT_HEIGHT
import app.badgecheck.widget.MASCOT_WIDTH
import app.badgecheck.widget.MIRROR_SHIFT
import app.badgecheck.widget.PANORAMA
import app.badgecheck.widget.ROOM_HEIGHT
import app.badgecheck.widget.leftBehind
import app.badgecheck.widget.pick
import app.badgecheck.widget.shift
import app.badgecheck.widget.style
import java.time.LocalDateTime
import kotlin.math.abs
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
private val SNOW = Color(0xF2FFFFFF)
private val CONFETTI_COLORS = listOf(Palette.sun, Color(0xFFF0563A), Color(0xFF3F7CF0), Color(0xFF3F9F4F))

/** Rows of sky: with the mascot, and on the screens where it is only a frame. */
private const val TALL_SKY = 17
private const val SHORT_SKY = 5
private const val GROUND_ROWS = 2
private const val FADE_ROWS = 3

/** Rows of the break room above its floor, which is level with the ground here: the mascot stands on both the same way. */
private const val ROOM_ABOVE = ROOM_HEIGHT - EDGE_ROWS - GROUND_ROWS

/** Past its right end the wall of the room goes on: two lamps at a time. */
private const val WALL_LAP = 58

/** Columns the mascot walks in a second, when the time it has allows it. */
private const val WALK_SPEED = 14f

/** Columns kept clear at either end of the scene, before the sun and after the mascot; fewer when the things on show need the room.
 * The mascot can go nearer the edge than the sun: the last columns of its art are empty, past the tip of the tail. */
private const val SIDE_MARGIN = 4
private const val SNUG_SKY_MARGIN = 2
private const val SNUG_MASCOT_MARGIN = 1

/** The widest thing in the sky, the moon: the room is worked out on it at any hour, or the mascot would move when night falls. */
private const val SKY_BODY = 11

/** Pixels on either side of the lava lamp that still count as touching it. */
private const val LAVA_REACH = 2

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
 * The [nugget] found today is at that step of its [nuggetFlight], and the confetti wait for it.
 * When the mascot goes for a drink the scene follows it to the break room, and back. */
@Composable
fun Scene(mood: Mood?, look: MascotLook?, time: LocalDateTime, withMascot: Boolean, short: Boolean, column: Dp, decorations: Set<Decoration>, lava: LavaColor, nugget: IntState) {
    val sky = sky(time)
    val night = sky == Sky.NIGHT
    val darkTheme = isSystemInDarkTheme()
    val window = LocalActivity.current?.window
    val view = LocalView.current
    val context = LocalContext.current
    val animated = context.animationsEnabled
    val pause by context.badgeApp.water.state.collectAsStateWithLifecycle()
    val room = if (withMascot) roomArt(pause, sky, time.toLocalDate()) else null
    // How much of the scene the room takes: it slides in when the mascot gets there, and out when it has left.
    val roomShare by animateFloatAsState(if (pause.inBreakRoom) 1f else 0f, tween(if (animated) ROOM_SLIDE_MILLIS else 0, easing = LinearEasing), label = "room")
    SideEffect {
        val light = if (room != null && roomShare > 0.5f) room.light else !sky.isDark && !darkTheme
        window?.let { WindowCompat.getInsetsController(it, view).isAppearanceLightStatusBars = light }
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
    val festivity = if (withMascot) festivity(time.toLocalDate()) else null
    val fallStep = confettiFall(mood == Mood.PARTY && (nugget.intValue < 0 || nuggetCounted(nugget.intValue)), festivity == Festivity.NEW_YEAR)
    // What moves on a feast day, the lights of the tree and the snow, goes by the same clock.
    val festiveStep = festiveStep(festivity == Festivity.CHRISTMAS)
    val guest = festivity?.things?.let { it.getOrNull(if (festiveStep < 0) 0 else festiveStep / LIGHTS_TURN % it.size) }
    val clouds = when (sky) {
        Sky.SUNSET -> listOf(R.drawable.sky_piece_cloud_sunset, R.drawable.sky_piece_big_cloud_sunset)
        Sky.DUSK -> listOf(R.drawable.sky_piece_cloud_dusk, R.drawable.sky_piece_big_cloud_dusk)
        else -> listOf(R.drawable.sky_piece_cloud, R.drawable.sky_piece_big_cloud)
    }.map { ImageBitmap.imageResource(it) }
    BoxWithConstraints(Modifier.fillMaxWidth().height(with(density) { (topInset + (rows + FADE_ROWS) * pixel).toDp() })) {
        val columns = ceil(constraints.maxWidth / pixel.toFloat()).toInt()
        val usedColumns = with(density) { minOf(columns, column.roundToPx() / pixel) }
        val left = (columns - usedColumns) / 2
        val roomy = remember(decorations, festivity) { corner(decorations, guest = guest) }
        val snug = 2 * SIDE_MARGIN + SKY_BODY + 1 + roomy.width + MASCOT_WIDTH > usedColumns
        val corner = if (snug) {
            remember(decorations, festivity, usedColumns) {
                val close = corner(decorations, snug = true, guest = guest)
                // Not even close together: for the day the guest takes the place of the plant.
                if (SNUG_SKY_MARGIN + SKY_BODY + close.width + MASCOT_WIDTH + SNUG_MASCOT_MARGIN > usedColumns) corner(decorations, snug = true, guest = guest, instead = true) else close
            }
        } else {
            roomy
        }
        val skyMargin = if (snug) SNUG_SKY_MARGIN else SIDE_MARGIN
        val mascot = IntOffset(left + usedColumns - MASCOT_WIDTH - if (snug) SNUG_MASCOT_MARGIN else SIDE_MARGIN, TALL_SKY + 1 - MASCOT_HEIGHT)
        fun Spot.of(art: PixelArt) = IntOffset(mascot.x + x, mascot.y + MASCOT_HEIGHT - lift - art.height)
        // The room comes in from its side, as if the eye followed the mascot there. Up to the seam it is the office, or the other way round.
        val roomColumns = if (room != null) (roomShare * columns).roundToInt() else 0
        val roomOnRight = pause.breakRoom != Side.LEFT
        val seam = (if (roomOnRight) columns - roomColumns else roomColumns) * pixel.toFloat()
        fun DrawScope.office(draw: DrawScope.() -> Unit) {
            if (roomColumns < columns) clipRect(left = if (roomOnRight) 0f else seam, right = if (roomOnRight) seam else size.width, block = draw)
        }
        Box(
            Modifier.fillMaxWidth().height(maxHeight).drawBehind {
                val grid = PixelGrid(this, pixel, topInset)
                if (room != null && roomColumns > 0) {
                    clipRect(left = if (roomOnRight) seam else 0f, right = if (roomOnRight) size.width else seam) { grid.room(room, TALL_SKY, columns) }
                }
            }.drawBehind { office {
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
                            val position = IntOffset(left + skyMargin, if (night) 2 else if (sky == Sky.SUNSET) groundRow - celestialBody.height else 3)
                            add(IntRect(position, IntSize(celestialBody.width, celestialBody.height)))
                            grid.draw(celestialBody, position)
                        }
                        corner.places.forEach { (thing, spot) -> add(IntRect(spot.of(thing.art), IntSize(thing.art.width, thing.art.height))) }
                        // No star between the legs of the table either.
                        corner.table?.let { add(IntRect(it.spot.of(it.art), IntSize(it.art.width, it.art.height))) }
                        if (guest != null) corner.guest?.let { add(IntRect(it.of(guest), IntSize(guest.width, guest.height))) }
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
                    // In the dark the lava lamp sheds its colour around: under everything else, which stands in front of it.
                    corner.places[Decoration.LAVA_LAMP]?.takeIf { sky.isDark }?.of(Decoration.LAVA_LAMP.art)?.let { lamp ->
                        LAVA_GLOW.forEach { (x, y, strength) -> grid.plot(lava.wax.copy(alpha = strength), lamp.x + x, lamp.y + y) }
                    }
                    // Under the mascot's feet, on the grass: a little wider than where it stands.
                    if (Decoration.RUG in decorations) grid.draw(Decoration.RUG.art, IntOffset(mascot.x - 1, groundRow))
                    corner.table?.let { grid.draw(it.art, it.spot.of(it.art)) }
                    corner.places.forEach { (thing, spot) ->
                        val art = thing.frames(sky.isDark).let { it.getOrElse(frames[thing] ?: 0) { _ -> it.first() } }.art
                        grid.draw(art, spot.of(art), lit = sky.isDark, lava = lava)
                    }
                    if (guest != null) corner.guest?.let { grid.draw(guest, it.of(guest)) }
                    if (festiveStep >= 0) grid.snow(festiveStep, columns, groundRow)
                }
                if (withMascot && fallStep >= 0) grid.confetti(fallStep, columns, groundRow)
            } },
        )
        // Only while the whole scene is the office: the room slides over the lamp.
        corner.places[Decoration.LAVA_LAMP]?.takeIf { withMascot && roomColumns == 0 }?.of(Decoration.LAVA_LAMP.art)?.let { lamp ->
            val art = Decoration.LAVA_LAMP.art
            LavaSwitch(
                lava,
                Modifier
                    .offset { IntOffset((lamp.x - LAVA_REACH) * pixel, topInset + lamp.y * pixel) }
                    .size(with(density) { ((art.width + 2 * LAVA_REACH) * pixel).toDp() }, with(density) { (art.height * pixel).toDp() }),
            )
        }
        val step = pause.step
        // While it walks out and back in, what it was busy with waits on the ground.
        val walksInOffice = animated && pause.breakRoom != null && (step == BreakStep.LEAVING || step == BreakStep.COMING_BACK)
        if (withMascot && mood != null && look != null) {
            val size = Modifier.size(with(density) { (MASCOT_WIDTH * pixel).toDp() }, with(density) { (MASCOT_HEIGHT * pixel).toDp() })
            fun at(column: Int) = Modifier.offset { IntOffset(column * pixel, topInset + mascot.y * pixel) }.then(size)
            when {
                step == BreakStep.OFFICE || !animated && step.inOffice && pause.breakRoom != null -> Mascot(mood, look, pixel, at(mascot.x))
                // Without a room to go to it drinks where it is.
                pause.breakRoom == null -> Figure(look, if (animated) R.array.mascot_drink else R.array.mascot_drink_0, at(mascot.x))
                // Without animations it does not walk: it is next to the cooler for as long as the trip lasts.
                !animated || !step.walks -> Figure(look, step.pose(animated), at(BESIDE_COOLER))
                else -> key(step) {
                    val towardsRight = step.towardsRight(pause.breakRoom)
                    val leaving = step == BreakStep.LEAVING || step == BreakStep.GOING_BACK
                    val place = if (step.inOffice) mascot.x else BESIDE_COOLER
                    // Mirrored, the body is further right in its art.
                    val standing = (place - if (towardsRight) MIRROR_SHIFT else 0).toFloat()
                    val edge = if (towardsRight == leaving) columns.toFloat() else -MASCOT_WIDTH.toFloat()
                    // On its way in it waits for the scene to change.
                    val wait = if (leaving) 0 else ROOM_SLIDE_MILLIS
                    val time = ((step.seconds(pause.breakRoom) ?: 0.0) * 1000).toInt() - wait
                    Walker(
                        look, towardsRight, if (leaving) standing else edge, if (leaving) edge else standing, wait, time,
                        rest = at(place).takeIf { !leaving },
                        place = { column -> Modifier.offset { IntOffset((column() * pixel).roundToInt(), topInset + mascot.y * pixel) }.then(size) },
                    )
                }
            }
        }
        if (withMascot) {
            val theme = LocalConfiguration.current.uiMode
            val left = if (walksInOffice && mood != null && look != null) leftBehind(mood, look.form)?.second else null
            val leftImage = left?.let { remember(it, theme) { (context.getDrawable(it) as BitmapDrawable).bitmap.asImageBitmap() } }
            Canvas(Modifier.fillMaxWidth().height(maxHeight)) {
                val grid = PixelGrid(this, pixel, topInset)
                // In front, as when it works: hidden behind the mascot and then uncovered, they would seem to grow.
                if (leftImage != null && mood != null && look != null) office { grid.draw(leftImage, IntOffset(mascot.x + look.form.shift(mood), mascot.y)) }
                nuggetFlight(nugget.intValue, mascot, look?.form == MascotForm.OCTOPUS, TALL_SKY, grid::plot)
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
            decorations.filter { (it != Decoration.LAMP || dark) && it.frames(dark).size > 1 }.forEach { decoration ->
                launch {
                    while (true) {
                        decoration.frames(dark).forEachIndexed { index, frame ->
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

/** The step of the confetti shower once the party starts; -1 when nothing is falling. On a [festive] day it comes back every so often. */
@Composable
private fun confettiFall(party: Boolean, festive: Boolean): Int {
    var step by remember { mutableIntStateOf(-1) }
    val viewContext = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(party, festive, lifecycle) {
        suspend fun shower() {
            for (n in 0..FALL_STEPS) {
                step = n
                delay(80)
            }
            step = -1
        }
        if (party && viewContext.animationsEnabled) {
            // Whether there is a nugget to wait for is known a moment after the party starts.
            delay(300)
            shower()
        } else if (festive && viewContext.animationsEnabled) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    delay(1_200)
                    shower()
                    delay(FESTIVE_PAUSE_MILLIS)
                }
            }
        }
        step = -1
    }
    return step
}

/** How long the sky stays clear between two showers of the new year. */
private const val FESTIVE_PAUSE_MILLIS = 24_000L

/** One step of the snow, and how many of them the lights of the tree stay as they are. */
private const val SNOW_MILLIS = 320L
private const val LIGHTS_TURN = 3

/** Counts up while it is [snowing] and the app is in view; -1 otherwise, and with animations turned off. */
@Composable
private fun festiveStep(snowing: Boolean): Int {
    var step by remember { mutableIntStateOf(-1) }
    val viewContext = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(snowing, lifecycle) {
        step = -1
        if (snowing && viewContext.animationsEnabled) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    step = (step + 1) % 1_000_000
                    delay(SNOW_MILLIS)
                }
            }
        }
    }
    return step
}

/** Draws in whole pixels, starting from the status bar. */
internal class PixelGrid(private val canvas: DrawScope, private val pixel: Int, private val topInset: Int) {
    fun plot(color: Color, x: Int, y: Int) =
        canvas.drawRect(color, Offset((x * pixel).toFloat(), (topInset + y * pixel).toFloat()), Size(pixel.toFloat(), pixel.toFloat()))

    fun draw(image: ImageBitmap, position: IntOffset) = canvas.drawImage(
        image,
        dstOffset = IntOffset(position.x * pixel, topInset + position.y * pixel),
        dstSize = IntSize(image.width * pixel, image.height * pixel),
        filterQuality = FilterQuality.None,
    )

    fun draw(art: PixelArt, position: IntOffset, lit: Boolean = false, lava: LavaColor = LavaColor.PINK) =
        art.forEach(lit, lava) { color, x, y -> plot(color, position.x + x, position.y + y) }

    /** The break room from the left edge, its floor on [groundRow]. Above it the wall goes on, as far up as the status bar needs. */
    fun room(art: RoomArt, groundRow: Int, columns: Int) {
        val top = groundRow - ROOM_ABOVE
        fun strip(left: Int, from: Int, wide: Int) {
            val place = IntOffset(left * pixel, topInset + top * pixel)
            if (place.y > 0) canvas.drawImage(art.room, IntOffset(from, 0), IntSize(wide, 1), IntOffset(place.x, 0), IntSize(wide * pixel, place.y), filterQuality = FilterQuality.None)
            canvas.drawImage(art.room, IntOffset(from, 0), IntSize(wide, ROOM_HEIGHT), place, IntSize(wide * pixel, ROOM_HEIGHT * pixel), filterQuality = FilterQuality.None)
        }
        strip(0, 0, PANORAMA)
        for (left in PANORAMA until columns step WALL_LAP) strip(left, PANORAMA - WALL_LAP, WALL_LAP)
        art.water?.let { draw(it, IntOffset(BOTTLE_LEFT, top + ROOM_HEIGHT - EDGE_ROWS - BOTTLE_BOTTOM - BOTTLE_HEIGHT)) }
    }

    /** They sway as they fall and rest on the ground for a moment. */
    fun confetti(step: Int, columns: Int, groundRow: Int) {
        for (n in 0 until CONFETTI) {
            val y = minOf(step - n * 7 % 32 - 4, groundRow - 1 + n % 2)
            val x = (n * 37 + 11) % columns + if (y < groundRow - 1) (step + n) / 3 % 2 else 0
            if (y >= -4) plot(CONFETTI_COLORS[n % CONFETTI_COLORS.size], x, y)
        }
    }

    /** Sparse and unhurried, some flakes slower than others; each sways a little and is gone as it reaches the grass. */
    fun snow(step: Int, columns: Int, groundRow: Int) {
        val fall = groundRow + 4
        for (n in 0 until columns / 3) {
            val travelled = step / (1 + n % 2) + n * 5
            val y = travelled % fall - 3
            // A new column at every fall, or the same flakes would be seen coming down again.
            val x = (n * 37 + 11 + travelled / fall * 13 + (step / 5 + n) % 2) % columns
            if (y < groundRow) plot(SNOW, x, y)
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

/** The colour the lava lamp was left on. */
@Composable
fun currentLavaColor(): LavaColor {
    val app = LocalContext.current.badgeApp
    val prefs by app.settings.flow.collectAsStateWithLifecycle(null)
    return prefs?.lavaColor ?: LavaColor.PINK
}

/** Nothing to see: the lamp is drawn with the rest of the corner. A tap moves it on to the next colour, which is kept. */
@Composable
private fun LavaSwitch(color: LavaColor, modifier: Modifier) {
    val app = LocalContext.current.badgeApp
    val haptics = LocalHapticFeedback.current
    Box(
        modifier
            .semantics { contentDescription = "Lava lamp ${color.label}" }
            .clickable(interactionSource = null, indication = null, onClickLabel = "Cambia colore") {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                app.scope.launch { app.settings.edit { it.copy(lavaColor = it.lavaColor.next) } }
            },
    )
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
            view.show(look, shownImage)
            view.drawable?.showShadow(lift == 0)
        }
    }
}

/** Reloaded only when it changes: otherwise the animation would restart at every hop. */
private fun ImageView.show(look: MascotLook, art: Int) {
    if (tag == art) return
    tag = art
    setImageResource(look.pick(context, art))
    // Its own copy: hiding the shadow here must not hide it wherever else the same art is shown.
    drawable?.mutate()
    (drawable as? AnimationDrawable)?.start()
}

/** The steps of the break in which the mascot goes from one place to the other. */
private val BreakStep.walks: Boolean
    get() = this == BreakStep.LEAVING || this == BreakStep.ARRIVING || this == BreakStep.GOING_BACK || this == BreakStep.COMING_BACK

/** What it does next to the cooler, as in the break room widget. */
private fun BreakStep.pose(animated: Boolean): Int = when (this) {
    BreakStep.DRINKING -> if (animated) R.array.mascot_drink else R.array.mascot_drink_0
    BreakStep.CHEERING -> if (animated) R.array.mascot_party else R.array.mascot_party_0
    else -> if (animated) R.array.mascot_greeting else R.array.mascot_greeting_0
}

/** One pose of the mascot, as it is: [art] has one version per shape and marking. */
@Composable
private fun Figure(look: MascotLook, art: Int, modifier: Modifier) = key(look) {
    AndroidView({ mascotView(it, look) }, modifier) { it.show(look, art) }
}

/**
 * One leg of the trip, [from] one column [to] another after a [wait], in at most [time] milliseconds. Whoever gets
 * somewhere stops at its [rest]; whoever leaves is out of sight by then.
 */
@Composable
private fun Walker(look: MascotLook, towardsRight: Boolean, from: Float, to: Float, wait: Int, time: Int, rest: Modifier?, place: (() -> Float) -> Modifier) {
    val column = remember { Animatable(from) }
    var arrived by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(wait.toLong())
        val unhurried = (abs(to - from) / WALK_SPEED * 1000).toInt()
        column.animateTo(to, tween(minOf(unhurried, time).coerceAtLeast(0), easing = LinearEasing))
        arrived = true
    }
    if (arrived && rest != null) Figure(look, R.array.mascot_greeting_0, rest)
    else Figure(look, if (towardsRight) R.array.mascot_walk_right else R.array.mascot_walk, place { column.value })
}

/** The shadow on the ground is part of the art, and the whole art rises when the mascot hops: in the air it is left out. */
private fun Drawable.showShadow(shown: Boolean) {
    when (this) {
        is AnimationDrawable -> for (n in 0 until numberOfFrames) getFrame(n).showShadow(shown)
        is LayerDrawable -> findDrawableByLayerId(R.id.mascot_shadow)?.alpha = if (shown) 255 else 0
    }
}
