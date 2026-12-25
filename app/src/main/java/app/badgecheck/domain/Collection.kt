package app.badgecheck.domain

/** What nuggets can buy: things that stand next to the mascot. The names are saved, so they must not change; the order is that of the list, from the cheapest. */
enum class Decoration(val label: String, val price: Int, val hint: String? = null) {
    PLANT("Piantina", 10),
    LAMP("Lampada", 25),
    RUG("Tappeto", 30),
    BUTTERFLY("Farfalla", 40, "Al buio è una lucciola"),
    FISHBOWL("Boccia col pesce", 50),
    LAVA_LAMP("Lava lamp", 75, "Cambia colore al tocco"),
}

/** The colours of the lava lamp, in the order a tap goes through them. The names are saved too. */
enum class LavaColor(val label: String) {
    PINK("rosa"),
    ORANGE("arancio"),
    YELLOW("gialla"),
    GREEN("verde"),
    BLUE("azzurra"),
    VIOLET("viola");

    val next: LavaColor get() = entries[(ordinal + 1) % entries.size]
}

/** What is left of the [mined] nuggets. Deleting days can take back some already spent: what was bought stays. */
fun AppSettings.balance(mined: Int): Int = (mined - owned.sumOf { it.price }).coerceAtLeast(0)

/** Unchanged if it is already there or there are not enough nuggets: a double tap must not pay twice. */
fun AppSettings.buy(decoration: Decoration, mined: Int): AppSettings =
    if (decoration in owned || balance(mined) < decoration.price) this else copy(owned = owned + decoration)

val AppSettings.displayed: Set<Decoration> get() = owned - hidden

fun nuggetCount(count: Int): String = if (count == 1) "1 pepita" else "$count pepite"
