package app.badgecheck.domain

import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Test

class NuggetsTest {
    private val monday = LocalDate.of(2026, 12, 14)
    private val friday = monday.plusDays(4)

    private fun tapped(offset: Long, clockIn: String = "08:30", clockOut: String? = "17:15") = Workday(
        monday.plusDays(offset), WorkMode.OFFICE,
        LocalTime.parse(clockIn), clockOut?.let(LocalTime::parse),
        Origin.CONFIRMED, clockOut?.let { Origin.CONFIRMED },
    )

    private fun typed(offset: Long, mode: WorkMode = WorkMode.OFFICE) = applyEdit(
        DayEdit(mode, LocalTime.of(8, 30), LocalTime.of(17, 15), ""), null, monday.plusDays(offset), DEFAULT_DURATION,
    )

    @Test fun `one per finished day, however long`() {
        assertEquals(0, nuggets(emptyList(), friday))
        assertEquals(2, nuggets(listOf(tapped(0, clockOut = "12:30"), tapped(1, clockOut = "21:00")), friday))
    }

    @Test fun `an open day pays once it is closed`() {
        assertEquals(0, nuggets(listOf(tapped(0, clockOut = null)), monday))
        assertEquals(1, nuggets(listOf(tapped(0)), monday))
    }

    @Test fun `a forgotten clock-out pays once it is reviewed`() {
        val estimated = estimatedClosing(tapped(0, clockOut = null))
        assertEquals(0, nuggets(listOf(estimated), friday))
        val reviewed = applyEdit(editOf(estimated), estimated, monday, DEFAULT_DURATION)
        assertEquals(1, nuggets(listOf(reviewed), friday))
    }

    @Test fun `absences pay like work, days off only if worked`() {
        val absent = typed(1, WorkMode.ABSENT)
        assertEquals(2, nuggets(listOf(tapped(0), absent), friday))
        val saturday = tapped(5).copy(workingDay = false)
        val sundayOff = typed(6, WorkMode.ABSENT).copy(workingDay = false)
        assertEquals(2, nuggets(listOf(tapped(0), saturday, sundayOff), monday.plusDays(6)))
    }

    @Test fun `a past made up by hand is worth nothing`() {
        val madeUp = (1L..300L).map { typed(-it, if (it % 2 == 0L) WorkMode.ABSENT else WorkMode.OFFICE) }
        assertEquals(0, nuggets(madeUp, friday))
        assertEquals(1, nuggets(madeUp + tapped(0), friday))
    }

    @Test fun `after the first day seen, one typed in or corrected counts`() {
        val corrected = applyEdit(
            DayEdit(WorkMode.OFFICE, LocalTime.of(9, 0), LocalTime.of(18, 0), ""), tapped(2), monday.plusDays(2), DEFAULT_DURATION,
        )
        assertEquals(3, nuggets(listOf(tapped(0), typed(1), corrected), friday))
    }

    @Test fun `an arrival noticed by the geofence is enough to start`() {
        assertEquals(1, nuggets(listOf(typed(0).copy(arrival = LocalTime.of(8, 28))), friday))
    }

    @Test fun `days ahead of today do not count`() {
        assertEquals(1, nuggets(listOf(tapped(0), tapped(1)), monday))
    }
}
