package io.github.magnusencoded.stationtostation.screenshot

import io.github.magnusencoded.stationtostation.ui.flyover.GigFlyoverScreen
import org.junit.Test
import org.robolectric.annotation.Config

@Config(sdk = [SCREENSHOT_SDK], qualifiers = LANDSCAPE_DARK_QUALIFIERS)
class LandscapeFlyoverScreenshotsTest : ScreenshotTestHost() {

    @Test
    fun event_flyover_landscape() {
        val vm = seededViewModel(ScreenshotFixtures.populatedEventState)
        setScreenContent(pauseClock = true) {
            GigFlyoverScreen(viewModel = vm, onBack = {})
        }
        captureGolden("event_flyover_landscape", pauseClock = true)
    }
}
