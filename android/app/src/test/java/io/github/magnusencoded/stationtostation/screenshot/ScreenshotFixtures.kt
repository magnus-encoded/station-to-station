package io.github.magnusencoded.stationtostation.screenshot

import android.content.Context
import io.github.magnusencoded.stationtostation.AddGigLink
import io.github.magnusencoded.stationtostation.ErrorKind
import io.github.magnusencoded.stationtostation.HandoverRole
import io.github.magnusencoded.stationtostation.HandoverUi
import io.github.magnusencoded.stationtostation.SetlistSource
import io.github.magnusencoded.stationtostation.SongMatch
import io.github.magnusencoded.stationtostation.UiState
import io.github.magnusencoded.stationtostation.data.AccountsMove
import io.github.magnusencoded.stationtostation.data.Festivals
import io.github.magnusencoded.stationtostation.data.Friend
import io.github.magnusencoded.stationtostation.data.ProgrammeAct
import io.github.magnusencoded.stationtostation.data.StoredFestival
import io.github.magnusencoded.stationtostation.data.StoredLog
import io.github.magnusencoded.stationtostation.data.StoredProgramme
import io.github.magnusencoded.stationtostation.data.encodeProgramme
import io.github.magnusencoded.stationtostation.data.laneKey
import io.github.magnusencoded.stationtostation.data.exchange.ExchangePeer
import io.github.magnusencoded.stationtostation.data.exchange.HandoverPhase
import io.github.magnusencoded.stationtostation.data.exchange.HandoverProgress
import io.github.magnusencoded.stationtostation.data.exchange.HandoverReceipt
import io.github.magnusencoded.stationtostation.data.setlistfm.FmArtist
import io.github.magnusencoded.stationtostation.data.setlistfm.FmCity
import io.github.magnusencoded.stationtostation.data.setlistfm.FmCountry
import io.github.magnusencoded.stationtostation.data.setlistfm.FmSet
import io.github.magnusencoded.stationtostation.data.setlistfm.FmSets
import io.github.magnusencoded.stationtostation.data.setlistfm.FmSetlist
import io.github.magnusencoded.stationtostation.data.setlistfm.FmSong
import io.github.magnusencoded.stationtostation.data.setlistfm.FmTour
import io.github.magnusencoded.stationtostation.data.setlistfm.FmVenue
import io.github.magnusencoded.stationtostation.data.spotify.SpotifyAlbum
import io.github.magnusencoded.stationtostation.data.spotify.SpotifyArtist
import io.github.magnusencoded.stationtostation.data.spotify.SpotifyTrack
import java.io.File

internal object ScreenshotFixtures {

    private const val SAMPLE_KEY_A = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEAAAAAAAAAAAAAAAAAAAAAA=="
    private const val SAMPLE_KEY_B = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEBBBBBBBBBBBBBBBBBBBBBB=="

    val contactAstrid = Friend(
        setlistfm = "astrid_live",
        name = "Astrid",
        publicKey = SAMPLE_KEY_A,
    )

    val followedJonas = Friend(
        setlistfm = "jonas_gigs",
        name = "Jonas",
        publicKey = null,
    )

    val contactOnlyMina = Friend(
        setlistfm = "",
        name = "Mina",
        publicKey = SAMPLE_KEY_B,
    )

    val nearbyPeer = ExchangePeer(
        id = "ble-peer-1",
        name = "Soren",
        setlistfm = "soren_shows",
    )

    val osloVenue = FmVenue(
        name = "Sentrum Scene",
        city = FmCity(name = "Oslo", country = FmCountry(name = "Norway")),
    )

    val bergenVenue = FmVenue(
        name = "USF Verftet",
        city = FmCity(name = "Bergen", country = FmCountry(name = "Norway")),
    )

    val festivalVenue = FmVenue(
        name = "Toyenparken",
        city = FmCity(name = "Oslo", country = FmCountry(name = "Norway")),
    )

    val artistOpeth = FmArtist(mbid = "mbid-opeth", name = "Opeth", disambiguation = "Swedish progressive metal")
    val artistLeprous = FmArtist(mbid = "mbid-leprous", name = "Leprous", disambiguation = "Norwegian progressive band")
    val artistHaken = FmArtist(mbid = "mbid-haken", name = "Haken", disambiguation = "British progressive band")
    val artistRiverside = FmArtist(mbid = "mbid-riverside", name = "Riverside", disambiguation = "Polish progressive rock")

    val recentGig = FmSetlist(
        id = "gig-opeth-2026",
        eventDate = "20-05-2026",
        artist = artistOpeth,
        venue = osloVenue,
        tour = FmTour(name = "The Last Will and Testament Tour"),
        sets = FmSets(
            set = listOf(
                FmSet(
                    song = listOf(
                        FmSong(name = "Ghost of Perdition"),
                        FmSong(name = "Demon of the Fall"),
                        FmSong(name = "Windowpane"),
                        FmSong(name = "Sorceress"),
                    ),
                ),
                FmSet(
                    encore = 1,
                    song = listOf(
                        FmSong(name = "Deliverance"),
                    ),
                ),
            ),
        ),
        url = "https://www.setlist.fm/setlist/opeth/2026/sentrum-scene-oslo-norway-gig-opeth-2026.html",
    )

    val springGig = FmSetlist(
        id = "gig-leprous-2026",
        eventDate = "14-03-2026",
        artist = artistLeprous,
        venue = bergenVenue,
        tour = FmTour(name = "Melodies of Atonement"),
        sets = FmSets(
            set = listOf(
                FmSet(
                    song = listOf(
                        FmSong(name = "Silently Walking Alone"),
                        FmSong(name = "The Price"),
                        FmSong(name = "Slave"),
                    ),
                ),
            ),
        ),
    )

    val festivalGigDay1 = FmSetlist(
        id = "gig-fest-haken",
        eventDate = "07-08-2025",
        artist = artistHaken,
        venue = festivalVenue,
        sets = FmSets(
            set = listOf(FmSet(song = listOf(FmSong(name = "Taurus"), FmSong(name = "Cockroach King")))),
        ),
    )

    val festivalGigDay2 = FmSetlist(
        id = "gig-fest-riverside",
        eventDate = "08-08-2025",
        artist = artistRiverside,
        venue = festivalVenue,
        sets = FmSets(
            set = listOf(FmSet(song = listOf(FmSong(name = "Friend or Foe?"), FmSong(name = "Conceiving You")))),
        ),
    )

    val festivalIdentity = StoredFestival(
        id = "fest-nordic-2025",
        name = "Nordic Sound 2025",
        rangeFrom = "07-08-2025",
        rangeTo = "09-08-2025",
        setlistFmSlug = "nordic-sound-2025",
    )

    val handLoggedGig = FmSetlist(
        id = "local-night-2026",
        eventDate = "02-06-2026",
        artist = FmArtist(name = "Kalandra"),
        venue = FmVenue(name = "Rockefeller", city = FmCity(name = "Oslo", country = FmCountry(name = "Norway"))),
    )

    val plannedFutureGig = FmSetlist(
        id = "planned-haken-2026",
        eventDate = "03-07-2026",
        artist = artistHaken,
        venue = osloVenue,
    )

    val friendOnlyGig = FmSetlist(
        id = "gig-friend-only",
        eventDate = "10-04-2026",
        artist = artistRiverside,
        venue = osloVenue,
        sets = FmSets(
            set = listOf(FmSet(song = listOf(FmSong(name = "02 Panic Room")))),
        ),
    )

    val sampleMatches: List<SongMatch> = listOf(
        SongMatch(
            song = FmSong(name = "Ghost of Perdition"),
            searchArtist = "Opeth",
            included = true,
            loading = false,
            selected = SpotifyTrack(
                id = "tr-1",
                name = "Ghost of Perdition",
                uri = "spotify:track:tr1",
                artists = listOf(SpotifyArtist(name = "Opeth")),
                album = SpotifyAlbum(name = "Ghost Reveries"),
                durationMs = 629_000,
            ),
        ),
        SongMatch(
            song = FmSong(name = "Windowpane"),
            searchArtist = "Opeth",
            included = true,
            loading = false,
            selected = SpotifyTrack(
                id = "tr-2",
                name = "Windowpane",
                uri = "spotify:track:tr2",
                artists = listOf(SpotifyArtist(name = "Opeth")),
                album = SpotifyAlbum(name = "Damnation"),
                durationMs = 464_000,
            ),
        ),
        SongMatch(
            song = FmSong(name = "Deliverance"),
            searchArtist = "Opeth",
            included = false,
            loading = false,
            selected = null,
            error = "No match",
        ),
    )

    val populatedTimelineState = UiState(
        launched = true,
        onboarded = true,
        mySetlistFmUser = "magnus_test",
        myCardName = "Magnus",
        setlistFmReady = true,
        spotifyLoginReady = true,
        spotifyConnected = true,
        setlists = listOf(recentGig, springGig, festivalGigDay2, festivalGigDay1),
        setlistsTotal = 4,
        plannedGigs = listOf(plannedFutureGig),
        festivals = Festivals(
            byId = mapOf(festivalIdentity.id to festivalIdentity),
            idByShow = mapOf(
                festivalGigDay1.id to festivalIdentity.id,
                festivalGigDay2.id to festivalIdentity.id,
            ),
        ),
        friends = listOf(contactAstrid, followedJonas),
        showsByFriend = mapOf(
            contactAstrid.laneKey to listOf(recentGig, friendOnlyGig),
            followedJonas.laneKey to listOf(festivalGigDay2),
        ),
    )

    val populatedEventState = populatedTimelineState.copy(
        selectedSetlist = recentGig,
    )

    val emptyLogEventState = populatedTimelineState.copy(
        selectedSetlist = handLoggedGig,
        logsByGig = mapOf(handLoggedGig.id to StoredLog()),
    )

    val addGigDialogState = populatedTimelineState.copy(
        addGigLink = AddGigLink(
            artist = "Katatonia",
            venue = "John Dee",
            date = "18-07-2026",
        ),
    )

    val handoverOfferingState = UiState(
        launched = true,
        onboarded = true,
        handover = HandoverUi(
            role = HandoverRole.SOURCE,
            inviteUri = "station-to-station://handover?h=192.0.2.10&p=45123&fp=TESTFP000000&k=TESTKEY000000",
            progress = HandoverProgress(
                phase = HandoverPhase.TRANSFER,
                bytesDone = 4_200_000L,
                bytesTotal = 12_000_000L,
                items = 14,
                itemsTotal = 40,
            ),
        ),
    )

    val handoverReceiptState = UiState(
        launched = true,
        onboarded = true,
        handover = HandoverUi(
            role = HandoverRole.RECEIVER,
            receipt = HandoverReceipt(
                landed = 38,
                bytes = 12_000_000L,
                held = 38,
                fromGallery = 2,
                accountsMove = AccountsMove.ACKNOWLEDGED,
            ),
        ),
    )

    val sampleProgramme = StoredProgramme(
        id = "nordic2026",
        name = "Nordic Sound 2026",
        copyright = "Synthetic fixture",
        lastEdit = "2026-06-14",
        acts = listOf(
            ProgrammeAct(
                artist = "Opeth",
                date = "2026-06-15",
                start = "20:00",
                end = "21:30",
                stage = "Amfiet",
            ),
            ProgrammeAct(
                artist = "Leprous",
                date = "2026-06-15",
                start = "20:30",
                end = "21:45",
                stage = "Vindfruen",
            ),
            ProgrammeAct(
                artist = "Haken",
                date = "2026-06-15",
                start = "22:00",
                end = "23:15",
                stage = "Amfiet",
            ),
            ProgrammeAct(
                artist = "Riverside",
                date = "2026-06-16",
                start = "19:30",
                end = "20:45",
                stage = "Sirkus",
            ),
        ),
    )

    fun writeProgrammeCache(context: Context, programme: StoredProgramme = sampleProgramme) {
        File(context.filesDir, "programme.json").writeText(encodeProgramme(programme))
    }

    val importQuotaErrorState = UiState(
        launched = true,
        onboarded = true,
        setlistFmReady = true,
        mySetlistFmUser = "magnus_test",
        error = "The shared setlist.fm quota is spent for today.",
        errorKind = ErrorKind.SETLISTFM_SHARED_QUOTA,
    )

    val searchPopulatedState = UiState(
        launched = true,
        onboarded = true,
        setlistFmReady = true,
        spotifyConnected = true,
        artistQuery = "Opeth",
        artistResults = listOf(artistOpeth, artistLeprous, artistHaken),
    )

    val setlistsPopulatedState = UiState(
        launched = true,
        onboarded = true,
        source = SetlistSource.USER,
        setlistsTitle = "Opeth",
        setlists = listOf(recentGig, springGig),
        setlistsTotal = 25,
    )
}
