package app.badgecheck.domain

import kotlin.random.Random

/** The coats of tools/mascot.py. */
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
    TIPS("con le punte scure"),
}

/** The same mascot in another shape, with the markings that suit it: in the order of tools/mascot.py, because the art is looked up by position. */
enum class MascotForm(val marks: List<MascotMark>, val colors: List<MascotColor>) {
    CLASSIC(MascotMark.entries - MascotMark.TIPS, MascotColor.entries),

    /** Not in apricot: it would blend into the burger's bun. */
    OCTOPUS(listOf(MascotMark.PLAIN, MascotMark.TIPS, MascotMark.PATCHES, MascotMark.MASK), MascotColor.entries - MascotColor.APRICOT),
}

/** What makes the mascot of this phone its own. It is drawn once, then only changes if asked. */
data class MascotLook(val color: MascotColor, val mark: MascotMark, val form: MascotForm = MascotForm.CLASSIC) {
    val label: String
        get() = when (form) {
            MascotForm.CLASSIC -> "${color.label}, ${mark.label}"
            MascotForm.OCTOPUS -> "${color.label}, versione polpo, ${mark.label}"
        }

    /** Where its version is, in the arrays of values/mascot.xml. */
    val version: Int get() = MascotForm.entries.takeWhile { it != form }.sumOf { it.marks.size } + form.marks.indexOf(mark)

    /** Another one at random, never the same. */
    fun another(random: Random = Random): MascotLook = (all - this).random(random)

    companion object {
        /** The mascot everyone had before the others came: whoever already used the app keeps it. */
        val ORIGINAL = MascotLook(MascotColor.VIOLET, MascotMark.PLAIN)

        val all = MascotForm.entries.flatMap { form -> form.colors.flatMap { color -> form.marks.map { MascotLook(color, it, form) } } }
    }
}

/** The mascot to give to whoever has none yet. */
fun firstMascot(alreadyInUse: Boolean, random: Random = Random): MascotLook =
    if (alreadyInUse) MascotLook.ORIGINAL else MascotLook.all.random(random)
