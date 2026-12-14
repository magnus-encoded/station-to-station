package io.github.magnusencoded.stationtostation.screenshot

import androidx.compose.ui.test.onAllNodesWithText
import io.github.magnusencoded.stationtostation.UiState
import io.github.magnusencoded.stationtostation.ui.ConfirmScreen
import io.github.magnusencoded.stationtostation.ui.ExchangeScreen
import io.github.magnusencoded.stationtostation.ui.FriendTimelineScreen
import io.github.magnusencoded.stationtostation.ui.FriendsScreen
import io.github.magnusencoded.stationtostation.ui.HandoverScreen
import io.github.magnusencoded.stationtostation.ui.ImportScreen
import io.github.magnusencoded.stationtostation.ui.ProgrammeScreen
import io.github.magnusencoded.stationtostation.ui.SearchScreen
import io.github.magnusencoded.stationtostation.ui.SetlistsScreen
import io.github.magnusencoded.stationtostation.ui.SettingsScreen
import io.github.magnusencoded.stationtostation.ui.SplashScreen
import io.github.magnusencoded.stationtostation.ui.StationEventScreen
import io.github.magnusencoded.stationtostation.ui.StationTimelineScreen
import org.junit.Test
import org.robolectric.annotation.Config

@Config(sdk = [SCREENSHOT_SDK], qualifiers = PORTRAIT_DARK_QUALIFIERS)
class PortraitDarkDestinationScreenshotsTest : ScreenshotTestHost() {

    @Test
    fun splash_default() {
        val vm = seededViewModel(UiState(launched = true, onboarded = false))
        setScreenContent { SplashScreen(viewModel = vm, onProceed = {}) }
        captureGolden("splash_default")
    }

    @Test
    fun timeline_empty() {
        val vm = seededViewModel(UiState(launched = true, onboarded = true))
        setScreenContent {
            StationTimelineScreen(
                viewModel = vm,
                onOpenEvent = {},
                onOpenImport = {},
                onOpenConnect = {},
                onOpenNearby = {},
                onOpenSettings = {},
                onOpenProgramme = {},
            )
        }
        captureGolden("timeline_empty")
    }

    @Test
    fun timeline_populated() {
        val vm = seededViewModel(ScreenshotFixtures.populatedTimelineState)
        setScreenContent {
            StationTimelineScreen(
                viewModel = vm,
                onOpenEvent = {},
                onOpenImport = {},
                onOpenConnect = {},
                onOpenNearby = {},
                onOpenSettings = {},
                onOpenProgramme = {},
            )
        }
        captureGolden("timeline_populated")
    }

    @Test
    fun timeline_timelines_resolution() {
        val vm = seededViewModel(ScreenshotFixtures.populatedTimelineState.copy(zoomedOut = true))
        setScreenContent {
            StationTimelineScreen(
                viewModel = vm,
                onOpenEvent = {},
                onOpenImport = {},
                onOpenConnect = {},
                onOpenNearby = {},
                onOpenSettings = {},
                onOpenProgramme = {},
            )
        }
        captureGolden("timeline_timelines_resolution")
    }

    @Test
    fun timeline_checkin_dialog() {
        val vm = seededViewModel(
            ScreenshotFixtures.populatedTimelineState.copy(
                checkInOffer = ScreenshotFixtures.plannedFutureGig,
            ),
        )
        setScreenContent {
            StationTimelineScreen(
                viewModel = vm,
                onOpenEvent = {},
                onOpenImport = {},
                onOpenConnect = {},
                onOpenNearby = {},
                onOpenSettings = {},
                onOpenProgramme = {},
            )
        }
        captureDialogGolden("timeline_checkin_dialog")
    }

    @Test
    fun exchange_empty() {
        val vm = seededViewModel(UiState(launched = true, onboarded = true, discovering = true))
        setScreenContent {
            ExchangeScreen(
                viewModel = vm,
                onBack = {},
                onConnected = {},
                onViewFriend = {},
                onSetUsername = {},
            )
        }
        captureGolden("exchange_empty")
    }

    @Test
    fun exchange_populated() {
        val vm = seededViewModel(
            ScreenshotFixtures.populatedTimelineState.copy(
                exchangePeers = listOf(ScreenshotFixtures.nearbyPeer),
                discovering = false,
            ),
        )
        setScreenContent {
            ExchangeScreen(
                viewModel = vm,
                onBack = {},
                onConnected = {},
                onViewFriend = {},
                onSetUsername = {},
            )
        }
        captureGolden("exchange_populated")
    }

    @Test
    fun friend_empty() {
        val vm = seededViewModel(
            UiState(
                launched = true,
                onboarded = true,
                viewingFriend = ScreenshotFixtures.contactOnlyMina,
                viewedFriendShows = emptyList(),
            ),
        )
        setScreenContent {
            FriendTimelineScreen(viewModel = vm, onBack = {}, onOpenEvent = {})
        }
        captureGolden("friend_empty")
    }

    @Test
    fun friend_populated() {
        val vm = seededViewModel(
            UiState(
                launched = true,
                onboarded = true,
                viewingFriend = ScreenshotFixtures.contactAstrid,
                viewedFriendShows = listOf(ScreenshotFixtures.recentGig, ScreenshotFixtures.friendOnlyGig),
            ),
        )
        setScreenContent {
            FriendTimelineScreen(viewModel = vm, onBack = {}, onOpenEvent = {})
        }
        captureGolden("friend_populated")
    }

    @Test
    fun import_needs_key() {
        val vm = seededViewModel(UiState(launched = true, onboarded = true, setlistFmReady = false))
        setScreenContent {
            ImportScreen(viewModel = vm, onBack = {}, onDone = {}, onOpenSettings = {})
        }
        captureGolden("import_needs_key")
    }

    @Test
    fun import_quota_error() {
        val vm = seededViewModel(ScreenshotFixtures.importQuotaErrorState)
        setScreenContent {
            ImportScreen(viewModel = vm, onBack = {}, onDone = {}, onOpenSettings = {})
        }
        captureGolden("import_quota_error")
    }

    @Test
    fun event_populated() {
        val vm = seededViewModel(ScreenshotFixtures.populatedEventState)
        setScreenContent {
            StationEventScreen(
                viewModel = vm,
                onBack = {},
                onConvert = {},
                onOpenSettings = {},
            )
        }
        captureGolden("event_populated")
    }

    @Test
    fun event_empty_log() {
        val vm = seededViewModel(ScreenshotFixtures.emptyLogEventState)
        setScreenContent {
            StationEventScreen(
                viewModel = vm,
                onBack = {},
                onConvert = {},
                onOpenSettings = {},
            )
        }
        captureGolden("event_empty_log")
    }

    @Test
    fun search_empty_dark() {
        val vm = seededViewModel(
            UiState(
                launched = true,
                onboarded = true,
                setlistFmReady = false,
                spotifyConnected = false,
                spotifyLoginReady = true,
            ),
        )
        setScreenContent {
            SearchScreen(
                viewModel = vm,
                onOpenSetlists = {},
                onOpenSettings = {},
                onOpenFriends = {},
            )
        }
        captureGolden("search_empty_dark")
    }

    @Test
    fun search_populated_dark() {
        val vm = seededViewModel(ScreenshotFixtures.searchPopulatedState)
        setScreenContent {
            SearchScreen(
                viewModel = vm,
                onOpenSetlists = {},
                onOpenSettings = {},
                onOpenFriends = {},
            )
        }
        captureGolden("search_populated_dark")
    }

    @Test
    fun friends_empty_dark() {
        val vm = seededViewModel(UiState(launched = true, onboarded = true))
        setScreenContent {
            FriendsScreen(
                viewModel = vm,
                onOpenShared = {},
                onOpenSettings = {},
                onBack = {},
            )
        }
        captureGolden("friends_empty_dark")
    }

    @Test
    fun friends_populated_dark() {
        val vm = seededViewModel(
            UiState(
                launched = true,
                onboarded = true,
                mySetlistFmUser = "magnus_test",
                friends = listOf(
                    ScreenshotFixtures.contactAstrid,
                    ScreenshotFixtures.followedJonas,
                    ScreenshotFixtures.contactOnlyMina,
                ),
            ),
        )
        setScreenContent {
            FriendsScreen(
                viewModel = vm,
                onOpenShared = {},
                onOpenSettings = {},
                onBack = {},
            )
        }
        captureGolden("friends_populated_dark")
    }

    @Test
    fun setlists_empty_dark() {
        val vm = seededViewModel(
            UiState(
                launched = true,
                onboarded = true,
                setlistsTitle = "Opeth",
                setlists = emptyList(),
            ),
        )
        setScreenContent {
            SetlistsScreen(viewModel = vm, onSetlistPicked = {}, onBack = {})
        }
        captureGolden("setlists_empty_dark")
    }

    @Test
    fun setlists_populated_dark() {
        val vm = seededViewModel(ScreenshotFixtures.setlistsPopulatedState)
        setScreenContent {
            SetlistsScreen(viewModel = vm, onSetlistPicked = {}, onBack = {})
        }
        captureGolden("setlists_populated_dark")
    }

    @Test
    fun confirm_populated() {
        val vm = seededViewModel(
            UiState(
                launched = true,
                onboarded = true,
                spotifyConnected = true,
                selectedSetlist = ScreenshotFixtures.recentGig,
                playlistName = "2026 Opeth — Oslo",
                matches = ScreenshotFixtures.sampleMatches,
                matching = false,
            ),
        )
        setScreenContent {
            ConfirmScreen(viewModel = vm, onBack = {}, onOpenSettings = {})
        }
        captureGolden("confirm_populated")
    }

    @Test
    fun confirm_logged_out() {
        val vm = seededViewModel(
            UiState(
                launched = true,
                onboarded = true,
                spotifyConnected = false,
                spotifyLoginReady = true,
                selectedSetlist = ScreenshotFixtures.recentGig,
                playlistName = "2026 Opeth — Oslo",
                matches = emptyList(),
                matching = false,
            ),
        )
        setScreenContent {
            ConfirmScreen(viewModel = vm, onBack = {}, onOpenSettings = {})
        }
        captureGolden("confirm_logged_out")
    }

    @Test
    fun settings_unlit() {
        val vm = seededViewModel(UiState(launched = true, onboarded = true))
        setScreenContent {
            SettingsScreen(viewModel = vm, onBack = {}, onOpenHandover = {})
        }
        captureGolden("settings_unlit")
    }

    @Test
    fun settings_lit() {
        val vm = seededViewModel(
            ScreenshotFixtures.populatedTimelineState.copy(
                clashfinderUser = "magnus_cf",
                clashfinderPrivateKey = "synthetic-key",
                clashfinderReady = true,
            ),
        )
        setScreenContent {
            SettingsScreen(viewModel = vm, onBack = {}, onOpenHandover = {})
        }
        captureGolden("settings_lit")
    }

    @Test
    fun settings_service_sheet() {
        val vm = seededViewModel(ScreenshotFixtures.populatedTimelineState)
        setScreenContent {
            SettingsScreen(
                viewModel = vm,
                onBack = {},
                onOpenHandover = {},
                initialOpenServiceId = "setlistfm",
            )
        }
        captureDialogGolden("settings_service_sheet")
    }

    @Test
    fun handover_choose() {
        val vm = seededViewModel(UiState(launched = true, onboarded = true))
        setScreenContent {
            HandoverScreen(viewModel = vm, onDone = {})
        }
        captureGolden("handover_choose")
    }

    @Test
    fun handover_offering() {
        val vm = seededViewModel(ScreenshotFixtures.handoverOfferingState)
        setScreenContent {
            HandoverScreen(viewModel = vm, onDone = {})
        }
        captureGolden("handover_offering")
    }

    @Test
    fun handover_receipt() {
        val vm = seededViewModel(ScreenshotFixtures.handoverReceiptState)
        setScreenContent {
            HandoverScreen(viewModel = vm, onDone = {})
        }
        captureGolden("handover_receipt")
    }

    @Test
    fun programme_picker_empty() {
        val vm = seededViewModel(
            UiState(
                launched = true,
                onboarded = true,
                clashfinderReady = false,
            ),
        )
        setScreenContent {
            ProgrammeScreen(
                viewModel = vm,
                onBack = {},
                onOpenSettings = {},
                now = FIXED_DATE_TIME,
            )
        }
        captureGolden("programme_picker_empty")
    }

    @Test
    fun programme_departures_populated() {
        ScreenshotFixtures.writeProgrammeCache(application())
        val vm = seededViewModel(
            ScreenshotFixtures.populatedTimelineState.copy(
                clashfinderUser = "magnus_cf",
                clashfinderPrivateKey = "synthetic-key",
                clashfinderReady = true,
            ),
        )
        setScreenContent {
            ProgrammeScreen(
                viewModel = vm,
                onBack = {},
                onOpenSettings = {},
                now = FIXED_DATE_TIME,
            )
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Nordic Sound 2026", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        captureGolden("programme_departures_populated")
    }
}
