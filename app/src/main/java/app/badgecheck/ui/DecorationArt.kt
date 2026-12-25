package app.badgecheck.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import kotlin.math.abs
import app.badgecheck.domain.Decoration
import app.badgecheck.domain.LavaColor

/** A drawing one character per pixel; the dot is empty. */
class PixelArt(vararg val rows: String) {
    val width = rows.maxOf { it.length }
    val height = rows.size

    inline fun forEach(lit: Boolean = false, lava: LavaColor = LavaColor.PINK, plot: (Color, Int, Int) -> Unit) {
        rows.forEachIndexed { y, row ->
            row.forEachIndexed { x, char -> pixelColor(char, lit, lava)?.let { plot(it, x, y) } }
        }
    }
}

/** The wax of the lava lamp; its liquid and the light on its glass are the same colour, paler. */
internal val LavaColor.wax: Color
    get() = when (this) {
        LavaColor.PINK -> Color(0xFFEA4C89)
        LavaColor.ORANGE -> Color(0xFFF0893A)
        LavaColor.YELLOW -> Color(0xFFE09A1F)
        LavaColor.GREEN -> Color(0xFF3F9F4F)
        LavaColor.BLUE -> Color(0xFF3F7CF0)
        LavaColor.VIOLET -> Color(0xFF8A6FE8)
    }

private fun Color.paler(by: Float) = Color(red + (1 - red) * by, green + (1 - green) * by, blue + (1 - blue) * by)

private val LAVA_LIQUID = LavaColor.entries.map { it.wax.paler(0.58f) }
private val LAVA_LIGHT = LavaColor.entries.map { it.wax.paler(0.82f) }

/** [lit] only changes the lampshade, [lava] only the lava lamp. */
@PublishedApi
internal fun pixelColor(char: Char, lit: Boolean, lava: LavaColor = LavaColor.PINK): Color? = when (char) {
    'g' -> Color(0xFF3F9F4F)
    'G' -> Color(0xFF2C7A3D)
    'r' -> Color(0xFFF0563A)
    'R' -> Color(0xFFB93C26)
    'y' -> Palette.sun
    'Y' -> Color(0xFFE09A1F)
    'w' -> Color(0xFFFFF1C2)
    's' -> if (lit) Color(0xFFFFE08A) else Color(0xFFF0563A)
    'S' -> if (lit) Palette.sun else Color(0xFFB93C26)
    'c' -> Color(0xFFA5D6F2)
    'b' -> Color(0xFF7CC4EE)
    'l' -> Color(0xFFBFE3F7)
    'o' -> Color(0xFFF0893A)
    'e' -> Palette.white
    'k' -> Palette.ink
    'd' -> Color(0xFFD9AE4E)
    'D' -> Color(0xFFB98A30)
    'M' -> Color(0xFF5A576E)
    'm' -> Color(0xFFA9A7B8)
    't' -> Color(0xFFD9A878)
    'T' -> Color(0xFFA8744A)
    'W' -> lava.wax
    'q' -> LAVA_LIQUID[lava.ordinal]
    'h' -> LAVA_LIGHT[lava.ordinal]
    // The shadow on the ground, the same see-through ink as under the mascot (mascot_shade, from tools/mascot.py).
    'x' -> Color(0x2B1B1838)
    else -> null
}

val NUGGET = PixelArt(
    "..yyy.",
    ".ywwyy",
    "yywyyY",
    "yyyyYY",
    ".YYYY.",
)

/** A tumbler, narrower at the foot. The water stops short of the rim, lighter on its surface and where the light catches it. */
val GLASS_FULL = PixelArt(
    "c.....c",
    "c.....c",
    "clllllc",
    "cebbbbc",
    "cebbbbc",
    "cbbbbbc",
    ".cbbbc.",
    ".ccccc.",
)

/** The same glass with nothing in it. */
val GLASS_EMPTY = PixelArt(*GLASS_FULL.rows.map { row -> row.map { if (it == 'c') 'c' else '.' }.joinToString("") }.toTypedArray())

/** A drawing and for how many milliseconds it stays. */
class Frame(val art: PixelArt, val duration: Long)

private val PLANT = PixelArt(
    "..g..",
    "g.g.g",
    "Gg.gG",
    ".GgG.",
    "rrrrr",
    ".rrR.",
    "xrrRx",
)

/** Only the tips of the leaves bend: long pauses, then a breath of air. */
private val PLANT_FRAMES = run {
    fun bent(vararg tips: String) = PixelArt(*tips, *PLANT.rows.drop(tips.size).toTypedArray())
    val right = bent("...g.", ".g.gg")
    val left = bent(".g...", "gg.g.")
    listOf(Frame(PLANT, 4_200), Frame(right, 500), Frame(PLANT, 350), Frame(right, 700), Frame(PLANT, 5_600), Frame(left, 600), Frame(PLANT, 900))
}

private fun floorLamp(pole: Int) = PixelArt(".sss.", ".sss.", "ssssS", "ssssS", *Array(pole) { "..M.." }, "xMMMx")

/** In the scene it stands taller than what is on the table next to it; in the list a shorter one fits its row. */
private val LAMP = floorLamp(pole = 8)
private val LAMP_ICON = floorLamp(pole = 5)

/** A rare flicker, dimmed rather than off. It only makes sense when lit: by day the lamp stays on the first frame. */
private val LAMP_FRAMES = run {
    val dim = PixelArt(*LAMP.rows.map { it.replace('s', 'd').replace('S', 'D') }.toTypedArray())
    listOf(Frame(LAMP, 13_000), Frame(dim, 90), Frame(LAMP, 260), Frame(dim, 140), Frame(LAMP, 9_000), Frame(dim, 110))
}

private val BOWL = PixelArt(
    "..ccccc..",
    ".c.....c.",
    "cbbbbbbbc",
    "cbbbbbbbc",
    "cbbbbbbbc",
    "cbbbbbbbc",
    "cbbbbbbbc",
    ".cbbgbbc.",
    "..yyyyy..",
)
private val FISH = listOf("o.oooe", "oooook", "o.ooo.")

/** The fish [x] pixels from the glass with its back on row [y], and maybe a [bubble] at the surface: any lower it would
 * touch the white of the eye and look like part of it. */
private fun fishbowl(x: Int, y: Int, right: Boolean, bubble: Boolean = false): PixelArt {
    val rows = BOWL.rows.map { it.toCharArray() }
    FISH.forEachIndexed { line, pixels ->
        (if (right) pixels else pixels.reversed()).forEachIndexed { n, char -> if (char != '.') rows[y + line][1 + x + n] = char }
    }
    if (bubble) rows[2][1 + x + if (right) FISH[0].lastIndex - 1 else 1] = 'e'
    return PixelArt(*rows.map(::String).toTypedArray())
}

/** It fills most of the bowl: one pixel across and one up or down, turning at the glass; a bubble now and then. */
private val FISHBOWL_FRAMES = listOf(
    Frame(fishbowl(1, 4, right = true), 1_600),
    Frame(fishbowl(1, 4, right = true, bubble = true), 600),
    Frame(fishbowl(1, 4, right = true), 900),
    Frame(fishbowl(1, 3, right = true), 1_400),
    Frame(fishbowl(1, 3, right = false), 700),
    Frame(fishbowl(0, 3, right = false), 1_500),
    Frame(fishbowl(0, 4, right = false), 2_200),
    Frame(fishbowl(0, 3, right = false), 1_200),
    Frame(fishbowl(0, 3, right = true), 700),
    Frame(fishbowl(1, 3, right = true), 1_300),
)

/** A pointed metal cap, glass that widens towards the bottom, a waist and a flared foot. The wax has settled in a mound. */
private val LAVA = PixelArt(
    "..m..",
    ".mmm.",
    ".hqq.",
    ".hqq.",
    ".qqq.",
    "hqqqq",
    "hWWWq",
    "WWWWW",
    ".mmM.",
    "mmmmM",
)

/** The same lamp with [wax] in the four rows of glass above the mound, from the top down. */
private fun lavaLamp(vararg wax: String) = PixelArt(
    *LAVA.rows.mapIndexed { y, row ->
        val drops = wax.getOrNull(y - 2) ?: return@mapIndexed row
        row.mapIndexed { x, char -> if (drops[x] == 'W') 'W' else char }.joinToString("")
    }.toTypedArray(),
)

/** A drop leaves the mound, rises along the glass and joins the one at the top; a smaller one comes back down on the other side. */
private val LAVA_FRAMES = listOf(
    Frame(lavaLamp("..W..", ".....", ".....", "....."), 1_500),
    Frame(lavaLamp("..W..", ".....", ".....", ".WW.."), 700),
    Frame(lavaLamp("..W..", ".....", ".WW..", ".WW.."), 700),
    Frame(lavaLamp("..W..", ".WW..", ".WW..", "....."), 700),
    Frame(lavaLamp(".WW..", ".WW..", ".....", "....."), 900),
    Frame(lavaLamp(".WWW.", "...W.", ".....", "....."), 900),
    Frame(lavaLamp("..W..", ".....", "...W.", "....."), 600),
    Frame(lavaLamp("..W..", ".....", ".....", "...W."), 600),
)

/** The light the lava lamp sheds in the dark: where, from its top left corner, and how strong. Two rings, the nearer one on top of the other. */
internal val LAVA_GLOW: List<Triple<Int, Int, Float>> = run {
    val glass = LAVA.rows.flatMapIndexed { y, row -> row.indices.filter { row[it] in "hqW" }.map { it to y } }
    val solid = LAVA.rows.flatMapIndexed { y, row -> row.indices.filter { row[it] != '.' }.map { it to y } }.toSet()
    fun ring(reach: Int, sum: Int) = glass.flatMap { (x, y) ->
        (-reach..reach).flatMap { dx -> (-reach..reach).filter { abs(dx) + abs(it) <= sum }.map { x + dx to y + it } }
    }.toSet() - solid
    ring(2, 3).map { (x, y) -> Triple(x, y, 0.10f) } + ring(1, 1).map { (x, y) -> Triple(x, y, 0.16f) }
}

/** A small table, [width] pixels across: light wood on top, two legs just inside its ends. */
fun table(width: Int) = PixelArt(
    "t".repeat(width),
    "T".repeat(width),
    ".T" + ".".repeat(width - 4) + "T.",
    "xT" + ".".repeat(width - 4) + "Tx",
)

/** Lying under the mascot, seen from the side: a strip of weave with a fringe at either end, darker where it turns away from the light. */
private val RUG = PixelArt(
    "wrryrryrryrryrryrrw",
    "wRRRRRRRRRRRRRRRRRw",
)
private val RUG_FRAMES = listOf(Frame(RUG, Long.MAX_VALUE))
private val RUG_ICON = PixelArt(
    "wrryrryrrw",
    "wRRRRRRRRw",
)

/** The air above the plant, as wide as it: what flies has this much room to move in. */
private const val AIR_WIDTH = 5
private const val AIR_HEIGHT = 5

/** Something small, its top left corner at [x] and [y] of the empty air. */
private fun inAir(x: Int, y: Int, vararg sprite: String): PixelArt {
    val rows = Array(AIR_HEIGHT) { CharArray(AIR_WIDTH) { '.' } }
    sprite.forEachIndexed { line, pixels -> pixels.forEachIndexed { n, char -> if (char != '.') rows[y + line][x + n] = char } }
    return PixelArt(*rows.map(::String).toTypedArray())
}

private val WINGS_OPEN = arrayOf("o.o", "oko")
private val WINGS_SHUT = arrayOf(".o.", ".k.")

/** It rests at the bottom, wings open, then goes round once beating them and comes back to where it was. */
private val BUTTERFLY_FRAMES = listOf(
    Frame(inAir(1, 3, *WINGS_OPEN), 2_600),
    Frame(inAir(1, 3, *WINGS_SHUT), 180),
    Frame(inAir(1, 2, *WINGS_OPEN), 220),
    Frame(inAir(2, 1, *WINGS_SHUT), 180),
    Frame(inAir(2, 0, *WINGS_OPEN), 240),
    Frame(inAir(1, 0, *WINGS_SHUT), 180),
    Frame(inAir(0, 1, *WINGS_OPEN), 240),
    Frame(inAir(0, 2, *WINGS_SHUT), 180),
    Frame(inAir(0, 2, *WINGS_OPEN), 320),
    Frame(inAir(1, 3, *WINGS_SHUT), 200),
)

/** In the dark, a light that goes on and off as it wanders: for a moment it is not there at all. */
private val FIREFLY_FRAMES = listOf(
    Frame(inAir(2, 3, "y"), 1_400),
    Frame(inAir(2, 3, "Y"), 300),
    Frame(inAir(3, 2, "."), 500),
    Frame(inAir(3, 1, "y"), 1_100),
    Frame(inAir(2, 0, "Y"), 300),
    Frame(inAir(1, 1, "."), 600),
    Frame(inAir(1, 2, "y"), 1_300),
    Frame(inAir(1, 3, "Y"), 300),
    Frame(inAir(2, 4, "."), 700),
)
private val BUTTERFLY_ICON = PixelArt(
    "oo.oo",
    "ookoo",
    ".oko.",
    "..k..",
)

/** All the same size, starting from the one shown when animations are off. */
val Decoration.frames: List<Frame>
    get() = when (this) {
        Decoration.PLANT -> PLANT_FRAMES
        Decoration.LAMP -> LAMP_FRAMES
        Decoration.RUG -> RUG_FRAMES
        Decoration.BUTTERFLY -> BUTTERFLY_FRAMES
        Decoration.FISHBOWL -> FISHBOWL_FRAMES
        Decoration.LAVA_LAMP -> LAVA_FRAMES
    }

/** The same in the [dark], for what is something else then. */
fun Decoration.frames(dark: Boolean): List<Frame> = if (dark && this == Decoration.BUTTERFLY) FIREFLY_FRAMES else frames

val Decoration.art: PixelArt get() = frames.first().art

/** What stands for it in the list of the collection. */
val Decoration.icon: PixelArt
    get() = when (this) {
        Decoration.LAMP -> LAMP_ICON
        Decoration.RUG -> RUG_ICON
        Decoration.BUTTERFLY -> BUTTERFLY_ICON
        else -> art
    }

/** The drawing on its own, outside the scene. With a [tint] it is all of that colour: only its outline is left. */
@Composable
fun PixelImage(art: PixelArt, pixel: Dp, modifier: Modifier = Modifier, tint: Color? = null, lava: LavaColor = LavaColor.PINK) =
    Canvas(modifier.size(pixel * art.width, pixel * art.height)) {
        val side = size.width / art.width
        // A hair larger, or thin lines show between one pixel and the next. No shadow: here there is no ground for it to lie on.
        art.forEach(lava = lava) { color, x, y -> if (color.alpha == 1f) drawRect(tint ?: color, Offset(x * side, y * side), Size(side + 0.5f, side + 0.5f)) }
    }
