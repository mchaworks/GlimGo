package glim.toursport.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private val times = listOf(0 to "Semua", 1 to "7 hari", 2 to "30 hari")
private val kinds = listOf(-1 to "Semua", -2 to "Olahraga", -3 to "Motor", -4 to "Mobil") + Sport.entries.drop(1).map { it.ordinal to it.label }
private val sources = listOf(0 to "Semua", 1 to "GlimGo", 2 to "Mi Fit", 3 to "Lain")

/** Judul Riwayat; saringan dibuka di panel bawah supaya daftar tidak bergeser. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun HistoryHeader(time: Int, kind: Int, from: Int, count: Int, set: (Int, Int, Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val active = listOfNotNull(times.find { it.first == time && time != 0 }?.second,
        kinds.find { it.first == kind && kind != -1 }?.second, sources.find { it.first == from && from != 0 }?.second)
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Daftar", style = MaterialTheme.typography.titleLargeEmphasized)
            Text(if (active.isEmpty()) "Semua aktivitas" else active.joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FilledTonalButton(onClick = { open = true }) {
            Icon(Icons.Rounded.Tune, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
            Text(if (active.isEmpty()) "Saring" else "Saring (${active.size})")
        }
    }
    if (open) ModalBottomSheet(onDismissRequest = { open = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Group("Waktu", times, time) { set(it, kind, from) }
            Group("Jenis", kinds, kind) { set(time, it, from) }
            Group("Sumber", sources, from) { set(time, kind, it) }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { set(0, -1, 0) }, enabled = active.isNotEmpty()) { Text("Reset") }
                Button(onClick = { open = false }, modifier = Modifier.weight(1f)) { Text("Tampilkan $count aktivitas") }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Group(title: String, options: List<Pair<Int, String>>, selected: Int, pick: (Int) -> Unit) = Column {
    Text(title, style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (id, label) -> FilterChip(selected = id == selected, onClick = { pick(id) }, label = { Text(label) }) }
    }
}
