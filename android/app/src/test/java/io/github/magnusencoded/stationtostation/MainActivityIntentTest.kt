package io.github.magnusencoded.stationtostation

import android.content.Intent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MainActivityIntentTest {

    @Test
    fun `fresh launch intent is processed`() {
        assertTrue(shouldHandleLaunchIntent(hasSavedState = false, intentFlags = 0))
    }

    @Test
    fun `launch intent is not re-processed after activity recreation`() {
        assertFalse(shouldHandleLaunchIntent(hasSavedState = true, intentFlags = 0))
    }

    @Test
    fun `launch intent is not re-processed when relaunched from recents`() {
        assertFalse(
            shouldHandleLaunchIntent(
                hasSavedState = false,
                intentFlags = Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY,
            )
        )
    }

    @Test
    fun `launch intent is not re-processed when recreated from recents`() {
        assertFalse(
            shouldHandleLaunchIntent(
                hasSavedState = true,
                intentFlags = Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY,
            )
        )
    }
}
