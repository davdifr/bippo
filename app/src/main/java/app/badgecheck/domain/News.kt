package app.badgecheck.domain

/** What a version brought, in the words shown to whoever has just updated. [code] is its versionCode. */
class Release(val code: Int, val name: String, val news: List<String>)

/** Oldest first. A version with nothing worth telling has no entry. */
val RELEASES = listOf(
    Release(
        39, "0.39",
        listOf(
            "L’area caffè è anche nell’app, e il promemoria dell’acqua ora si sente.",
            "I festivi hanno il loro nome: il santo patrono si sceglie nelle impostazioni.",
            "Un giorno si può segnare come libero, anche in anticipo.",
            "Dallo storico il mese si esporta in un file.",
            "In collezione c’è la lava lamp, e gli oggetti arredano un angolo.",
            "A Natale nevica, a Capodanno ci sono i fuochi d’artificio.",
        ),
    ),
    Release(
        40, "0.40",
        listOf(
            "In collezione ci sono due passatempi nuovi: chitarra e bolle di sapone.",
            "Si prendono con le pepite, e si alternano agli altri nel tempo libero.",
        ),
    ),
)

/** The last version that had something to tell. */
val LATEST_NEWS: Int = RELEASES.last().code

/** The versions before these told nothing: whoever comes from one of them has seen up to here. */
const val BEFORE_NEWS = 38

/** What to tell whoever last [seen] that version, newest first. Null is a new user, who has nothing to compare with. */
fun newsSince(seen: Int?): List<Release> = if (seen == null) emptyList() else RELEASES.filter { it.code > seen }.reversed()
