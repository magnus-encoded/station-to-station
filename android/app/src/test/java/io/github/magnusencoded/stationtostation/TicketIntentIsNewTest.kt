package io.github.magnusencoded.stationtostation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TicketIntentIsNewTest {

    @Test
    fun `a first launch from the share sheet is a new ticket`() {
        assertTrue(ticketIntentIsNew(restored = false, fromRecents = false))
    }

    @Test
    fun `a rotation does not import the shared ticket again`() {
        assertFalse(ticketIntentIsNew(restored = true, fromRecents = false))
    }

    @Test
    fun `reopening the app from Recents does not import the shared ticket again`() {
        assertFalse(ticketIntentIsNew(restored = false, fromRecents = true))
    }
}
