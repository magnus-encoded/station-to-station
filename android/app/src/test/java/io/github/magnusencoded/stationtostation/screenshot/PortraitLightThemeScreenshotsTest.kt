package io.github.magnusencoded.stationtostation.screenshot

import io.github.magnusencoded.stationtostation.UiState
import io.github.magnusencoded.stationtostation.ui.FriendsScreen
import io.github.magnusencoded.stationtostation.ui.SearchScreen
import io.github.magnusencoded.stationtostation.ui.SetlistsScreen
import org.junit.Test
import org.robolectric.annotation.Config

@Config(sdk = [SCREENSHOT_SDK], qualifiers = PORTRAIT_LIGHT_QUALIFIERS)
class PortraitLightThemeScreenshotsTest : ScreenshotTestHost() {

    @Test
    fun search_populated_light() {
        val vm = seededViewModel(ScreenshotFixtures.searchPopulatedState)
        setScreenContent {
            SearchScreen(
                viewModel = vm,
                onOpenSetlists = {},
                onOpenSettings = {},
                onOpenFriends = {},
            )
        }
        captureGolden("search_populated_light")
    }

    @Test
    fun friends_populated_light() {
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
        captureGolden("friends_populated_light")
    }

    @Test
    fun setlists_populated_light() {
        val vm = seededViewModel(ScreenshotFixtures.setlistsPopulatedState)
        setScreenContent {
            SetlistsScreen(viewModel = vm, onSetlistPicked = {}, onBack = {})
        }
        captureGolden("setlists_populated_light")
    }
}
