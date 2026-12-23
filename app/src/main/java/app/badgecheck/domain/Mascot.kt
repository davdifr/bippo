package app.badgecheck.domain

import kotlin.random.Random

/** The coats and markings of tools/mascot.py, in the same order: the art is looked up by position. */
enum class MascotColor(val label: String) {
    VIOLET("Viola"),
    BLUE("Azzurra"),
    TEAL("Petrolio"),
    MINT("Menta"),
    OLIVE("Oliva"),
    CREAM("Crema"),
    APRICOT("Albicocca"),
    TERRACOTTA("Terracotta"),
    COCOA("Cacao"),
    TAUPE("Tortora"),
}

enum class MascotMark(val label: String) {
    PLAIN("in tinta unita"),
    EARS("con orecchie e coda scure"),
    BELLY("con la pancia chiara"),
    STRIPES("a strisce"),
    PATCHES("a macchie"),
    MASK("con la mascherina"),
}

/** What makes the mascot of this phone its own. It is drawn once, then only changes if asked. */
data class MascotLook(val color: MascotColor, val mark: MascotMark) {
    val label: String get() = "${color.label}, ${mark.label}"

    /** Another one at random, never the same. */
    fun another(random: Random = Random): MascotLook = (all - this).random(random)

    companion object {
        /** The mascot everyone had before the others came: whoever already used the app keeps it. */
        val ORIGINAL = MascotLook(MascotColor.VIOLET, MascotMark.PLAIN)

        val all = MascotColor.entries.flatMap { color -> MascotMark.entries.map { MascotLook(color, it) } }
    }
}

/** The mascot to give to whoever has none yet. */
fun firstMascot(alreadyInUse: Boolean, random: Random = Random): MascotLook =
    if (alreadyInUse) MascotLook.ORIGINAL else MascotLook.all.random(random)
