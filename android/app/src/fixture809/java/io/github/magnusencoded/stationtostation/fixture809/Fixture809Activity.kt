package io.github.magnusencoded.stationtostation.fixture809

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
import io.github.magnusencoded.stationtostation.ui.RecordPastAttendance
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
        setContent { MaterialTheme { Surface { Fixture809Screen(store) } } }
    }
}

@Composable
private fun Fixture809Screen(store: TimelineStore) {
    val scope = rememberCoroutineScope()
    val today = remember { LocalDate.now() }
    var rows by remember { mutableStateOf(emptyList<Fixture809Scenario.Row>()) }
    val reload: () -> Unit = { scope.launch { rows = Fixture809Scenario.rows(store) } }
    LaunchedEffect(Unit) { rows = Fixture809Scenario.rows(store) }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Fixture 809 — synthetic data only")
        Button(onClick = { scope.launch { Fixture809Scenario.seed(store, today); reload() } }) { Text("Seed plans (nights ahead)") }
        Button(onClick = { scope.launch { Fixture809Scenario.age(store, today); reload() } }) { Text("Age ticket plans (stored dates only)") }
        Button(onClick = reload) { Text("Reload from storage") }
        for (row in rows) {
            Text("${row.setlist.id} · night ${row.setlist.eventDate} · ${row.attendance.provenance}")
            Text("future=${row.inFuture} media=${row.showsMedia} admissions=${row.attendance.admissions.size} checkedInAt=${row.attendance.checkedInAt}")
            RecordPastAttendance(planned = row.planned, night = row.night) {
                scope.launch { Fixture809Scenario.recordWasThere(store, row.setlist.id, today); reload() }
            }
        }
    }
}
