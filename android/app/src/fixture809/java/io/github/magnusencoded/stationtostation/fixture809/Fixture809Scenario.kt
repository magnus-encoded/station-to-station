package io.github.magnusencoded.stationtostation.fixture809

import io.github.magnusencoded.stationtostation.data.StoredAdmission
import io.github.magnusencoded.stationtostation.data.StoredAttendance
import io.github.magnusencoded.stationtostation.data.TimelineStore
import io.github.magnusencoded.stationtostation.data.fmDate
import io.github.magnusencoded.stationtostation.data.plannedLane
import io.github.magnusencoded.stationtostation.data.setlistfm.FmArtist
import io.github.magnusencoded.stationtostation.data.setlistfm.FmSetlist
import io.github.magnusencoded.stationtostation.data.setlistfm.FmVenue
import io.github.magnusencoded.stationtostation.ui.isPlanned
import io.github.magnusencoded.stationtostation.ui.recordedAsThere
import io.github.magnusencoded.stationtostation.ui.showsMediaBlock
import java.time.LocalDate

/**
 * Synthetic **Gigs** for checking "I was there — record it" without a real timeline.
 * Every id, name and payload carries [ID_PREFIX]; nothing here reads an account, a
 * contact, a photo or the network.
 *
 * Time is moved by rewriting the stored night ([age]), never by touching the device
 * clock: the ticket plans are stored while their night is ahead, then their dates are
 * moved behind `today` and the app's own rules decide what is offered.
 */
object Fixture809Scenario {

    const val ID_PREFIX = "SYNTHETIC-809-"
    private const val CHECKED_IN_AT = 1_700_000_000_000L

    enum class Role(val ticket: Boolean = false) {
        UNMATCHED_LOCAL(ticket = true),
        MATCHED_CATALOGUE(ticket = true),
        DAY_OF,
        FUTURE,
        UNDATED,
        ATTENDED,
        CHECKED_IN,
    }

    fun gigId(role: Role): String = ID_PREFIX + role.name.lowercase().replace('_', '-')

    fun gig(role: Role, today: LocalDate, aged: Boolean = false): FmSetlist {
        val night: LocalDate? = when (role) {
            Role.UNMATCHED_LOCAL, Role.MATCHED_CATALOGUE ->
                if (aged) today.minusDays(30) else today.plusDays(30)
            Role.DAY_OF -> today
            Role.FUTURE -> today.plusDays(30)
            Role.UNDATED -> null
            Role.ATTENDED, Role.CHECKED_IN -> today.minusDays(30)
        }
        return FmSetlist(
            id = gigId(role),
            eventDate = night?.let(::fmDate),
            artist = FmArtist(name = "Synthetic ${role.name.lowercase()}"),
            venue = FmVenue(name = "Synthetic Hall"),
            url = if (role == Role.MATCHED_CATALOGUE) "https://fixture809.invalid/${gigId(role)}" else null,
        )
    }

    /** Stores every role as a plan; the two ticket plans start with their night ahead. */
    suspend fun seed(store: TimelineStore, today: LocalDate) {
        for (role in Role.values()) {
            val setlist = gig(role, today)
            store.savePlanned(setlist)
            when {
                role.ticket -> store.attachAdmissions(
                    setlist.id,
                    listOf(StoredAdmission(payload = "${ID_PREFIX}QR-${role.name}", symbology = "qr")),
                )
                role == Role.ATTENDED ->
                    store.saveAttendance(setlist.id, StoredAttendance(provenance = StoredAttendance.Provenance.ATTENDED))
                role == Role.CHECKED_IN -> store.saveAttendance(
                    setlist.id,
                    StoredAttendance(provenance = StoredAttendance.Provenance.CHECKED_IN, checkedInAt = CHECKED_IN_AT),
                )
            }
        }
    }

    /** Moves the two ticket plans' nights behind [today]. Nothing else changes. */
    suspend fun age(store: TimelineStore, today: LocalDate) {
        for (role in Role.values().filter { it.ticket }) store.savePlanned(gig(role, today, aged = true))
    }

    /**
     * What the "I was there" button does, by the same rule [GigController.recordWasThere]
     * applies: a stored plan whose night is behind [today] becomes `attended`.
     */
    suspend fun recordWasThere(store: TimelineStore, gigId: String, today: LocalDate): Boolean {
        val cache = store.load()
        val night = cache.planned().firstOrNull { it.id == gigId }?.localDate()
        val recorded = cache.attendance()[gigId]?.recordedAsThere(night, today) ?: return false
        store.saveAttendance(gigId, recorded)
        return true
    }

    data class Row(
        val setlist: FmSetlist,
        val attendance: StoredAttendance,
        val inFuture: Boolean,
        val showsMedia: Boolean,
    ) {
        val night: LocalDate? get() = setlist.localDate()
        val planned: Boolean get() = isPlanned(attendance.provenance)
    }

    /** Every stored synthetic Gig as the Future lane and the media rule read it, from disk. */
    suspend fun rows(store: TimelineStore): List<Row> {
        val cache = store.load()
        val attendance = cache.attendance()
        val planned = cache.planned()
        val future = plannedLane(planned, attendance).map { it.id }.toSet()
        return planned.mapNotNull { setlist ->
            val claim = attendance[setlist.id] ?: return@mapNotNull null
            Row(
                setlist = setlist,
                attendance = claim,
                inFuture = setlist.id in future,
                showsMedia = showsMediaBlock(isPlanned(claim.provenance), claim.provenance == StoredAttendance.Provenance.CHECKED_IN),
            )
        }.sortedBy { it.setlist.id }
    }
}
