package app.badgecheck.ui

import app.badgecheck.domain.Festivity

/** A small fir with a star on top: as wide as the plant, whose place it takes where there is no room for both. */
private val TREE = PixelArt(
    "..y..",
    "..g..",
    ".ggG.",
    ".grG.",
    "ggggG",
    ".ggG.",
    "gyggG",
    "gggrG",
    ".xTx.",
)

/** The lights take turns: the red ones go yellow and the other way round, and the star pales for a moment. */
private val TREE_BLINK = PixelArt(*TREE.rows.mapIndexed { y, row ->
    if (y == 0) row.replace('y', 'w') else row.map { if (it == 'r') 'y' else if (it == 'y') 'r' else it }.joinToString("")
}.toTypedArray())

/** A painted egg, standing in the grass. */
private val EGG = PixelArt(
    "..w..",
    ".www.",
    ".ooo.",
    "wwwww",
    "wbwbw",
    "ooooo",
    "xwwwx",
)

/** What stands in the scene on those days, one drawing per turn of the lights; nothing at the new year, which is all in the air. */
val Festivity.things: List<PixelArt>
    get() = when (this) {
        Festivity.CHRISTMAS -> listOf(TREE, TREE_BLINK)
        Festivity.EASTER -> listOf(EGG)
        Festivity.NEW_YEAR -> emptyList()
    }
