package io.github.magnusencoded.stationtostation.fixture809

import io.github.magnusencoded.stationtostation.data.StoredAttendance
import io.github.magnusencoded.stationtostation.data.TimelineStore
import io.github.magnusencoded.stationtostation.fixture809.Fixture809Scenario.Role
import io.github.magnusencoded.stationtostation.ui.isPlanned
import io.github.magnusencoded.stationtostation.ui.offersRecordPastAttendance
import io.github.magnusencoded.stationtostation.ui.recordedAsThere
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

class Fixture809ScenarioTest {

    private val today = LocalDate.of(2026, 12, 7)
    private val noon = today.atTime(12, 0)
    private val ticketRoles = listOf(Role.UNMATCHED_LOCAL, Role.MATCHED_CATALOGUE)

    private fun freshFile(): File = File.createTempFile("fixture809", ".json").also { it.delete(); it.deleteOnExit() }

    private fun Fixture809Scenario.Row.offered() = offersRecordPastAttendance(planned, night, noon)

    private fun rowsOn(file: File) = runBlocking { Fixture809Scenario.rows(TimelineStore(file)) }
        .associateBy { it.setlist.id }

    private suspend fun recordWasThere(store: TimelineStore, gigId: String, today: LocalDate): Boolean {
        val cache = store.load()
        val night = cache.planned().firstOrNull { it.id == gigId }?.localDate()
        val recorded = cache.attendance()[gigId]?.recordedAsThere(night, today) ?: return false
        store.saveAttendance(gigId, recorded)
        return true
    }

    @Test fun `ticket plans stored while their night is ahead are not offered past attendance`() {
        val file = freshFile()
        runBlocking { Fixture809Scenario.seed(TimelineStore(file), today) }
        for (role in ticketRoles) {
            val row = rowsOn(file).getValue(Fixture809Scenario.gigId(role))
            assertTrue(row.inFuture)
            assertFalse(row.offered())
        }
    }

    @Test fun `an unmatched local plan and a matched catalogue plan are both offered past attendance once their night is stored behind today`() {
        val file = freshFile()
        runBlocking {
            Fixture809Scenario.seed(TimelineStore(file), today)
            Fixture809Scenario.age(TimelineStore(file), today)
        }
        val rows = rowsOn(file)
        assertNull(rows.getValue(Fixture809Scenario.gigId(Role.UNMATCHED_LOCAL)).setlist.url)
        assertTrue(rows.getValue(Fixture809Scenario.gigId(Role.MATCHED_CATALOGUE)).setlist.url != null)
        for (role in ticketRoles) {
            val row = rows.getValue(Fixture809Scenario.gigId(role))
            assertTrue(row.inFuture)
            assertFalse(row.showsMedia)
            assertTrue(row.offered())
        }
    }

    @Test fun `recording attendance survives a reload, leaves Future, opens media and is not a check-in`() {
        val file = freshFile()
        runBlocking {
            val store = TimelineStore(file)
            Fixture809Scenario.seed(store, today)
            Fixture809Scenario.age(store, today)
        }
        val before = rowsOn(file)
        for (role in ticketRoles) {
            val id = Fixture809Scenario.gigId(role)
            assertTrue(runBlocking { recordWasThere(TimelineStore(file), id, today) })
            val row = rowsOn(file).getValue(id)
            assertEquals(StoredAttendance.Provenance.ATTENDED, row.attendance.provenance)
            assertFalse(row.inFuture)
            assertTrue(row.showsMedia)
            assertFalse(row.offered())
            assertNull(row.attendance.checkedInAt)
            assertEquals(before.getValue(id).attendance.admissions, row.attendance.admissions)
            assertEquals(1, row.attendance.admissions.size)
            assertTrue(row.attendance.admissions.single().payload.startsWith(Fixture809Scenario.ID_PREFIX))
        }
    }

    @Test fun `a plan whose night is still ahead cannot be recorded as attended`() {
        val file = freshFile()
        runBlocking { Fixture809Scenario.seed(TimelineStore(file), today) }
        for (role in ticketRoles) {
            val id = Fixture809Scenario.gigId(role)
            assertFalse(runBlocking { recordWasThere(TimelineStore(file), id, today) })
            assertEquals(StoredAttendance.Provenance.PLANNED, rowsOn(file).getValue(id).attendance.provenance)
        }
    }

    @Test fun `day-of, future, undated, attended and checked-in gigs are not offered past attendance`() {
        val file = freshFile()
        runBlocking {
            val store = TimelineStore(file)
            Fixture809Scenario.seed(store, today)
            Fixture809Scenario.age(store, today)
        }
        val rows = rowsOn(file)
        for (role in listOf(Role.DAY_OF, Role.FUTURE, Role.UNDATED, Role.ATTENDED, Role.CHECKED_IN)) {
            assertFalse(role.name, rows.getValue(Fixture809Scenario.gigId(role)).offered())
        }
        assertFalse(runBlocking { recordWasThere(TimelineStore(file), Fixture809Scenario.gigId(Role.DAY_OF), today) })
    }

    @Test fun `a live check-in keeps its moment and an attended gig stays out of Future`() {
        val file = freshFile()
        runBlocking { Fixture809Scenario.seed(TimelineStore(file), today) }
        val rows = rowsOn(file)
        val live = rows.getValue(Fixture809Scenario.gigId(Role.CHECKED_IN))
        assertEquals(StoredAttendance.Provenance.CHECKED_IN, live.attendance.provenance)
        assertTrue(live.attendance.checkedInAt != null)
        assertFalse(rows.getValue(Fixture809Scenario.gigId(Role.ATTENDED)).inFuture)
        assertFalse(isPlanned(live.attendance.provenance))
    }

    @Test fun `an unplanned past gig has no stored plan and is not offered`() {
        val file = freshFile()
        runBlocking { Fixture809Scenario.seed(TimelineStore(file), today) }
        assertFalse(rowsOn(file).containsKey("${Fixture809Scenario.ID_PREFIX}unplanned"))
        assertFalse(runBlocking { recordWasThere(TimelineStore(file), "${Fixture809Scenario.ID_PREFIX}unplanned", today) })
    }

    @Test fun `every stored id and payload is synthetic`() {
        val file = freshFile()
        runBlocking { Fixture809Scenario.seed(TimelineStore(file), today) }
        for (row in rowsOn(file).values) {
            assertTrue(row.setlist.id.startsWith(Fixture809Scenario.ID_PREFIX))
            assertTrue(row.attendance.admissions.all { it.payload.startsWith(Fixture809Scenario.ID_PREFIX) })
        }
    }
}
