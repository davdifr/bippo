package app.badgecheck.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import app.badgecheck.domain.Decoration

/** A drawing one character per pixel; the dot is empty. */
class PixelArt(vararg val rows: String) {
    val width = rows.maxOf { it.length }
    val height = rows.size

    inline fun forEach(lit: Boolean = false, plot: (Color, Int, Int) -> Unit) {
        rows.forEachIndexed { y, row ->
            row.forEachIndexed { x, char -> pixelColor(char, lit)?.let { plot(it, x, y) } }
        }
    }
}

/** [lit] only changes the lampshade. */
@PublishedApi
internal fun pixelColor(char: Char, lit: Boolean): Color? = when (char) {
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

private val LAMP = PixelArt(
    ".sss.",
    ".sss.",
    "ssssS",
    "ssssS",
    "..M..",
    "..M..",
    "..M..",
    "..M..",
    "..M..",
    "xMMMx",
)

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
    ".xyyyyyx.",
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

/** All the same size, starting from the one shown when animations are off. */
val Decoration.frames: List<Frame>
    get() = when (this) {
        Decoration.PLANT -> PLANT_FRAMES
        Decoration.LAMP -> LAMP_FRAMES
        Decoration.FISHBOWL -> FISHBOWL_FRAMES
    }

val Decoration.art: PixelArt get() = frames.first().art

/** How far left of the mascot each one stands, in pixels: always the same place, whatever else there is. */
val Decoration.distance: Int
    get() = when (this) {
        Decoration.PLANT -> 6
        Decoration.LAMP -> 12
        Decoration.FISHBOWL -> 22
    }

/** The drawing on its own, outside the scene. With a [tint] it is all of that colour: only its outline is left. */
@Composable
fun PixelImage(art: PixelArt, pixel: Dp, modifier: Modifier = Modifier, tint: Color? = null) =
    Canvas(modifier.size(pixel * art.width, pixel * art.height)) {
        val side = size.width / art.width
        // A hair larger, or thin lines show between one pixel and the next. No shadow: here there is no ground for it to lie on.
        art.forEach { color, x, y -> if (color.alpha == 1f) drawRect(tint ?: color, Offset(x * side, y * side), Size(side + 0.5f, side + 0.5f)) }
    }
