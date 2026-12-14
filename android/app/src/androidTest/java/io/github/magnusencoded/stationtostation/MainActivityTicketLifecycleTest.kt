package io.github.magnusencoded.stationtostation

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.SystemClock
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.magnusencoded.stationtostation.data.StoredAttendance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Asserts [AppViewModel]'s real prompt queue around [ActivityScenario.recreate] rather than
 * driving Compose dialog UI: fresh CI app data starts on `SplashScreen` while
 * `TicketConfirmDialog` mounts on `StationTimelineScreen`, and this module carries no
 * Compose UI test or Espresso dependencies.
 */
@RunWith(AndroidJUnit4::class)
class MainActivityTicketLifecycleTest {

    @Test
    fun savedSharedTicketPromptStaysAbsentAcrossRecreateAndNewIntentOpensAnother() {
        val targetContext = InstrumentationRegistry.getInstrumentation().targetContext
        val ticketDir = File(File(targetContext.cacheDir, "synthetic_tickets"), UUID.randomUUID().toString())
        try {
            ticketDir.mkdirs()
            val firstPdf = writeSyntheticTicketPdf(
                ticketDir,
                listOf("ARTIST: Synthetic Band Alpha", "VENUE: Synthetic Hall Alpha"),
            )
            val secondPdf = writeSyntheticTicketPdf(
                ticketDir,
                listOf("ARTIST: Synthetic Band Beta", "VENUE: Synthetic Hall Beta"),
            )
            val firstUri = ticketContentUri(targetContext, firstPdf)
            val secondUri = ticketContentUri(targetContext, secondPdf)

            ActivityScenario.launch<MainActivity>(sendPdfIntent(targetContext, firstUri)).use { scenario ->
                val startMs = SystemClock.elapsedRealtime()
                val firstPromptId = awaitPendingTicketId(scenario, timeoutMs = 20_000L)
                val extractMs = SystemClock.elapsedRealtime() - startMs

                scenario.onActivity { activity ->
                    viewModelOf(activity).tickets.confirmPendingTicket(
                        firstPromptId,
                        "Synthetic Band Alpha",
                        "Synthetic Hall Alpha",
                        "14-09-2099",
                    )
                }
                val confirmedState = awaitSavedTicketConfirmation(
                    scenario,
                    artist = "Synthetic Band Alpha",
                    venue = "Synthetic Hall Alpha",
                    eventDate = "14-09-2099",
                    timeoutMs = 10_000L,
                )
                assertTrue(
                    "confirmed prompt should clear pendingTickets",
                    confirmedState.pendingTickets.isEmpty(),
                )
                assertNull(
                    "confirmed prompt should clear pendingTicket",
                    confirmedState.pendingTicket,
                )
                val savedGig = confirmedState.plannedGigs.single {
                    it.artist?.name == "Synthetic Band Alpha" &&
                        it.venue?.name == "Synthetic Hall Alpha" &&
                        it.eventDate == "14-09-2099"
                }
                assertEquals("Synthetic Band Alpha", savedGig.artist?.name)
                assertEquals("Synthetic Hall Alpha", savedGig.venue?.name)
                assertEquals("14-09-2099", savedGig.eventDate)
                assertEquals(
                    StoredAttendance.Provenance.PLANNED,
                    confirmedState.attendanceByGig[savedGig.id]?.provenance,
                )

                scenario.recreate()

                val settleMs = extractMs.coerceIn(2_000L, 5_000L)
                SystemClock.sleep(settleMs)
                assertTrue(
                    "recreating MainActivity must not replay the handled ACTION_SEND intent",
                    pendingTicketsOf(scenario).isEmpty(),
                )
                assertNull(
                    "recreating MainActivity must keep pendingTicket null",
                    pendingTicketOf(scenario),
                )

                scenario.onActivity { activity ->
                    activity.startActivity(sendPdfIntent(targetContext, secondUri))
                }
                val secondPromptId = awaitPendingTicketId(scenario, timeoutMs = 20_000L)
                assertNotEquals(
                    "a genuinely new ACTION_SEND delivered via onNewIntent must open a new prompt",
                    firstPromptId,
                    secondPromptId,
                )
                assertEquals(1, pendingTicketsOf(scenario).size)

                scenario.onActivity { activity ->
                    viewModelOf(activity).tickets.dismissPendingTicket(secondPromptId)
                }
            }
        } finally {
            ticketDir.deleteRecursively()
        }
    }

    private fun viewModelOf(activity: MainActivity): AppViewModel =
        ViewModelProvider(activity)[AppViewModel::class.java]

    private fun stateOf(scenario: ActivityScenario<MainActivity>): UiState {
        lateinit var state: UiState
        scenario.onActivity { activity ->
            state = viewModelOf(activity).state.value
        }
        return state
    }

    private fun pendingTicketsOf(scenario: ActivityScenario<MainActivity>): List<PendingTicket> =
        stateOf(scenario).pendingTickets

    private fun pendingTicketOf(scenario: ActivityScenario<MainActivity>): PendingTicket? =
        stateOf(scenario).pendingTicket

    private fun awaitSavedTicketConfirmation(
        scenario: ActivityScenario<MainActivity>,
        artist: String,
        venue: String,
        eventDate: String,
        timeoutMs: Long,
    ): UiState {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        var lastState: UiState? = null
        while (SystemClock.elapsedRealtime() < deadline) {
            val state = stateOf(scenario)
            lastState = state
            val saved = state.plannedGigs.any {
                it.artist?.name == artist && it.venue?.name == venue && it.eventDate == eventDate
            }
            if (saved && state.pendingTickets.isEmpty()) return state
            SystemClock.sleep(100L)
        }
        throw AssertionError(
            "Timed out after ${timeoutMs}ms waiting for confirmed ticket to save planned Gig " +
                "(pendingTickets=${lastState?.pendingTickets?.size}, " +
                "plannedGigs=${lastState?.plannedGigs?.size}, error=${lastState?.error})",
        )
    }

    private fun awaitPendingTicketId(
        scenario: ActivityScenario<MainActivity>,
        timeoutMs: Long,
    ): String {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (SystemClock.elapsedRealtime() < deadline) {
            val pending = pendingTicketsOf(scenario)
            if (pending.isNotEmpty()) return pending.single().id
            SystemClock.sleep(100L)
        }
        throw AssertionError("Timed out after ${timeoutMs}ms waiting for shared-ticket confirmation prompt")
    }

    private fun ticketContentUri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    private fun sendPdfIntent(context: Context, uri: Uri): Intent =
        Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_SEND
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("synthetic-ticket", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

    // One-page PDF with large text and no date so OCR reads it reliably and routing
    // always asks for confirmation without triggering a setlist.fm network lookup.
    private fun writeSyntheticTicketPdf(dir: File, lines: List<String>): File {
        val file = File(dir, "synthetic-ticket-${UUID.randomUUID()}.pdf")
        val doc = PdfDocument()
        try {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(600, 400, 1).create())
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 28f
            }
            page.canvas.drawColor(Color.WHITE)
            lines.forEachIndexed { index, line ->
                page.canvas.drawText(line, 48f, 120f + index * 60f, paint)
            }
            doc.finishPage(page)
            FileOutputStream(file).use(doc::writeTo)
        } finally {
            doc.close()
        }
        return file
    }
}
