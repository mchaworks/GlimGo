package id.touring.app

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

val Sport.icon get() = when (this) {
    Sport.Touring -> Icons.Rounded.TwoWheeler
    Sport.Lari -> Icons.Rounded.DirectionsRun
    Sport.Jalan -> Icons.Rounded.DirectionsWalk
    Sport.Hiking -> Icons.Rounded.Hiking
    Sport.Sepeda -> Icons.Rounded.DirectionsBike
    Sport.Trail -> Icons.Rounded.Landscape
}

/** Header ala Pengaturan: tombol bulat lalu judul. */
@Composable fun Header(title: String, subtitle: String?, modifier: Modifier = Modifier, back: (() -> Unit)? = null) =
    Row(modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        if (back == null) Logo(56.dp)
        else FilledIconButton(onClick = back, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(56.dp),
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurface)) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali") }
        Column {
            Text(title, style = MaterialTheme.typography.headlineSmallEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

/** Tombol pilihan olahraga; membuka daftar di bottom sheet. */
@Composable fun SportPicker(selected: Int, pick: (Int) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val now = sport(selected)
    FilledTonalButton(onClick = { open = true }, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth().height(56.dp)) {
        Icon(now.icon, null)
        Text(now.label, Modifier.weight(1f).padding(start = 12.dp), style = MaterialTheme.typography.titleMedium)
        Icon(Icons.Rounded.KeyboardArrowUp, "Ganti olahraga")
    }
    if (open) ModalBottomSheet(onDismissRequest = { open = false }) {
        BlurBehind()
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            item { Text("Pilih olahraga", style = MaterialTheme.typography.headlineSmallEmphasized) }
            listOf("Di atas roda" to false, "Pakai kaki" to true).forEach { (group, foot) ->
                val list = Sport.entries.filter { it.foot == foot }
                item { Text(group, Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary) }
                itemsIndexed(list) { i, s ->
                    SegmentedListItem(onClick = { pick(s.ordinal); open = false }, shapes = ListItemDefaults.segmentedShapes(i, list.size),
                        modifier = Modifier.padding(bottom = ListItemDefaults.SegmentedGap),
                        leadingContent = { ShapeIcon(MaterialShapes.Cookie9Sided.toShape(), 48) { Icon(s.icon, null) } },
                        supportingContent = { Text(if (s.foot) "Pace per km" else "Kecepatan km/jam") },
                        trailingContent = { if (s == now) Icon(Icons.Rounded.CheckCircle, "Dipilih", tint = MaterialTheme.colorScheme.primary) },
                    ) { Text(s.label, style = MaterialTheme.typography.titleMedium) }
                }
            }
        }
    }
}

/** Saringan riwayat per olahraga; -1 = semua. */
@Composable fun SportFilter(selected: Int, pick: (Int) -> Unit) =
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        (listOf(-1) + Sport.entries.indices).forEach { i ->
            ToggleButton(checked = selected == i, onCheckedChange = { _ -> pick(i) }) { Text(if (i < 0) "Semua jenis" else sport(i).label) }
        }
    }
