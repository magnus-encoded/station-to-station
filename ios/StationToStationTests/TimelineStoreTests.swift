import XCTest
@testable import StationToStation

/// `timelines.json` is the cross-platform contract, so these are the Android
/// TimelineStoreTest cases plus the ones only a second implementation can check:
/// that a cache written by Android loads here, and that writing from here does
/// not drop the fields only Android uses.
final class TimelineStoreTests: XCTestCase {

    private var files: [URL] = []

    override func tearDown() {
        files.forEach { try? FileManager.default.removeItem(at: $0) }
        files = []
        super.tearDown()
    }

    private func tempFile(contents: String? = nil) -> URL {
        let url = FileManager.default.temporaryDirectory
            .appendingPathComponent("timelines-\(UUID().uuidString).json")
        files.append(url)
        if let contents { try? contents.write(to: url, atomically: true, encoding: .utf8) }
        return url
    }

    private func store(_ file: URL? = nil) -> TimelineStore { TimelineStore(file: file ?? tempFile()) }

    private func show(_ id: String) -> FmSetlist {
        FmSetlist(id: id, eventDate: "25-06-2026", artist: FmArtist(name: "The Warning"))
    }

    // Ids fixed rather than random so an assertion can name one.
    private func photo(_ ref: String) -> StoredMedia {
        StoredMedia(id: "m-\(ref)", kind: StoredMedia.Kind.photo, ref: ref)
    }

    private func video(_ ref: String) -> StoredMedia {
        StoredMedia(id: "m-\(ref)", kind: StoredMedia.Kind.video, ref: ref)
    }

    private func playlist(_ id: String) -> StoredPlaylist {
        StoredPlaylist(url: "https://open.spotify.com/playlist/\(id)", name: "2026 – The Warning", trackCount: 19)
    }

    func testMissingFileLoadsEmptyRatherThanThrowing() async {
        let cache = await store().load()
        XCTAssertTrue(cache.shows.isEmpty)
        XCTAssertTrue(cache.festivalNames.isEmpty)
    }

    func testPublicGossipSurvivesRestartAndAnUnrelatedTimelineSave() async {
        let file = tempFile()
        let first = store(file)
        await first.updatePublicGossip { state in
            state.seen["already-relayed"] = 100000
            state.blocked.insert("blocked-author")
            state.recognition["gig-author"] = "contact-key"
        }
        let restarted = store(file)
        await restarted.save(shows: ["me": [show("a")]])
        let restored = await store(file).load().publicGossip
        XCTAssertEqual(restored.seen["already-relayed"], 100000)
        XCTAssertEqual(restored.blocked, ["blocked-author"])
        XCTAssertEqual(restored.recognition["gig-author"], "contact-key")
    }

    func testASavedTimelineRoundTrips() async {
        let s = store()
        await s.save(shows: ["magnus": [show("a"), show("b")]])
        let loaded = await s.load()
        XCTAssertEqual(["a", "b"], loaded.shows["magnus"]?.map(\.id))
    }

    func testSavingOneLaneLeavesTheOthersAlone() async {
        let s = store()
        await s.save(shows: ["magnus": [show("a")]])
        await s.save(shows: ["Ozzy": [show("b")]])
        let shows = await s.load().shows
        XCTAssertEqual(["a"], shows["magnus"]?.map(\.id))
        XCTAssertEqual(["b"], shows["Ozzy"]?.map(\.id))
    }

    func testAFailedFetchDoesNotWipeTheLastGoodLane() async {
        let s = store()
        await s.save(shows: ["Ozzy": [show("a")]])
        // A failed fetch never reaches the store now; this is the belt to that brace,
        // an empty answer over a Lane that had Nights.
        await s.save(shows: ["Ozzy": []])
        let loaded = await s.load()
        XCTAssertEqual(["a"], loaded.shows["Ozzy"]?.map(\.id))
    }

    /// #405: an empty Lane setlist.fm has answered for is held, not dropped, so the
    /// next launch does not read it as never asked and fetch it again.
    func testAnEmptyLaneIsHeldWhereNothingWas() async {
        let s = store()
        await s.save(shows: ["Ozzy": []])
        let loaded = await s.load()
        XCTAssertEqual([], loaded.shows["Ozzy"]?.map(\.id))
    }

    /// #405: a Contact's Nights off a Reconcile are held in the same `shows` map a fetched
    /// Lane is, under their Lane key — no new stored field — and survive a relaunch.
    func testAContactsReconciledNightsAreHeldUnderTheirLaneAndAddedTo() async {
        let s = store()
        await s.mergeContactNights("key:0123456789abcdef", [show("a")])
        await s.mergeContactNights("key:0123456789abcdef", [show("a"), show("b")])
        let loaded = await s.load()
        XCTAssertEqual(["a", "b"], Set(loaded.shows["key:0123456789abcdef"]?.map(\.id) ?? []))
    }

    /// The screen takes the Lane whole from here, so it must be the Lane, not the Nights touched.
    func testAWithdrawalReturnsTheWholeLaneAsWritten() async {
        let s = store()
        await s.mergeContactNights("dio", [show("a"), show("b"), show("c")])

        let (lane, _) = await s.mergeContactNights("dio", [], ["a"])

        XCTAssertEqual(["b", "c"], Set(lane?.map(\.id) ?? []))
        let loaded = await s.load()
        XCTAssertEqual(lane?.map(\.id), loaded.shows["dio"]?.map(\.id))
    }

    /// #405: a Contact's offer is held apart from the Night until answered, and accepting it
    /// on a Night nothing hung off yet mints that Night's **Gig** to file it on.
    func testAnOfferIsHeldUntilAcceptedThenFiledOnMyNight() async {
        let s = store()
        let item = StoredMedia(id: "m-received", kind: StoredMedia.Kind.photo, ref: "file:///received", from: "k-mia")
        await s.holdMediaOffers(["their-night": MediaOffer(date: "25-06-2026", media: [item])])
        var loaded = await s.load()
        XCTAssertTrue(loaded.media().isEmpty)
        XCTAssertEqual(["m-received"], loaded.mediaOffers["their-night"]?.media.map(\.id))

        await s.acceptMediaOffer("their-night", key: "sl-a")

        loaded = await s.load()
        XCTAssertEqual(["m-received"], loaded.media()["sl-a"]?.map(\.id))
        XCTAssertTrue(loaded.mediaOffers.isEmpty)
        XCTAssertEqual(loaded.gigForSetlist("sl-a")?.id, loaded.nightJoins["their-night"])
    }

    func testADeclinedOfferLeavesMyNightsAsTheyWere() async {
        let s = store()
        let item = StoredMedia(id: "m-received", kind: StoredMedia.Kind.photo, ref: "file:///received")
        await s.holdMediaOffers(["their-night": MediaOffer(date: "25-06-2026", media: [item])])
        await s.declineMediaOffer("their-night")

        let loaded = await s.load()
        XCTAssertTrue(loaded.media().isEmpty)
        XCTAssertTrue(loaded.gigs.isEmpty)
        XCTAssertTrue(loaded.nightJoins.isEmpty)
        XCTAssertEqual(["m-received"], loaded.mediaOffers["their-night"]?.declined)
    }

    /// #405: both answers to a *maybe* are kept, and read back under the Spine's ids.
    func testAMaybeAnsweredEitherWaySurvivesARelaunch() async {
        let s = store()
        await s.joinNight("their-a", key: "sl-a")
        await s.dismissMaybe("their-b", key: "sl-b")

        let loaded = await s.load()
        XCTAssertEqual(["their-a": "sl-a"], loaded.spineJoins())
        XCTAssertEqual(["their-b": Set(["sl-b"])], loaded.spineDismissals())
        XCTAssertEqual(loaded.gigForSetlist("sl-a")?.id, loaded.nightJoins["their-a"])
    }

    /// Asked and answered are different facts: an evening with no festival behind it
    /// must be remembered as asked, or every launch re-asks the whole timeline.
    func testFestivalsAskedAccumulatesAcrossSaves() async {
        let s = store()
        await s.save(festivalsAsked: ["a"])
        await s.save(festivalsAsked: ["b"])
        let loaded = await s.load()
        XCTAssertEqual(Set(["a", "b"]), loaded.festivalsAsked)
    }

    func testAnAuthoredIdentitySurvivesAScrapedOneArrivingLater() async {
        let s = store()
        let mine = StoredFestival(
            id: "f1", name: "Piknik i Parken", source: StoredFestival.FestivalSource.authored
        )
        await s.save(festivals: ["f1": mine])
        await s.save(festivals: ["f1": StoredFestival(
            id: "f1", name: "PiP", source: StoredFestival.FestivalSource.scraped
        )])
        let loaded = await s.load()
        XCTAssertEqual(mine, loaded.festivals["f1"])
    }

    func testFestivalsAndFestivalIdByShowRoundTripThroughASave() async {
        let s = store()
        let identity = StoredFestival(
            id: "f1", name: "Piknik i Parken", source: StoredFestival.FestivalSource.authored
        )
        await s.save(festivals: ["f1": identity], festivalIdByShow: ["a": "f1"])
        let loaded = await s.load()
        XCTAssertEqual(identity, loaded.festivals["f1"])
        XCTAssertEqual("f1", loaded.festivalIdByShow["a"])
    }

    func testANightRemembersThePlaylistItBecame() async {
        let s = store()
        await s.save(shows: ["magnus": [show("a")]])
        await s.save(playlists: ["a": playlist("p1")])
        // A later save of the shows must not drop it: the two write independently.
        await s.save(shows: ["magnus": [show("a"), show("b")]])
        let loaded = await s.load()
        XCTAssertEqual(19, loaded.playlists()["a"]?.first?.trackCount)
        XCTAssertEqual(["a", "b"], loaded.shows["magnus"]?.map(\.id))
    }

    func testConvertingANightAgainKeepsTheLinkAlreadySentToSomeone() async {
        let s = store()
        await s.save(playlists: ["a": playlist("p1")])
        await s.save(playlists: ["a": playlist("p2")])
        let loaded = await s.load()
        XCTAssertEqual(
            ["https://open.spotify.com/playlist/p1", "https://open.spotify.com/playlist/p2"],
            loaded.playlists()["a"]?.map(\.url)
        )
    }

    func testRecordingTheSamePlaylistTwiceDoesNotDuplicateIt() async {
        let s = store()
        await s.save(playlists: ["a": playlist("p1")])
        await s.save(playlists: ["a": playlist("p1")])
        let loaded = await s.load()
        XCTAssertEqual(1, loaded.playlists()["a"]?.count)
    }

    func testRemovingAPlaylistDropsOnlyThatLink() async {
        let s = store()
        await s.save(playlists: ["a": playlist("p1")])
        await s.save(playlists: ["a": playlist("p2")])
        await s.removePlaylist(setlistId: "a", url: "https://open.spotify.com/playlist/p1")
        let loaded = await s.load()
        XCTAssertEqual(["https://open.spotify.com/playlist/p2"], loaded.playlists()["a"]?.map(\.url))
    }

    func testACacheWrittenBeforePlaylistsWereAListStillLoadsItsTimelines() async {
        // The shape a previous build wrote: playlists as one entry per night.
        let file = tempFile(contents: """
        {"shows":{"magnus":[{"id":"a","eventDate":"25-06-2026"}]},\
        "festivalNames":{},"playlists":{"a":{"url":"u","name":"n","trackCount":3}}}
        """)
        let loaded = await TimelineStore(file: file).load()
        XCTAssertEqual(["a"], loaded.shows["magnus"]?.map(\.id))
        XCTAssertTrue(loaded.playlists().isEmpty)
    }

    func testAnUnreadableCacheDegradesToEmptyInsteadOfCrashingTheLaunch() async {
        let loaded = await TimelineStore(file: tempFile(contents: "{ not json")).load()
        XCTAssertTrue(loaded.shows.isEmpty)
    }

    func testSongOffsetsSurviveASaveOfTheShowsAroundThem() async {
        let s = store()
        await s.saveMedia(setlistId: "a", media: [video("content://rec.mp4")])
        await s.saveSongOffsets(mediaId: "m-content://rec.mp4", offsets: [0, 214_000, -1])
        await s.save(shows: ["magnus": [show("a")]])
        let loaded = await s.load()
        XCTAssertEqual([0, 214_000, -1], loaded.media()["a"]?.first?.songOffsets)
    }

    func testRestampingARecordingReplacesItsOffsets() async {
        let s = store()
        await s.saveMedia(setlistId: "a", media: [video("content://rec.mp4")])
        await s.saveSongOffsets(mediaId: "m-content://rec.mp4", offsets: [0, 100])
        await s.saveSongOffsets(mediaId: "m-content://rec.mp4", offsets: [0, 250])
        let loaded = await s.load()
        XCTAssertEqual([0, 250], loaded.media()["a"]?.first?.songOffsets)
    }

    /// The shape #27 needed and a night-keyed map could not express.
    func testTwoRecordingsOfOneNightEachCarryTheirOwnStamps() async {
        let s = store()
        await s.saveMedia(setlistId: "a", media: [video("content://one.mp4"), video("content://two.mp4")])
        await s.saveSongOffsets(mediaId: "m-content://one.mp4", offsets: [0, 100])
        await s.saveSongOffsets(mediaId: "m-content://two.mp4", offsets: [0, 250])
        let media = await s.load().media()["a"] ?? []
        XCTAssertEqual([0, 100], media[0].songOffsets)
        XCTAssertEqual([0, 250], media[1].songOffsets)
    }

    func testTheReportedTotalSurvivesAReloadSoPagingCanResume() async {
        let s = store()
        await s.save(shows: ["dizzi90": [show("a")]], attendedTotals: ["dizzi90": 169])
        // A later save of more shows must not drop the total already learned.
        await s.save(shows: ["dizzi90": [show("a"), show("b")]])
        let loaded = await s.load()
        XCTAssertEqual(169, loaded.attendedTotals["dizzi90"])
    }

    // MARK: - The cross-platform contract

    /// A cache exactly as the Android build writes it (kotlinx with
    /// encodeDefaults: every key present, nulls explicit) must load here and
    /// produce the same spine. This is the strongest single check available
    /// without two devices in the same room.
    func testACacheWrittenByAndroidLoadsAndYieldsTheSameSpine() async {
        let file = tempFile(contents: """
        {"shows":{"dizzi90":[\
        {"id":"a1","eventDate":"25-06-2026","artist":{"mbid":"m1","name":"Gojira","sortName":"Gojira","disambiguation":null},\
        "venue":{"name":"Ekebergsletta","city":{"name":"Oslo","country":{"name":"Norway"}}},"tour":null,\
        "sets":{"set":[{"name":null,"encore":null,"song":[{"name":"Flying Whales","info":null,"tape":false,"cover":null}]}]},\
        "url":"https://www.setlist.fm/setlist/a1.html","info":null},\
        {"id":"a2","eventDate":"24-06-2026","artist":{"mbid":"m2","name":"Ghost"},\
        "venue":{"name":"Ekebergsletta","city":{"name":"Oslo","country":{"name":"Norway"}}},\
        "sets":{"set":[]},"url":null,"info":"First show in Norway"}]},\
        "festivalNames":{"a1":"Tons of Rock 2026"},"festivalsMigrated":true,\
        "festivals":{"tor":{"id":"tor","name":"Tons of Rock 2026","rangeFrom":"24-06-2026",\
        "rangeTo":"27-06-2026","setlistFmSlug":"tons-of-rock-2026-6bd52ece","mbid":null,\
        "source":"scraped","dayMembership":null,"setTimes":null}},\
        "festivalIdByShow":{"a1":"tor","a2":"tor"},"festivalsAsked":["a1","a2"],\
        "playlistsMade":{},"attendedTotals":{"dizzi90":169},\
        "photosBySetlist":{"a1":["content://media/external/images/media/42"]},\
        "songOffsetsBySetlist":{"a1":[0,214000,-1]}}
        """)
        let cache = await TimelineStore(file: file).load()

        XCTAssertEqual(["a1", "a2"], cache.shows["dizzi90"]?.map(\.id))
        XCTAssertEqual(169, cache.attendedTotals["dizzi90"])
        // Dead since #166 but still written by Android, so still carried here.
        XCTAssertEqual("Tons of Rock 2026", cache.festivalNames["a1"])
        XCTAssertEqual("Tons of Rock 2026", cache.festivals["tor"]?.name)
        // No video among that night's media, so the stamps stay in the dead key
        // rather than being guessed onto a photo. See the one-video rule below.
        XCTAssertEqual([0, 214_000, -1], cache.songOffsetsBySetlist["a1"])

        // The same two shows, grouped by this platform's rules: one **Festival**,
        // because the identity Android stored says both nights are that festival.
        // Without it they would be two nights at one address (#166) — which is the
        // whole reason the identity, and not the name, crosses between the builds.
        let rows = weaveTimelines(
            mine: cache.shows["dizzi90"] ?? [], festivals: cache.festivalIdentities()
        )
        XCTAssertEqual(1, rows.count)
        guard case .festival(let identity, let shows) = rows[0].node else {
            return XCTFail("expected one festival node")
        }
        XCTAssertEqual("Tons of Rock 2026", identity.name)
        XCTAssertEqual(2, shows.count)
        XCTAssertEqual("Flying Whales", shows[0].performed().first?.name)
        XCTAssertEqual("Ekebergsletta, Oslo, Norway", shows[0].venueLine())
    }

    /// Writing from iOS must not silently drop the fields only Android fills in.
    /// A round of saves from this side is otherwise a data-loss event the user
    /// only discovers on the other phone.
    func testAWriteFromHereKeepsTheFieldsOnlyAndroidUses() async {
        let file = tempFile(contents: """
        {"shows":{},"festivalNames":{},"playlistsMade":{},"attendedTotals":{},\
        "photosBySetlist":{"a1":["content://x/1"]},"songOffsetsBySetlist":{"a1":[0,5000]},\
        "attendanceByGig":{"a1":{"provenance":"checked_in","checkedInAt":1750000000000,\
        "venueLat":59.9,"venueLon":10.7}}}
        """)
        let s = TimelineStore(file: file)
        await s.save(shows: ["dizzi90": [show("b1")]])
        let loaded = await s.load()
        XCTAssertEqual(["content://x/1"], loaded.media()["a1"]?.map(\.ref))
        XCTAssertEqual([0, 5000], loaded.songOffsetsBySetlist["a1"])
        // #29's check-in is the newest Android-only field, and the one a Reliver
        // would most notice losing: it is evidence they were there.
        XCTAssertEqual("checked_in", loaded.attendance()["a1"]?.provenance)
        XCTAssertEqual(1_750_000_000_000, loaded.attendance()["a1"]?.checkedInAt)
        XCTAssertEqual(59.9, loaded.attendance()["a1"]?.venueLat)
        XCTAssertEqual(["b1"], loaded.shows["dizzi90"]?.map(\.id))
    }

    /// The keys iOS has never heard of at all — my **Logs** of the nights, the
    /// catalogue, the two tier-upgrade fields — plus `text` and `verdict` inside a
    /// **Note**. `Codable` drops what it never decoded, so before #168 the first
    /// save from this side erased every one of them, and a **Log** has no upstream:
    /// nothing can put it back.
    ///
    /// `bills` is one of these again as of #391: `StoredBill`/`StoredAct` were
    /// decommissioned and neither twin models the key any more, so a `bills` key
    /// left over in an old file is exactly the same case as `catalogueByArtist` —
    /// carried untouched, never read, no shape asserted on it.
    func testAWriteFromHereKeepsTheKeysThisPlatformHasNeverHeardOf() async throws {
        let file = tempFile(contents: """
        {"shows":{},"festivalNames":{},"gigs":{"g1":{"id":"g1","date":"25-06-2026",\
        "artist":"Gojira","venue":"Ekebergsletta","setlistId":null,"createdAt":1}},\
        "gigMedia":{"g1":[{"id":"n1","kind":"note","ref":"","capturedAt":null,"from":null,\
        "personal":true,"pointer":null,"songOffsets":[],\
        "text":"Best encore I have stood through.","verdict":"double_up"}]},\
        "bills":{"b1":{"id":"b1","name":"Tons of Rock 2026","city":"Oslo"}},\
        "gigLogs":{"g1":{"songs":["Flying Whales",""],"closed":false}},\
        "sharedNights":["g1"],"mediaTierMigrated":true,\
        "catalogueByArtist":{"mb-1":["Flying Whales","Stranded"]}}
        """)
        let s = TimelineStore(file: file)
        await s.save(shows: ["dizzi90": [show("b1")]])

        let json = try JSONSerialization.jsonObject(with: Data(contentsOf: file)) as? [String: Any]
        // Asserted against the raw file rather than a decoded cache, because the
        // whole point is that this platform models almost none of these — carrying
        // them is what the file says, not what a Swift type remembered. (gigLogs
        // became the exception in #169; see below.)
        XCTAssertEqual(["b1"], (json?["bills"] as? [String: Any])?.keys.sorted())
        // gigLogs is the exception since #169: it is modelled now, not carried, so
        // this asserts it survives *decoding and re-encoding* rather than surviving
        // untouched. The Gap in the middle is the part a lossy round-trip would eat.
        XCTAssertEqual(["g1"], (json?["gigLogs"] as? [String: Any])?.keys.sorted())
        let log = (json?["gigLogs"] as? [String: Any])?["g1"] as? [String: Any]
        XCTAssertEqual(["Flying Whales", ""], log?["songs"] as? [String])
        XCTAssertEqual(false, log?["closed"] as? Bool)
        XCTAssertEqual(["g1"], json?["sharedNights"] as? [String])
        XCTAssertEqual(true, json?["mediaTierMigrated"] as? Bool)
        XCTAssertEqual(
            ["Flying Whales", "Stranded"],
            (json?["catalogueByArtist"] as? [String: [String]])?["mb-1"]
        )

        // The two inside StoredMedia are modelled rather than carried — a note
        // round-trips through the same decode every photo does, so raw carrying
        // could never have reached them. #170 needs them on this side anyway.
        let loaded = await s.load()
        let note = loaded.gigMedia["g1"]?.first
        XCTAssertEqual(StoredMedia.Kind.note, note?.kind)
        XCTAssertEqual("Best encore I have stood through.", note?.text)
        XCTAssertEqual("double_up", note?.verdict)
        XCTAssertEqual(true, note?.personal)
        XCTAssertEqual(["b1"], loaded.shows["dizzi90"]?.map(\.id))
    }

    /// Every key kotlinx expects is present in what we write, so the file we
    /// hand back is one an Android build can read without its own tolerance
    /// rules doing the work.
    func testWhatWeWriteCarriesEveryKeyAndroidExpects() async throws {
        let file = tempFile()
        await TimelineStore(file: file).save(shows: ["dizzi90": [show("a")]])
        let json = try JSONSerialization.jsonObject(with: Data(contentsOf: file)) as? [String: Any]
        XCTAssertEqual(
            // gigLogs joined the list in #169: iOS models it rather than carrying it
            // blind, so it writes the key itself instead of only echoing one it found.
            // Android reads an absent or empty map the same way. `bills` left the list
            // in #391 with `StoredBill`/`StoredAct` themselves: neither twin writes it
            // any more. `mediaOffers` and `nightJoins` joined it in #405: a Contact's media
            // for a Night I have not joined waits apart from `gigMedia`, and accepting it
            // records the join. Android declares both with defaults, so an absent key is
            // an empty map there too. `nightDismissals` joined it later in #405: a
            // *maybe* answered "not the same", kept per pair and never sent; declared
            // with a default on Android for the same reason.
            ["attendanceByGig", "attendedTotals", "calendarEventByGig",
             "festivalIdByShow", "festivalNames", "festivals", "festivalsAsked",
             "gigAttendance", "gigCalendarEvent", "gigLogs", "gigMedia", "gigPhotos", "gigPlanned",
             "gigPlaylists", "gigSongOffsets", "gigs", "hiddenLines", "mediaOffers", "nightDismissals", "nightJoins", "photosBySetlist", "plannedShows", "playlistsMade", "publicGossip",
             "shows", "songOffsetsBySetlist"],
            json?.keys.sorted()
        )
    }

    /// Before #107 these two were not carried at all: a save from iOS silently
    /// dropped the gigs Android held tickets for and the calendar events it had
    /// made. They are dead keys now, but dead is not the same as gone — an older
    /// Android build reading this file still expects to find them.
    func testAWriteFromHereKeepsTheDeadKeysAnOlderBuildStillReads() async {
        let file = tempFile(contents: """
        {"plannedShows":[{"id":"oya","eventDate":"25-06-2026"}],\
        "calendarEventByGig":{"oya":"content://com.android.calendar/events/42"}}
        """)
        let s = TimelineStore(file: file)
        await s.save(shows: ["dizzi90": [show("b1")]])
        let loaded = await s.load()
        XCTAssertEqual(["oya"], loaded.plannedShows.map(\.id))
        XCTAssertEqual("content://com.android.calendar/events/42", loaded.calendarEventByGig["oya"])
    }

    // MARK: - #107: a Gig gets an identity the app owns

    /// The migration has to produce the *same* ids here as on Android, or a user
    /// with two phones ends up with two histories of the same nights. Asserted
    /// against fixed values rather than against Android, so neither platform can
    /// drift by agreeing with itself.
    func testAnOldCacheMigratesEveryMapOntoOneGigPerNight() async {
        let file = tempFile(contents: """
        {"shows":{"magnus":[{"id":"a1","eventDate":"25-06-2026",\
        "artist":{"name":"Gojira"},"venue":{"name":"Ekebergsletta"}}]},\
        "playlistsMade":{"a1":[{"url":"u","name":"n","trackCount":3}]},\
        "photosBySetlist":{"a1":["content://photo1","content://rec.mp4"]},\
        "songOffsetsBySetlist":{"a1":[0,214000]},\
        "attendanceByGig":{"a1":{"provenance":"checked_in","checkedInAt":42}},\
        "calendarEventByGig":{"a1":"content://cal/7"}}
        """)
        let cache = await TimelineStore(file: file).load()

        XCTAssertEqual(1, cache.gigs.count)
        let gig = cache.gigs.values.first!
        XCTAssertEqual("a1", gig.setlistId)
        XCTAssertEqual("6033fd8a-ff1e-5334-854f-5e2edfd5a255", gig.id)
        // The facts of the night are filled in from the show the cache already held.
        XCTAssertEqual("25-06-2026", gig.date)
        XCTAssertEqual("Gojira", gig.artist)
        XCTAssertEqual("Ekebergsletta", gig.venue)
        // Everything still resolves, under the id the screens use.
        XCTAssertEqual(["content://photo1", "content://rec.mp4"], cache.media()["a1"]?.map(\.ref))
        XCTAssertEqual([0, 214_000], cache.media()["a1"]?.last?.songOffsets)
        XCTAssertEqual(42, cache.attendance()["a1"]?.checkedInAt)
        XCTAssertEqual("content://cal/7", cache.calendarEvents()["a1"])
        XCTAssertEqual(1, cache.playlists()["a1"]?.count)
    }

    func testTheOldKeysSurviveTheMigrationSoAnOlderBuildIsUnharmed() async {
        let file = tempFile(contents: #"{"photosBySetlist":{"a1":["content://photo1"]}}"#)
        let s = TimelineStore(file: file)
        await s.save(shows: ["magnus": [show("b")]])
        let loaded = await s.load()
        XCTAssertEqual(["content://photo1"], loaded.photosBySetlist["a1"])
        XCTAssertEqual(["content://photo1"], loaded.media()["a1"]?.map(\.ref))
    }

    func testMigratingTwiceChangesNothing() async {
        let file = tempFile(contents: #"{"photosBySetlist":{"a1":["content://photo1"]}}"#)
        let s = TimelineStore(file: file)
        let first = Set(await s.load().gigs.keys)
        await s.saveMedia(setlistId: "a1", media: [photo("content://photo1"), photo("content://photo2")])
        let loaded = await s.load()
        XCTAssertEqual(first, Set(loaded.gigs.keys))
        XCTAssertEqual(2, loaded.media()["a1"]?.count)
    }

    /// The assertion #107 exists for: a night carrying everything a night can
    /// carry appears on setlist.fm, and nothing is orphaned by the good news.
    func testAdoptingASetlistIdPreservesEveryAssociation() async {
        let s = store()
        let gigId = await s.createLocalGig(date: "25-06-2026", artist: "The Warning", venue: "Vaterland")
        await s.saveMedia(setlistId: gigId, media: [photo("content://photo1"), video("content://rec.mp4")])
        await s.saveSongOffsets(mediaId: "m-content://rec.mp4", offsets: [0, 214_000])
        await s.save(playlists: [gigId: playlist("p1")])

        let adopted = await s.adoptSetlistId(gigId: gigId, setlistId: "63de6d5b")
        XCTAssertTrue(adopted)

        let after = await s.load()
        XCTAssertEqual("63de6d5b", after.setlistIdFor(gigId))
        XCTAssertEqual(
            ["content://photo1", "content://rec.mp4"],
            after.media()["63de6d5b"]?.map(\.ref)
        )
        XCTAssertEqual([0, 214_000], after.media()["63de6d5b"]?.last?.songOffsets)
        XCTAssertEqual(1, after.playlists()["63de6d5b"]?.count)
        XCTAssertEqual(1, after.gigs.count)
    }

    func testAdoptionCombinesBothLogsAndKeepsCheckInAcrossRestart() async {
        // Exercise both survivor directions: the local Gig can be older or newer.
        for localIsOlder in [true, false] {
            let file = tempFile()
            let s = store(file)
            if !localIsOlder {
                await s.saveMedia(setlistId: "fm-night", media: [photo("vendor")])
            }
            let local = await s.createLocalGig(date: "25-06-2026", artist: "The Warning", venue: "Vaterland")
            await s.saveMedia(setlistId: local, media: [photo("local")])
            if localIsOlder {
                await s.saveMedia(setlistId: "fm-night", media: [photo("vendor")])
            }
            let before = await s.load()
            let holder = before.gigForSetlist("fm-night")!.id
            let keep = localIsOlder ? local : holder
            let gone = localIsOlder ? holder : local
            await s.saveLog(setlistId: keep, log: StoredLog(songs: ["Intro", "Shared"],
                lineNumbers: [4, 8], nextLineNumber: 9))
            await s.saveLog(setlistId: gone, log: StoredLog(songs: ["Shared", "Encore"]))
            await s.saveAttendance(setlistId: keep, attendance: StoredAttendance(provenance: "planned"))
            await s.saveAttendance(setlistId: gone, attendance: StoredAttendance(provenance: "checked_in", checkedInAt: 42))

            let adopted = await s.adoptSetlistId(gigId: local, setlistId: "fm-night")
            XCTAssertTrue(adopted)
            let after = await store(file).load()
            XCTAssertEqual(Set(after.gigs.keys), [keep])
            XCTAssertEqual(after.gigForSetlist("fm-night")?.id, keep)
            XCTAssertEqual(after.gigLogs[keep]?.songs, ["Intro", "Shared", "Encore"])
            XCTAssertEqual(after.gigLogs[keep]?.lineNumbers, [4, 8, 9])
            XCTAssertNil(after.gigLogs[gone])
            XCTAssertEqual(after.gigAttendance[keep]?.provenance, "checked_in")
            XCTAssertEqual(after.gigAttendance[keep]?.checkedInAt, 42)
            XCTAssertEqual(Set(after.gigMedia[keep, default: []].map(\.ref)), ["local", "vendor"])

            let repeated = await s.adoptSetlistId(gigId: local, setlistId: "fm-night")
            XCTAssertFalse(repeated)
            let restarted = await store(file).load()
            XCTAssertEqual(restarted.gigLogs, after.gigLogs)
        }
    }

    func testAdoptingASecondSetlistIdIsRefused() async {
        let s = store()
        let gigId = await s.createLocalGig(date: "25-06-2026", artist: "The Warning", venue: "Vaterland")
        let first = await s.adoptSetlistId(gigId: gigId, setlistId: "63de6d5b")
        let second = await s.adoptSetlistId(gigId: gigId, setlistId: "other")
        XCTAssertTrue(first)
        XCTAssertFalse(second)
        let after = await s.load()
        XCTAssertEqual("63de6d5b", after.setlistIdFor(gigId))
    }

    func testANightIsFoundFromEitherEnd() async {
        let s = store()
        await s.saveMedia(setlistId: "63de6d5b", media: [photo("content://photo1")])
        let cache = await s.load()
        let gig = cache.gigForSetlist("63de6d5b")
        XCTAssertEqual("63de6d5b", gig?.setlistId)
        XCTAssertEqual("63de6d5b", cache.setlistIdFor(gig!.id))
        XCTAssertEqual(1, cache.gigs.count)
    }

    /// A local-only Gig cannot be a **Crossing** — the weave keys on setlist.fm
    /// ids, and this night has none. #34 accepts that consequence; pinned here as
    /// behaviour rather than prose.
    func testALocalOnlyGigHasNoSetlistId() async {
        let s = store()
        let gigId = await s.createLocalGig(date: "25-06-2026", artist: "Local Band", venue: "A basement")
        let cache = await s.load()
        XCTAssertNil(cache.setlistIdFor(gigId))
        XCTAssertEqual(gigId, cache.keyOf(gigId))
        XCTAssertTrue(cache.gigs.values.allSatisfy { $0.setlistId == nil })
    }

    // MARK: - #97: media becomes a record

    private func oldCache(_ photos: String, offsets: String = "[0,214000]") -> TimelineStore {
        TimelineStore(file: tempFile(contents:
            #"{"photosBySetlist":{"a1":\#(photos)},"songOffsetsBySetlist":{"a1":\#(offsets)}}"#))
    }

    func testANightWithExactlyOneVideoTakesTheStampsThatWereTheNights() async {
        let cache = await oldCache(#"["content://photo.jpg","content://rec.mp4"]"#).load()
        let media = cache.media()["a1"] ?? []
        XCTAssertEqual([StoredMedia.Kind.photo, StoredMedia.Kind.video], media.map(\.kind))
        XCTAssertEqual([], media[0].songOffsets)
        XCTAssertEqual([0, 214_000], media[1].songOffsets)
    }

    func testANightWithNoVideoLeavesItsStampsInTheDeadKey() async {
        let cache = await oldCache(#"["content://photo.jpg"]"#).load()
        XCTAssertEqual([], cache.media()["a1"]?.first?.songOffsets)
        // Nothing is lost — and a guess would have been worse than declining:
        // there is no recording to be right about.
        XCTAssertEqual([0, 214_000], cache.songOffsetsBySetlist["a1"])
    }

    func testANightWithTwoVideosLeavesItsStampsPutRatherThanGuessing() async {
        let cache = await oldCache(#"["content://one.mp4","content://two.mp4"]"#).load()
        XCTAssertTrue((cache.media()["a1"] ?? []).allSatisfy { $0.songOffsets.isEmpty })
        XCTAssertEqual([0, 214_000], cache.songOffsetsBySetlist["a1"])
    }

    /// Fixed rather than recomputed here: Android asserts the same literal, so
    /// neither platform can drift by agreeing with its own arithmetic.
    func testMigratedMediaIdsAreDerived() async {
        let cache = await oldCache(#"["content://photo.jpg"]"#).load()
        XCTAssertEqual("70c08466-7711-5bc1-a64c-519669c9a42a", cache.media()["a1"]?.first?.id)
    }

    func testPersonalSurvivesTheMigrationAsFalseAndIsNeverInferred() async {
        let cache = await oldCache(#"["content://photo.jpg","content://rec.mp4"]"#).load()
        let media = cache.media()["a1"] ?? []
        XCTAssertTrue(media.allSatisfy { !$0.personal })
        // Nor is anything invented for the fields only a live attach can know.
        XCTAssertTrue(media.allSatisfy { $0.capturedAt == nil && $0.from == nil })
    }

    func testTheOldPhotoKeysSurviveTheMediaMigration() async {
        let s = oldCache(#"["content://photo.jpg"]"#)
        await s.saveMedia(setlistId: "a1", media: [photo("content://photo.jpg"), photo("content://new.jpg")])
        let cache = await s.load()
        XCTAssertEqual(["content://photo.jpg"], cache.photosBySetlist["a1"])
        XCTAssertEqual(2, cache.media()["a1"]?.count)
    }

    /// The same ticket again, now with its file kept (#568), gives the stored Admission that file.
    func testTheSameTicketAgainWithItsFileGivesTheStoredAdmissionThatFile() {
        let stored = [StoredAdmission(payload: "U1lOVEg=", symbology: "maxicode")]
        let again = [StoredAdmission(payload: "U1lOVEg=", symbology: "maxicode", original: "kept.pdf")]

        XCTAssertEqual(again, mergedAdmissions(stored, again))
        XCTAssertEqual(again, mergedAdmissions(again, stored))
        XCTAssertEqual(again, mergedAdmissions(again, [StoredAdmission(payload: "U1lOVEg=", symbology: "maxicode",
                                                                       original: "other.pdf")]))
    }

    /// A kept original's name from another phone names a file this phone has not got.
    func testARecordFromAnotherPhoneArrivesWithNoOriginalNames() {
        var theirs = StoredAttendance()
        theirs.admissions = [StoredAdmission(payload: "U1lOVEg=", symbology: "maxicode", original: "theirs.pdf")]

        XCTAssertEqual([nil], theirs.withoutOriginals().admissions.map(\.original))
    }

    /// The same ticket again, now with its seat read, gives the stored Admission that seat.
    func testTheSameTicketAgainWithItsSeatGivesTheStoredAdmissionThatSeat() {
        let stored = [StoredAdmission(payload: "U1lOVEg=", symbology: "qr")]
        let again = [StoredAdmission(payload: "U1lOVEg=", symbology: "qr", row: "F", seat: "12")]

        XCTAssertEqual(again, mergedAdmissions(stored, again))
        XCTAssertEqual(again, mergedAdmissions(again, stored))
    }

    func testAnAdmissionsSeatRoundTripsAndOneWithNoneIsWrittenAsBefore() throws {
        let seated = StoredAdmission(payload: "U1lOVEg=", symbology: "qr", section: "B", row: "5", seat: "12")
        let standing = StoredAdmission(payload: "U1lOVEg=", symbology: "qr")

        XCTAssertEqual(seated, try JSONDecoder().decode(StoredAdmission.self, from: JSONEncoder().encode(seated)))
        XCTAssertEqual(TicketSeat(section: "B", row: "5", seat: "12"), seated.seatOrNil)
        let json = String(decoding: try JSONEncoder().encode(standing), as: UTF8.self)
        XCTAssertFalse(json.contains("\"row\""))
        XCTAssertFalse(json.contains("\"seat\""))
    }

    /// Field for field with Android's `a seat field of the wrong type costs only itself`.
    func testASeatFieldOfTheWrongTypeCostsOnlyItself() throws {
        let json = #"{"payload":"U1lOVEg=","symbology":"qr","section":7,"row":"5","seat":"12"}"#
        let loaded = try JSONDecoder().decode(StoredAdmission.self, from: Data(json.utf8))

        XCTAssertEqual(TicketSeat(section: nil, row: "5", seat: "12"), loaded.seatOrNil)
    }

    func testHalfASeatIsNoSeat() {
        XCTAssertNil(StoredAdmission(payload: "U1lOVEg=", symbology: "qr", row: "5").seatOrNil)
        XCTAssertNil(StoredAdmission(payload: "U1lOVEg=", symbology: "qr", section: "B", seat: "12").seatOrNil)
        XCTAssertEqual("Section B · Row 5 · Seat 12", TicketSeat(section: "B", row: "5", seat: "12").label)
        XCTAssertEqual("Row F · Seat 12", TicketSeat(section: nil, row: "F", seat: "12").label)
    }

    func testAnAdmissionsOriginalRoundTrips() throws {
        let kept = StoredAdmission(payload: "U1lOVEg=", symbology: "maxicode", page: 1, original: "kept.pdf")

        XCTAssertEqual(kept, try JSONDecoder().decode(StoredAdmission.self, from: JSONEncoder().encode(kept)))
    }

    func testTwoRecordsOfOneNightMergeAndTheOlderIdWins() async {
        let s = store()
        let older = await s.createLocalGig(date: "25-06-2026", artist: "The Warning", venue: "Vaterland")
        await s.saveMedia(setlistId: older, media: [photo("content://photo1")])
        await s.saveMedia(setlistId: "63de6d5b", media: [photo("content://photo2")])
        let newer = await s.load().gigForSetlist("63de6d5b")!.id

        let survivor = await s.mergeGigs(older, newer)
        XCTAssertEqual(older, survivor)
        let after = await s.load()
        XCTAssertEqual(1, after.gigs.count)
        XCTAssertEqual("63de6d5b", after.setlistIdFor(older))
        XCTAssertEqual(["content://photo1", "content://photo2"], after.media()["63de6d5b"]?.map(\.ref))
    }

    // MARK: - The ticket's Admissions (#412, #441)

    private func admission(_ text: String, _ symbology: String = "qr", page: Int = 0) -> StoredAdmission {
        StoredAdmission(payload: Data(text.utf8).base64EncodedString(), symbology: symbology, page: page)
    }

    /// The Admissions go on the claim the night already has, and take nothing off it.
    /// This is `attachAdmissions`'s whole contract, and it is Android's `copy()`
    /// semantics written out by hand — iOS has no `copy`, so the carrying is explicit
    /// and therefore assertable.
    func testTheTicketsAdmissionsJoinTheClaimWithoutDisturbingIt() async {
        let store = TimelineStore(file: tempFile(contents: "{}"))
        let id = await store.createLocalGig(date: "14-09-2099", artist: "Big Thief", venue: "")
        await store.saveAttendance(
            setlistId: id,
            attendance: StoredAttendance(provenance: "checked_in", checkedInAt: 42,
                                         venueLat: 59.9, venueLon: 10.7))

        let settled = await store.attachAdmissions(setlistId: id, admissions: [admission("TKT-9F31")])

        XCTAssertEqual("checked_in", settled.provenance)
        XCTAssertEqual(42, settled.checkedInAt)
        XCTAssertEqual(59.9, settled.venueLat)
        XCTAssertEqual([admission("TKT-9F31")], settled.admissions)
        let onDisk = await store.load().gigAttendance[id]
        XCTAssertEqual(settled, onDisk)
    }

    /// The check-in offer's geocode (the #441 review): coordinates written after an
    /// await go onto the record as it is *then*, so a ticket attached while the geocoder
    /// ran is kept. Before, the record read before the await was saved back whole.
    func testAnUpdateChangesOnlyItsOwnFieldsOnTheRecordAsItIsNow() async {
        let store = TimelineStore(file: tempFile(contents: "{}"))
        // 2099: a ticket for a past night lands attended, so the night must stay in the future.
        let id = await store.createLocalGig(date: "14-09-2099", artist: "Big Thief", venue: "")
        await store.saveAttendance(setlistId: id, attendance: StoredAttendance(provenance: "planned"))
        // Attached while the geocoder was out.
        await store.attachAdmissions(setlistId: id, admissions: [admission("TKT-9F31")])

        let settled = await store.updateAttendance(setlistId: id) {
            $0.venueLat = 59.9
            $0.venueLon = 10.7
        }

        XCTAssertEqual([admission("TKT-9F31")], settled.admissions)
        XCTAssertEqual("planned", settled.provenance)
        XCTAssertEqual(59.9, settled.venueLat)
        let onDisk = await store.load().gigAttendance[id]
        XCTAssertEqual(settled, onDisk)
    }

    /// Where there is no record yet, the default one is edited — Android's
    /// `updateAttendance` falls back the same way.
    func testAnUpdateOfANightWithNoClaimStartsFromTheDefault() async {
        let store = TimelineStore(file: tempFile(contents: "{}"))
        let id = await store.createLocalGig(date: "14-09-2099", artist: "Big Thief", venue: "")

        let settled = await store.updateAttendance(setlistId: id) { $0.venueLat = 1 }

        XCTAssertEqual(StoredAttendance(provenance: "planned", venueLat: 1), settled)
    }

    /// A festival act whose set has finished is upgraded from planned; the ticket
    /// attached to it goes with it (the #441 review).
    func testAClaimRaisedToAttendedKeepsItsAdmissionsAndCoordinates() {
        let planned = StoredAttendance(venueLat: 59.9, venueLon: 10.7, admissions: [admission("TKT-9F31")])

        let attended = planned.withProvenance("attended")

        XCTAssertEqual(StoredAttendance(provenance: "attended", venueLat: 59.9, venueLon: 10.7,
                                        admissions: [admission("TKT-9F31")]), attended)
    }

    /// A gig with no claim yet still takes the Admissions: the parse may have yielded
    /// nothing but a barcode, and there is then no artist, venue or date worth writing.
    func testAdmissionsCanBeAttachedToANightWithNoClaimOnItYet() async {
        let store = TimelineStore(file: tempFile(contents: "{}"))
        let id = await store.createLocalGig(date: "14-09-2099", artist: "Big Thief", venue: "")
        let binary = StoredAdmission(payload: Data([0x00, 0xFF, 0xFE]).base64EncodedString(), symbology: "qr")

        let settled = await store.attachAdmissions(setlistId: id, admissions: [binary])

        XCTAssertEqual("planned", settled.provenance)
        XCTAssertEqual(Data([0x00, 0xFF, 0xFE]), settled.admissions.first?.payloadBytes)
    }

    /// A second ticket for the night adds its Admissions (story 18); the same ticket
    /// shared twice adds nothing (story 19). Before #441 the second QR replaced the first.
    func testASecondTicketAddsItsAdmissionsAndTheSameOneTwiceAddsNothing() async {
        let store = TimelineStore(file: tempFile(contents: "{}"))
        let id = await store.createLocalGig(date: "14-09-2099", artist: "Big Thief", venue: "")

        await store.attachAdmissions(setlistId: id, admissions: [admission("first")])
        await store.attachAdmissions(setlistId: id, admissions: [admission("second", "code128", page: 1)])
        await store.attachAdmissions(setlistId: id, admissions: [admission("first"),
                                                                 admission("second", "code128", page: 1)])

        let onDisk = await store.load().gigAttendance[id]?.admissions
        XCTAssertEqual([admission("first"), admission("second", "code128", page: 1)], onDisk)
    }

    /// **The shared file** (`fixtures/timeline/admissions/`, #441): the format both twins
    /// read and write, loaded, saved and loaded again, and the written shape checked key
    /// for key — which is what stops a key only one side knows from vanishing on the
    /// other's save. Android's `AdmissionStoreTest` asserts the same four things.
    func testTheSharedTimelineFileLosesNoAdmissionOnASaveFromHere() async throws {
        let fixture = URL(fileURLWithPath: #filePath)   // …/ios/StationToStationTests/TimelineStoreTests.swift
            .deletingLastPathComponent()                // …/ios/StationToStationTests
            .deletingLastPathComponent()                // …/ios
            .deletingLastPathComponent()                // repo root
            .appendingPathComponent("fixtures/timeline/admissions/timelines.json")
        let file = tempFile(contents: try String(contentsOf: fixture, encoding: .utf8))
        let store = TimelineStore(file: file)
        let current = [
            StoredAdmission(payload: "U1lOVEhFVElDLVRJTUVMSU5FLVFSLTE=", symbology: "qr", page: 0, corroborated: false),
            StoredAdmission(payload: "MDAwMDAwMDAwMDAwMDAwMDAwMDAwMDIx", symbology: "code128", page: 1, corroborated: true),
        ]
        let legacy = [StoredAdmission(payload: "U1lOVEhFVElDLUxFR0FDWS1RUg==", symbology: "qr",
                                      page: 0, corroborated: false)]

        let loaded = await store.load()
        XCTAssertEqual(current, loaded.gigAttendance["g-admissions"]?.admissions)
        XCTAssertEqual(legacy, loaded.gigAttendance["g-legacy"]?.admissions)
        XCTAssertEqual("checked_in", loaded.gigAttendance["g-legacy"]?.provenance)
        XCTAssertEqual(1782410400000, loaded.gigAttendance["g-legacy"]?.checkedInAt)

        await store.save(shows: ["dizzi90": [show("a")]])
        let reloaded = await store.load()
        XCTAssertEqual(current, reloaded.gigAttendance["g-admissions"]?.admissions)
        XCTAssertEqual(legacy, reloaded.gigAttendance["g-legacy"]?.admissions)

        let json = try JSONSerialization.jsonObject(with: Data(contentsOf: file)) as? [String: Any]
        let attendance = try XCTUnwrap(json?["gigAttendance"] as? [String: [String: Any]])
        XCTAssertEqual(["g-admissions", "g-legacy"], attendance.keys.sorted())
        for (gig, claim) in attendance {
            XCTAssertNil(claim["ticketQr"], "\(gig) still writes ticketQr")
            let written = try XCTUnwrap(claim["admissions"] as? [[String: Any]])
            for entry in written {
                XCTAssertEqual(["corroborated", "page", "payload", "symbology"], entry.keys.sorted())
            }
        }
        XCTAssertNil(json?["gigTicketQr"], "a top-level key of our own is the thing not to do")
    }

    /// Migration as behaviour: an old `ticketQr` reads as exactly one uncorroborated QR
    /// Admission on page 0; one that is not base64 was never drawable and reads as none.
    func testAnOldTicketQrReadsAsExactlyOneQrAdmission() async {
        let file = tempFile(contents: """
        {"shows":{},"gigs":{"g1":{"id":"g1","date":"14-09-2026","artist":"Big Thief",\
        "venue":"Sentrum Scene","setlistId":null,"createdAt":1},\
        "g2":{"id":"g2","date":"15-09-2026","artist":"Big Thief","venue":"","setlistId":null,"createdAt":2}},\
        "gigAttendance":{"g1":{"provenance":"planned","ticketQr":"VEtULTlGMzE="},\
        "g2":{"provenance":"attended","ticketQr":"not base64 at all!"}}}
        """)
        let loaded = await TimelineStore(file: file).load()

        XCTAssertEqual([StoredAdmission(payload: "VEtULTlGMzE=", symbology: "qr", page: 0, corroborated: false)],
                       loaded.gigAttendance["g1"]?.admissions)
        XCTAssertEqual(Data("TKT-9F31".utf8), loaded.gigAttendance["g1"]?.admissions.first?.payloadBytes)
        XCTAssertEqual("attended", loaded.gigAttendance["g2"]?.provenance)
        XCTAssertEqual([], loaded.gigAttendance["g2"]?.admissions)
    }

    /// An Admission missing fields costs those fields, not the night or the list.
    func testAnAdmissionMissingFieldsKeepsWhatItHas() throws {
        let claim = try JSONDecoder().decode(StoredAttendance.self, from: Data("""
        {"admissions":[{"payload":"VEtULTlGMzE="},{"symbology":7}]}
        """.utf8))

        XCTAssertEqual([StoredAdmission(payload: "VEtULTlGMzE=", symbology: ""),
                        StoredAdmission(payload: "", symbology: "")], claim.admissions)
    }

    /// One element that is not an Admission at all costs that element, not the list
    /// (the #441 review): before, `try?` over the whole array dropped every Admission.
    func testAMalformedAdmissionCostsOnlyItself() throws {
        let claim = try JSONDecoder().decode(StoredAttendance.self, from: Data("""
        {"provenance":"checked_in","admissions":[{"payload":"VEtULTlGMzE="},"not an object",null,7,\
        {"payload":"U1lOVEg=","symbology":"qr","page":"two","corroborated":"yes"}]}
        """.utf8))

        XCTAssertEqual("checked_in", claim.provenance)
        XCTAssertEqual([StoredAdmission(payload: "VEtULTlGMzE=", symbology: ""),
                        StoredAdmission(payload: "U1lOVEg=", symbology: "qr")], claim.admissions)
    }

    /// A list that is not a list reads as none, and the claim survives it.
    func testAnAdmissionsValueThatIsNotAListReadsAsNone() throws {
        let claim = try JSONDecoder().decode(StoredAttendance.self, from: Data("""
        {"provenance":"attended","admissions":"oops"}
        """.utf8))

        XCTAssertEqual(StoredAttendance(provenance: "attended"), claim)
    }

    /// A stored payload that is not base64 is treated as no payload: there is nothing
    /// to hold up at a door, and a half-decoded barcode is worse than none.
    func testAPayloadThatIsNotBase64ReadsAsNoBytesAtAll() {
        XCTAssertNil(StoredAdmission(payload: "not base64 at all!", symbology: "qr").payloadBytes)
        XCTAssertTrue(StoredAttendance().admissions.isEmpty)
    }

    // MARK: - Deleting a night this app minted (#172)

    /// A **Gig** an **Act** became, taken back off — the mistap path. Two refusals, and
    /// both are the point: a night that has taken a setlist.fm id is not ours to delete,
    /// and a night with **Media** on it is not a mistap.
    func testANightThisAppMintedGoesEntirelyIncludingWhatWasKeyedByIt() async {
        let store = TimelineStore(file: tempFile(contents: "{}"))
        let id = await store.createLocalGig(date: "06-08-2026", artist: "Velvet Ditch", venue: "")
        await store.saveAttendance(setlistId: id, attendance: StoredAttendance(provenance: "checked_in"))
        await store.saveLog(setlistId: id, log: StoredLog(songs: ["Low Tide"]))

        let gone = await store.deleteGig(id)
        XCTAssertTrue(gone)
        let after = await store.load()
        XCTAssertNil(after.gigs[id])
        XCTAssertNil(after.gigPlanned[id])
        XCTAssertNil(after.gigAttendance[id])
        XCTAssertNil(after.gigLogs[id])
    }

    func testANightWithPhotographsOnItIsKeptBecauseThatIsNotAMistap() async {
        let store = TimelineStore(file: tempFile(contents: "{}"))
        let id = await store.createLocalGig(date: "06-08-2026", artist: "Velvet Ditch", venue: "")
        await store.saveMedia(setlistId: id, media: [
            StoredMedia(id: "m1", kind: StoredMedia.Kind.photo, ref: "file:///p.jpg"),
        ])

        let gone = await store.deleteGig(id)
        XCTAssertFalse(gone)
        let after = await store.load()
        XCTAssertNotNil(after.gigs[id])
        XCTAssertEqual(["m1"], after.gigMedia[id]?.map(\.id))
    }

    /// The vendor's record outlives our copy of it: a night that has adopted a
    /// setlist.fm id is no longer a local night to throw away.
    func testANightThatHasTakenASetlistFmIdIsNotOursToDelete() async {
        let store = TimelineStore(file: tempFile(contents: "{}"))
        let id = await store.createLocalGig(date: "06-08-2026", artist: "Velvet Ditch", venue: "")
        _ = await store.adoptSetlistId(gigId: id, setlistId: "fm-1")

        let gone = await store.deleteGig(id)
        XCTAssertFalse(gone)
        let after = await store.load()
        XCTAssertNotNil(after.gigs[id])
    }

    func testTheDeliberateDeleteAlsoTakesTheNightOffMyCachedAttendedList() async {
        let store = TimelineStore(file: tempFile(contents: "{}"))
        let id = await store.createLocalGig(date: "06-08-2026", artist: "Velvet Ditch", venue: "")
        _ = await store.adoptSetlistId(gigId: id, setlistId: "fm-1")
        await store.mergeContactNights("dizzi90", [FmSetlist(id: "fm-1"), FmSetlist(id: "other")])

        let gone = await store.deleteGig("fm-1", anyId: true, attendedLane: "dizzi90")
        XCTAssertTrue(gone)
        let after = await store.load()
        XCTAssertEqual(["other"], (after.shows["dizzi90"] ?? []).map(\.id))
    }

    /// Twin of Android's reload regression: Undo changes answers, never keepsakes.
    func testUndoAnswersSurviveReloadAndPreserveUnrelatedPairsAndMedia() async throws {
        let file = tempFile()
        let s = store(file)
        await s.saveMedia(setlistId: "my-fm-night", media: [photo("keepsake")])
        await s.joinNight("their-night", key: "my-fm-night")
        await s.joinNight("other-night", key: "other-fm-night")
        await s.unjoinNight("their-night", key: "my-fm-night")
        var held = await store(file).load()
        XCTAssertNil(held.nightJoins["their-night"])
        XCTAssertNotNil(held.nightJoins["other-night"])
        XCTAssertEqual(["keepsake"], held.media()["my-fm-night"]?.map(\.ref))

        await s.dismissMaybe("their-night", key: "my-fm-night")
        await s.dismissMaybe("their-night", key: "other-fm-night")
        await s.undismissMaybe("their-night", key: "my-fm-night")
        held = await store(file).load()
        let other = try XCTUnwrap(held.gigForSetlist("other-fm-night"))
        XCTAssertEqual([other.id], held.nightDismissals["their-night"])
        XCTAssertEqual(["keepsake"], held.media()["my-fm-night"]?.map(\.ref))
    }

    func testATicketPlannedAfterItsNightHasPassedLoadsAsAttended() async {
        let timelines = store()
        let past = await timelines.createLocalGig(date: "22-10-2024", artist: "Øystein Sunde", venue: "Folketeateret")
        let future = await timelines.createLocalGig(date: "22-10-2099", artist: "Øystein Sunde", venue: "Folketeateret")
        for (gigId, date) in [(past, "22-10-2024"), (future, "22-10-2099")] {
            _ = await timelines.savePlanned(localGigSetlist(gigId: gigId, artist: "Øystein Sunde", date: date,
                                                            venue: "Folketeateret", city: ""))
            _ = await timelines.attachAdmissions(setlistId: gigId,
                                                 admissions: [StoredAdmission(payload: "cGF5bG9hZA==", symbology: "qr")])
        }

        let loaded = await timelines.load().attendance()
        XCTAssertEqual(loaded[past]?.provenance, "attended")
        XCTAssertEqual(loaded[past]?.admissions.count, 1)
        XCTAssertEqual(loaded[future]?.provenance, "planned")
    }
}
