package io.github.magnusencoded.stationtostation.fixture809

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.magnusencoded.stationtostation.data.TimelineStore
import io.github.magnusencoded.stationtostation.UiState
import io.github.magnusencoded.stationtostation.data.DeviceLocation
import io.github.magnusencoded.stationtostation.data.gossip.GossipStore
import io.github.magnusencoded.stationtostation.data.photos.PhotoRepository
import io.github.magnusencoded.stationtostation.data.setlistfm.SetlistFmClient
import io.github.magnusencoded.stationtostation.features.gig.GigController
import io.github.magnusencoded.stationtostation.ui.EventBottomBar
import io.github.magnusencoded.stationtostation.ui.GigLeaf
import io.github.magnusencoded.stationtostation.data.isLocal
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate

/**
 * The fixture variant's only entry. A launch that is not the plain launcher is
 * refused: links, shares and file opens that the ordinary app answers end here.
 */
class Fixture809Activity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.action != Intent.ACTION_MAIN || intent?.data != null) {
            finish()
            return
        }
        val store = TimelineStore(File(filesDir, "fixture809-timelines.json"))
        setContent { MaterialTheme { Surface { Fixture809Screen(store, this) } } }
    }
}

@Composable
private fun Fixture809Screen(store: TimelineStore, context: Context) {
    val scope = rememberCoroutineScope()
    val today = remember { LocalDate.now() }
    var ui by remember { mutableStateOf(UiState()) }
    var rows by remember { mutableStateOf(emptyList<Fixture809Scenario.Row>()) }
    val gig = remember {
        GigController(
            state = { ui },
            update = { change -> ui = change(ui) },
            timelines = store,
            photos = PhotoRepository(context),
            where = DeviceLocation(context),
            setlistFm = SetlistFmClient(keySource = { null }),
            gossip = GossipStore(context),
            scope = scope,
            setGigMedia = { _, _ -> },
            syncGossip = {},
            gossipAbout = {},
        )
    }
    val reload: () -> Unit = {
        scope.launch {
            val cache = store.load()
            ui = ui.copy(plannedGigs = cache.planned(), attendanceByGig = cache.attendance())
            rows = Fixture809Scenario.rows(store)
        }
    }
    LaunchedEffect(Unit) { reload() }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Fixture 809 — synthetic data only")
        Button(onClick = { scope.launch { Fixture809Scenario.seed(store, today); reload() } }) { Text("Seed plans (nights ahead)") }
        Button(onClick = { scope.launch { Fixture809Scenario.age(store, today); reload() } }) { Text("Age ticket plans (stored dates only)") }
        Button(onClick = reload) { Text("Reload from storage") }
        for (row in rows) {
            val setlist = row.setlist
            Text("${setlist.id} · night ${setlist.eventDate} · ${row.attendance.provenance}")
            Text("future=${row.inFuture} media=${row.showsMedia} admissions=${row.attendance.admissions.size} checkedInAt=${row.attendance.checkedInAt}")
            val localGig = setlist.isLocal()
            val checkedIn = row.attendance.checkedInAt != null
            EventBottomBar(
                setlist = setlist,
                canLog = checkedIn || localGig,
                planned = row.planned,
                checkedIn = checkedIn,
                convertible = false,
                localGig = localGig,
                leaf = GigLeaf.PLAN,
                made = emptyList(),
                calendarEventUri = null,
                showTicket = false,
                admissions = row.attendance.admissions,
                presenceRow = {},
                onPublish = {},
                onMakePlaylist = {},
                onAdopt = {},
                onDeleteNight = {},
                onCheckIn = {},
                onWasThere = { gig.recordWasThere(setlist.id, setlist.localDate()); reload() },
                onNotGoing = {},
                onAddToCalendar = {},
                onInvite = {},
                onForgetPlaylist = {},
            )
        }
    }
}
