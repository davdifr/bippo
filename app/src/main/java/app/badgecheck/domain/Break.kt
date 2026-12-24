package app.badgecheck.domain

/** On which side of the work widget the break room is. Android does not tell where widgets are: the user does. */
enum class Side(val label: String) { LEFT("A sinistra"), RIGHT("A destra") }

/** Where the mascot is while it goes for a drink, one step after the other. It is always in one widget only. */
enum class BreakStep {
    /** At its desk: the break room is empty. */
    OFFICE,
    LEAVING,
    ARRIVING,
    /** Next to the cooler, until someone drinks or [WAIT_MINUTES] go by. */
    WAITING,
    DRINKING,
    CHEERING,
    GOING_BACK,
    COMING_BACK;

    val inOffice: Boolean get() = this == OFFICE || this == LEAVING || this == COMING_BACK

    /** A tap only counts when the mascot stands still. */
    val isStill: Boolean get() = this == OFFICE || this == WAITING

    /** It goes towards the break room, and comes back the way it went. */
    fun towardsRight(breakRoom: Side?): Boolean = (this == LEAVING || this == ARRIVING) == (breakRoom == Side.RIGHT)

    /**
     * How long it lasts, null until something happens. At its desk the mascot is close to the right edge, next to the
     * cooler close to the left one: with the break room on the right it always takes the short way.
     */
    fun seconds(breakRoom: Side?): Double? {
        val short = breakRoom == Side.RIGHT
        return when (this) {
            OFFICE, WAITING -> null
            LEAVING -> if (short) 1.7 else 2.6
            ARRIVING -> 2.9
            DRINKING -> 5.0
            CHEERING -> 2.6
            GOING_BACK -> if (short) 2.3 else 2.6
            COMING_BACK -> if (short) 2.0 else 2.9
        }
    }
}

/**
 * [breakRoom] is null without the break room widget, unless the glass was marked in the app, which shows the room itself:
 * the mascot stays at its desk and drinks there. It is the same for a whole trip, even if the setting changes in the meantime.
 */
data class Break(
    val step: BreakStep = BreakStep.OFFICE,
    val breakRoom: Side? = null,
    /** Glasses of the day before those the mascot is on its way to drink: until then the water of the cooler stays up. */
    val glassesBefore: Int? = null,
) {
    /** Someone is in the break room: after dark the light is on. */
    val inBreakRoom: Boolean get() = breakRoom != null && !step.inOffice
}

/** It keeps [Break.glassesBefore] as long as there is still something to drink. */
fun Break.at(trip: Trip): Break =
    copy(step = trip.step, glassesBefore = glassesBefore.takeIf { trip.step == BreakStep.DRINKING || BreakStep.DRINKING in trip.ahead })

private val THERE = listOf(BreakStep.LEAVING, BreakStep.ARRIVING)
private val BACK = listOf(BreakStep.GOING_BACK, BreakStep.COMING_BACK, BreakStep.OFFICE)

/** What is left of a trip: the current [step] and those [ahead]. The three requests may come at any moment, even halfway. */
data class Trip(val step: BreakStep = BreakStep.OFFICE, val ahead: List<BreakStep> = emptyList()) {
    private val bound: BreakStep get() = ahead.lastOrNull() ?: step

    fun next(): Trip = if (ahead.isEmpty()) this else Trip(ahead.first(), ahead.drop(1))

    /** Time to drink: it goes and waits, unless it already does. On the way back, it first gets to its desk. */
    fun call(): Trip = if (bound == BreakStep.OFFICE) copy(ahead = ahead + THERE + BreakStep.WAITING) else this

    fun drink(): Trip = when {
        bound == BreakStep.WAITING -> copy(ahead = ahead.dropLast(1) + BreakStep.DRINKING + BreakStep.CHEERING + BACK)
        ahead.isEmpty() -> copy(ahead = THERE + BreakStep.DRINKING + BreakStep.CHEERING + BACK)
        // Already drinking, or on the way back: the glass counts, the trip stays the same.
        else -> this
    }

    /** Nobody drank: it goes back without a fuss. */
    fun giveUp(): Trip = if (bound == BreakStep.WAITING) copy(ahead = ahead.dropLast(1) + BACK) else this
}
