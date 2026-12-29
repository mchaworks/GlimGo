package id.touring.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// dihitung sekali; item LazyColumn yang digulir ulang tidak menghitung lagi
private val cache = HashMap<Int, Pair<List<Trip>, Stats>>()

@Composable fun Dashboard(trips: List<Trip>) {
    var days by rememberSaveable { mutableIntStateOf(7) }
    val s by produceState(cache[days]?.takeIf { it.first === trips }?.second, trips, days) {
        value = cache[days]?.takeIf { it.first === trips }?.second
            ?: withContext(Dispatchers.Default) { stats(trips, System.currentTimeMillis(), days) }.also { cache[days] = trips to it }
    }
    fun time(ms: Long?) = ms?.let { "${mmss(it)} /km" } ?: "--"
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(7 to "7 hari", 30 to "30 hari", 0 to "Semua").forEach { (d, n) -> FilterChip(days == d, { days = d }, { Text(n) }, shape = ControlShape) }
        }
        val s = s
        if (s == null) { Text("Menghitung..."); return@Column }
        Section("Keseluruhan", "${s.count} aktivitas · %.1f km · ${clock(s.sec)}".format(s.km))
        Section("Lari", "${s.runs} lari · %.1f km".format(s.runKm),
            "Pace rata-rata ${time(s.runPaceMs.takeIf { it > 0 })}" + if (s.runFallback > 0) " (${s.runFallback} memakai durasi)" else "",
            "Rolling 1 km terbaik ${time(s.rolling)}", "KM tercepat ${time(s.fastest)}")
        Section("Touring", "${s.tours} trip · %.1f km".format(s.tourKm),
            "Rata-rata ${s.tourKmh} km/jam · maksimum ${s.tourTop?.let { "$it km/jam" } ?: "--"}")
    }
}

@Composable private fun Section(title: String, vararg lines: String) =
    Surface(Modifier.fillMaxWidth(), shape = PanelShape, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            lines.forEach { Text(it) }
        }
    }
