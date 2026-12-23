package app.badgecheck.domain

/** What nuggets can buy: things that stand next to the mascot. The names are saved, so they must not change. */
enum class Decoration(val label: String, val price: Int) {
    PLANT("Piantina", 10),
    LAMP("Lampada", 25),
    FISHBOWL("Boccia col pesce", 50),
}

/** What is left of the [mined] nuggets. Deleting days can take back some already spent: what was bought stays. */
fun AppSettings.balance(mined: Int): Int = (mined - owned.sumOf { it.price }).coerceAtLeast(0)

/** Unchanged if it is already there or there are not enough nuggets: a double tap must not pay twice. */
fun AppSettings.buy(decoration: Decoration, mined: Int): AppSettings =
    if (decoration in owned || balance(mined) < decoration.price) this else copy(owned = owned + decoration)

val AppSettings.displayed: Set<Decoration> get() = owned - hidden

fun nuggetCount(count: Int): String = if (count == 1) "1 pepita" else "$count pepite"
