package io.github.magnusencoded.stationtostation.screenshot

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.magnusencoded.stationtostation.AppTheme
import io.github.magnusencoded.stationtostation.AppViewModel
import io.github.magnusencoded.stationtostation.UiState
import io.github.magnusencoded.stationtostation.ui.LocalClock
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import java.util.TimeZone

typealias ScreenshotComposeRule =
    AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>

const val PORTRAIT_DARK_QUALIFIERS = "en-rUS-w411dp-h915dp-port-night-xhdpi"
const val PORTRAIT_LIGHT_QUALIFIERS = "en-rUS-w411dp-h915dp-port-notnight-xhdpi"
const val LANDSCAPE_DARK_QUALIFIERS = "en-rUS-w915dp-h411dp-land-night-xhdpi"
const val SCREENSHOT_SDK = 35

val FIXED_INSTANT: Instant = Instant.parse("2026-06-15T18:00:00Z")
val FIXED_CLOCK: Clock = Clock.fixed(FIXED_INSTANT, ZoneOffset.UTC)
val FIXED_DATE_TIME: LocalDateTime = LocalDateTime.ofInstant(FIXED_INSTANT, ZoneOffset.UTC)

private const val GOLDEN_DIR = "src/test/snapshots/images"

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class ScreenshotTestHost {

    @get:Rule
    val composeRule: ScreenshotComposeRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var previousLocale: Locale
    private lateinit var previousTimeZone: TimeZone

    @Before
    fun pinEnvironment() {
        previousLocale = Locale.getDefault()
        previousTimeZone = TimeZone.getDefault()
        Locale.setDefault(Locale.US)
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        clearProgrammeCaches()
    }

    @After
    fun restoreEnvironment() {
        clearProgrammeCaches()
        Locale.setDefault(previousLocale)
        TimeZone.setDefault(previousTimeZone)
    }

    protected fun application(): Application = ApplicationProvider.getApplicationContext()

    protected fun seededViewModel(state: UiState): AppViewModel =
        AppViewModel(application(), state)

    protected fun setScreenContent(
        pauseClock: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        if (pauseClock) composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalClock provides FIXED_CLOCK,
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1f),
            ) {
                AppTheme(content = content)
            }
        }
        if (pauseClock) {
            composeRule.mainClock.advanceTimeBy(500)
        } else {
            composeRule.waitForIdle()
        }
    }

    protected fun captureGolden(name: String, pauseClock: Boolean = false) {
        if (pauseClock) {
            composeRule.mainClock.advanceTimeByFrame()
        } else {
            composeRule.waitForIdle()
        }
        composeRule.onRoot().captureRoboImage(
            filePath = "$GOLDEN_DIR/$name.png",
            roborazziOptions = RoborazziOptions(
                compareOptions = RoborazziOptions.CompareOptions(
                    changeThreshold = 0.005f,
                ),
            ),
        )
    }

    protected fun captureDialogGolden(name: String, pauseClock: Boolean = false) {
        if (pauseClock) {
            composeRule.mainClock.advanceTimeByFrame()
        } else {
            composeRule.waitForIdle()
        }
        composeRule.onAllNodes(isDialog()).onFirst().captureRoboImage(
            filePath = "$GOLDEN_DIR/$name.png",
            roborazziOptions = RoborazziOptions(
                compareOptions = RoborazziOptions.CompareOptions(
                    changeThreshold = 0.005f,
                ),
            ),
        )
    }

    protected fun clearProgrammeCaches() {
        val dir = application().filesDir
        File(dir, "programme.json").delete()
        File(dir, "clashfinder-index.json").delete()
    }
}
