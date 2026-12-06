package io.github.magnusencoded.stationtostation

import io.github.magnusencoded.stationtostation.data.StoredAdmission
import io.github.magnusencoded.stationtostation.data.StoredAttendance
import io.github.magnusencoded.stationtostation.data.plannedLane
import io.github.magnusencoded.stationtostation.data.setlistfm.FmSetlist
import io.github.magnusencoded.stationtostation.ui.offersRecordPastAttendance
import io.github.magnusencoded.stationtostation.ui.isPlanned
import io.github.magnusencoded.stationtostation.ui.recordedAsThere
import io.github.magnusencoded.stationtostation.ui.showsMediaBlock
import io.github.magnusencoded.stationtostation.ui.unrecordedAsThere
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** A ticket imported before its night, and the night has since passed (#808). */
class PastTicketGigTest {

    private val gig = FmSetlist(id = "fixture-gig", eventDate = "01-02-2026")
    private val ticket = StoredAttendance(
        provenance = StoredAttendance.Provenance.PLANNED,
        admissions = listOf(StoredAdmission(payload = "FIXTURE-0001", symbology = "qr")),
    )
    private val today = LocalDate.of(2026, 12, 4)

    @Test fun `the bottom bar offers attendance for both local and matched past planned gigs`() {
        for (url in listOf(null, "https://www.setlist.fm/setlist/fixture.html")) {
            val night = gig.copy(url = url)
            assertTrue(offersRecordPastAttendance(
                planned = isPlanned(ticket.provenance),
                night = night.localDate(),
                now = today.atTime(12, 0),
            ))
        }
    }

    @Test fun `the bottom bar keeps day-of plans and recorded attendance out of the past attendance action`() {
        assertFalse(offersRecordPastAttendance(true, today, today.atTime(12, 0)))
        assertFalse(offersRecordPastAttendance(true, today.plusDays(1), today.atTime(12, 0)))
        assertFalse(offersRecordPastAttendance(false, today.minusDays(1), today.atTime(12, 0)))
        assertFalse(offersRecordPastAttendance(true, null, today.atTime(12, 0)))
    }

    @Test fun `a past ticket gig with no attendance recorded stays in Future and takes no media`() {
        assertEquals(listOf(gig), plannedLane(listOf(gig), mapOf(gig.id to ticket)))
        assertFalse(showsMediaBlock(planned = isPlanned(ticket.provenance), checkedIn = false))
    }

    @Test fun `I was there, recorded afterwards, leaves Future and takes media`() {
        val recorded = ticket.recordedAsThere(LocalDate.of(2026, 2, 1), today)!!
        assertTrue(plannedLane(listOf(gig), mapOf(gig.id to recorded)).isEmpty())
        assertTrue(showsMediaBlock(planned = isPlanned(recorded.provenance), checkedIn = false))
        assertEquals(ticket.admissions, recorded.admissions)
    }

    @Test fun `hand-recorded attendance is not a live check-in`() {
        val recorded = ticket.recordedAsThere(LocalDate.of(2026, 2, 1), today)!!
        assertEquals(StoredAttendance.Provenance.ATTENDED, recorded.provenance)
        assertNull(recorded.checkedInAt)
    }

    @Test fun `a night still ahead cannot be recorded as attended`() {
        assertNull(ticket.recordedAsThere(LocalDate.of(2027, 1, 1), today))
    }

    @Test fun `taking it back returns the gig to planned`() {
        val recorded = ticket.recordedAsThere(LocalDate.of(2026, 2, 1), today)!!
        assertEquals(ticket, recorded.unrecordedAsThere())
    }

    @Test fun `a live check-in is never downgraded by either`() {
        val live = ticket.copy(provenance = StoredAttendance.Provenance.CHECKED_IN, checkedInAt = 5L)
        assertNull(live.recordedAsThere(LocalDate.of(2026, 2, 1), today))
        assertEquals(live, live.unrecordedAsThere())
    }

    // The screen offers "I was there" only while `isPlanned(attendanceByGig[id]?.provenance)`,
    // and recordWasThere returns when no plan is stored. The two must agree (#808).
    @Test fun `a past gig with no stored plan is not offered I was there`() {
        val stored = emptyMap<String, StoredAttendance>()
        assertFalse(isPlanned(stored[gig.id]?.provenance))
    }

    @Test fun `a past gig that was never planned stays out of Future`() {
        assertTrue(plannedLane(listOf(gig), emptyMap()).isEmpty())
    }
}
