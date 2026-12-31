package glim.toursport.app

import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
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
@Composable fun Header(title: String, subtitle: String?, modifier: Modifier = Modifier, back: (() -> Unit)? = null, action: (@Composable () -> Unit)? = null) =
    Row(modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        if (back == null) Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxSize().clip(MaterialShapes.Cookie9Sided.toShape()).background(MaterialTheme.colorScheme.secondaryContainer))
            Logo(36.dp)
        }
        else FilledIconButton(onClick = back, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(56.dp),
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurface)) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali") }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineMediumEmphasized, maxLines = if (action != null) 2 else 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }
        action?.invoke()
    }

/** Pilih kategori dulu, lalu olahraga atau kendaraan. */
@Composable fun SportPicker(selected: Int, pick: (Int) -> Unit) {
    val c = androidx.compose.ui.platform.LocalContext.current
    var open by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(if (selected == 0) 1 else 0) }
    var name by rememberSaveable { mutableStateOf("") }
    var car by rememberSaveable { mutableStateOf(false) }
    var list by remember { mutableStateOf(Vehicles.load(c).filter { !it.deleted }) }
    LaunchedEffect(Unit) {
        if (Ride.state == 0 && list.none { it.id == Ride.vehicleId }) Vehicles.default(c).let { Ride.vehicleId = it?.id ?: ""; Ride.car = it?.car ?: false }
    }
    LaunchedEffect(Ride.ask) { if (Ride.ask) { open = true; Ride.ask = false } }
    val chosen = list.find { it.id == Ride.vehicleId }
    FilledTonalButton(onClick = { open = true }, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth().height(56.dp)) {
        Icon(if (selected != 0) sport(selected).icon else if (Ride.car) Icons.Rounded.DirectionsCar else Icons.Rounded.TwoWheeler, null)
        Text(if (selected != 0) sport(selected).label else chosen?.name ?: "Pilih kendaraan", Modifier.weight(1f).padding(start = 12.dp), maxLines = 1)
        Icon(Icons.Rounded.KeyboardArrowUp, "Ganti aktivitas")
    }
    if (open) ModalBottomSheet(onDismissRequest = { open = false }) {
        BlurBehind()
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Segments(listOf("Olahraga", "Touring"), tab) { tab = it } }
            item {
                androidx.compose.animation.AnimatedContent(tab, label = "kategori") { t ->
                    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                        if (t == 0) Sport.entries.drop(1).let { all -> all.forEachIndexed { i, s ->
                            Choice(i, all.size, s.icon, s.label, if (s.foot) "Pace per km" else "Kecepatan km/jam", s.ordinal == selected) { pick(s.ordinal); open = false }
                        } } else {
                            list.forEachIndexed { i, v ->
                                Choice(i, list.size, if (v.car) Icons.Rounded.DirectionsCar else Icons.Rounded.TwoWheeler, v.name,
                                    if (v.car) "Mobil" else "Motor", selected == 0 && v.id == Ride.vehicleId) { Ride.vehicleId = v.id; Ride.car = v.car; pick(0); open = false }
                            }
                            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("Nama kendaraan baru") }, singleLine = true, shape = ControlShape)
                            Segments(listOf("Motor", "Mobil"), if (car) 1 else 0, Modifier.padding(vertical = 8.dp)) { car = it == 1 }
                            Button(enabled = name.isNotBlank(), shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth().height(56.dp),
                                onClick = { Vehicles.add(c, name, car); list = Vehicles.load(c).filter { !it.deleted }; name = "" }) { Text("Tambah kendaraan") }
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun Choice(i: Int, count: Int, icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, note: String, on: Boolean, pick: () -> Unit) =
    SegmentedListItem(onClick = pick, shapes = ListItemDefaults.segmentedShapes(i, count),
        leadingContent = { ShapeIcon(MaterialShapes.Cookie9Sided.toShape(), 48) { Icon(icon, null) } },
        supportingContent = { Text(note) },
        trailingContent = { if (on) Icon(Icons.Rounded.CheckCircle, "Dipilih", tint = MaterialTheme.colorScheme.primary) },
    ) { Text(label, style = MaterialTheme.typography.titleMedium) }

/** Saringan riwayat: kategori lalu jenis olahraga. */
@Composable fun SportFilter(selected: Int, pick: (Int) -> Unit) =
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        (listOf(-1 to "Semua jenis", -2 to "Olahraga", -3 to "Motor", -4 to "Mobil") + Sport.entries.drop(1).map { it.ordinal to it.label }).forEach { (i, label) ->
            ToggleButton(checked = selected == i, onCheckedChange = { _ -> pick(i) }) { Text(label) }
        }
    }
