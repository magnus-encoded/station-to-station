package io.github.magnusencoded.stationtostation

import android.content.Intent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FreshShareTest {
    @Test fun `a first launch reads the share`() = assertTrue(isFreshShare(false, 0))

    @Test fun `a recreated activity does not re-read it`() = assertFalse(isFreshShare(true, 0))

    @Test fun `a relaunch from recents does not re-read it`() =
        assertFalse(isFreshShare(false, Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY))
}
