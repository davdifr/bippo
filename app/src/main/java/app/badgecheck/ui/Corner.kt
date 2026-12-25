package app.badgecheck.ui

import app.badgecheck.domain.Decoration

/** Where something stands: its left edge, in columns from the mascot's (so always to its left), and how many rows above the ground. */
data class Spot(val x: Int, val lift: Int)

/** The table and where it stands. */
class Furniture(val art: PixelArt, val spot: Spot)

/** How the things on show are arranged, and how many columns they take to the left of the mascot. */
class Corner(val places: Map<Decoration, Spot>, val table: Furniture?, val width: Int, val guest: Spot? = null)

/** What needs a surface to stand on, from the left. */
private val ON_TABLE = listOf(Decoration.LAVA_LAMP, Decoration.FISHBOWL)

/**
 * A furnished corner instead of a row of things: the floor lamp next to the mascot, to work and read by; what needs a
 * surface on a small table, which is there only for that and as wide as it takes; the plant, the lowest, at the far end.
 * Where room is short it is [snug]: the plant right beside the table.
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
    if (Decoration.PLANT in decorations && !(instead && guest != null)) {
        edge -= Decoration.PLANT.art.width
        places[Decoration.PLANT] = Spot(edge, 0)
        if (guest != null) edge -= 1
    }
    val guestSpot = guest?.let { Spot(edge - it.width, 0) }
    val leftmost = (places.values + listOfNotNull(table?.spot, guestSpot)).minOfOrNull { it.x } ?: 0
    return Corner(places, table, -leftmost, guestSpot)
}
