package app.badgecheck.ui

import app.badgecheck.domain.Decoration

/** Where something stands: its left edge, in columns from the mascot's (so always to its left), and how many rows above the ground. */
data class Spot(val x: Int, val lift: Int)

/** The table and where it stands. */
class Furniture(val art: PixelArt, val spot: Spot)

/** How the things on show are arranged, and how many columns they take to the left of the mascot. The rug is not among them: it lies under the mascot. */
class Corner(val places: Map<Decoration, Spot>, val table: Furniture?, val width: Int, val guest: Spot? = null)

/** How many rows above the ground the butterfly flies when there is nothing under it to fly over. */
private const val HOVER = 3

/** What needs a surface to stand on, from the left. */
private val ON_TABLE = listOf(Decoration.LAVA_LAMP, Decoration.FISHBOWL)

/**
 * A furnished corner instead of a row of things: the floor lamp next to the mascot, to work and read by; what needs a
 * surface on a small table, which is there only for that and as wide as it takes; the plant, the lowest, at the far end,
 * and the butterfly in the air above it, or above the grass if there is no plant. Where room is short it is [snug]: the
 * plant right beside the table.
 *
 * A [guest], what a feast day brings, stands past the plant; where not even that fits it comes [instead] of it for the day.
 */
fun corner(decorations: Set<Decoration>, snug: Boolean = false, guest: PixelArt? = null, instead: Boolean = false): Corner {
    val places = mutableMapOf<Decoration, Spot>()
    var table: Furniture? = null
    // The right edge of what comes next.
    var edge = -1
    if (Decoration.LAMP in decorations) {
        edge -= Decoration.LAMP.art.width
        places[Decoration.LAMP] = Spot(edge, 0)
        edge -= 1
    }
    val onTable = ON_TABLE.filter { it in decorations }
    if (onTable.isNotEmpty()) {
        // One thing has the table to itself, with a pixel of wood on either side; two share it end to end.
        val margin = if (onTable.size == 1) 1 else 0
        val art = table(onTable.sumOf { it.art.width } + onTable.size - 1 + 2 * margin)
        edge -= art.width
        table = Furniture(art, Spot(edge, 0))
        var left = edge + margin
        onTable.forEach {
            places[it] = Spot(left, art.height)
            left += it.art.width + 1
        }
        edge -= if (snug) 0 else 1
    }
    // What stands at the far end, if anything: the butterfly flies over it.
    val low = if (instead && guest != null) guest else Decoration.PLANT.art.takeIf { Decoration.PLANT in decorations }
    val butterfly = Decoration.BUTTERFLY in decorations
    var guestSpot: Spot? = null
    if (low != null || butterfly) {
        edge -= low?.width ?: Decoration.BUTTERFLY.art.width
        if (low === guest) guestSpot = Spot(edge, 0) else if (low != null) places[Decoration.PLANT] = Spot(edge, 0)
        if (butterfly) places[Decoration.BUTTERFLY] = Spot(edge, low?.let { it.height + 1 } ?: HOVER)
        edge -= 1
    }
    if (guest != null && guestSpot == null) guestSpot = Spot(edge - guest.width, 0)
    val leftmost = (places.values + listOfNotNull(table?.spot, guestSpot)).minOfOrNull { it.x } ?: 0
    return Corner(places, table, -leftmost, guestSpot)
}
