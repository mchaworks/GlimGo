package id.touring.app

import androidx.compose.foundation.shape.CircleShape
import android.annotation.SuppressLint
import android.content.*
import android.location.*
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.*
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.*
import org.osmdroid.views.*
import org.osmdroid.views.overlay.*

private fun length(pts: List<GeoPoint>) = pts.zipWithNext { a, b -> a.distanceToAsDouble(b) }.sum() / 1000

@SuppressLint("MissingPermission")
@Composable fun Gas(finish: (Trip) -> Boolean) {
    val c = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var route by remember { mutableStateOf(emptyList<GeoPoint>()) }
    var busy by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    val running = Ride.state == 1
    var headPx by remember { mutableIntStateOf(0) }
    var footPx by remember { mutableIntStateOf(0) }
    fun say(s: String) = Toast.makeText(c, s, Toast.LENGTH_LONG).show()
    val grant = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) {}
    LaunchedEffect(Unit) {
        if (c.hasGps()) {
            val lm = c.getSystemService(LocationManager::class.java)
            (lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER))
                ?.let { Ride.here = GeoPoint(it.latitude, it.longitude) }
        }
    }
    LaunchedEffect(Unit) { while (true) { delay(1000); tick++; Ride.stale() } }
    DisposableEffect(running) { view.keepScreenOn = running; onDispose { view.keepScreenOn = false } }
    fun go(find: () -> GeoPoint?) {
        val from = Ride.here ?: return say("Posisi belum dapat. Tekan Mulai di tempat terbuka.")
        busy = true
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { find()?.let { fetchRoute(from, it) } } }
                .onSuccess { if (it == null) say("Tempat tidak ditemukan") else route = it }
                .onFailure { say("Rute gagal dimuat, cek internet") }
            busy = false
        }
    }
    fun search() {
        if (query.isBlank()) return
        @Suppress("DEPRECATION")
        go { Geocoder(c).getFromLocationName(query, 1)?.firstOrNull()?.let { GeoPoint(it.latitude, it.longitude) } }
    }
    val here = Ride.here
    val total = remember(route) { length(route) }
    val left = remember(here, route) { if (here == null || route.size < 2) null else length(route.drop(route.indices.minBy { route[it].distanceToAsDouble(here) })) }
    val trail = remember(Ride.pts.size) { Ride.pts.toList() }

    val back = rememberBackdrop()
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize()) {
        Map(backdrop = back, line = trail, route = route, here = here, fit = if (Ride.state == 0) route else emptyList(),
            modifier = Modifier.fillMaxSize(), controls = true, top = headPx, bottom = footPx, hold = { p -> go { p } })
        Surface(Modifier.onSizeChanged { headPx = it.height }.statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth().glass(back, CircleShape),
            shape = CircleShape, color = Color.Transparent, contentColor = scheme.onSurface) {
            Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                TextField(query, { query = it }, Modifier.weight(1f), singleLine = true,
                    placeholder = { Text("Mau ke mana?") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { search() }),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent))
                if (route.isNotEmpty()) FilledTonalIconButton(onClick = { route = emptyList() }, shapes = IconButtonDefaults.shapes(), modifier = Modifier.padding(end = 8.dp).size(48.dp)) { Icon(Icons.Rounded.Close, "Hapus rute") }
                if (busy) ContainedLoadingIndicator(Modifier.size(48.dp))
                else FilledIconButton(onClick = { search() }, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(48.dp)) { Icon(Icons.Rounded.Search, "Cari rute") }
            }
        }
        val bottom by animateDpAsState(if (running) 12.dp else 92.dp, label = "bottom")
        Surface(Modifier.align(Alignment.BottomCenter).onSizeChanged { footPx = it.height }.navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = bottom.coerceAtLeast(0.dp)).fillMaxWidth().glass(back, PanelShape),
            shape = PanelShape, color = Color.Transparent, contentColor = scheme.onSurface) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val secs = remember(tick, Ride.state) { Ride.seconds() }
                val speed by animateFloatAsState((Ride.speed / 140f).coerceIn(0f, 1f), label = "speed")
                if (Ride.state == 0) SportPicker(Ride.type) { Ride.type = it }
                if (Ride.state != 0) Text("Gerak ${clock(Ride.moving / 1000)} · Berhenti ${clock((secs - Ride.moving / 1000).coerceAtLeast(0))} · rata-rata " +
                    (if (sport(Ride.type).foot) "${pace(Ride.moving, Ride.km)} /km" else "${if (Ride.moving > 0) (Ride.km * 3_600_000 / Ride.moving).toInt() else 0} km/jam") +
                    (if (running) if (Ride.gps()) " · GPS OK" else " · mencari GPS" else ""), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(Modifier.weight(1.2f).height(144.dp), shape = ControlShape, color = scheme.primaryContainer.copy(alpha = .8f)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
                            Text(if (!sport(Ride.type).foot) "${Ride.speed}" else if (Ride.mps >= GpsFilter.RUN_STILL) pace((1_000_000 / Ride.mps).toLong(), 1.0) else "--:--", style = MaterialTheme.typography.displayLargeEmphasized, maxLines = 1)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(if (sport(Ride.type).foot) "min/km · ${Ride.speed} km/jam" else "km/jam", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            }
                            LinearWavyProgressIndicator(progress = { speed }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Stat("%.2f km".format(Ride.km), "Jarak")
                        Stat(clock(secs), "Waktu")
                    }
                }
                if (left != null && total > 0) Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Sisa %.1f km".format(left), style = MaterialTheme.typography.titleSmall)
                    LinearWavyProgressIndicator(progress = { (1 - left / total).toFloat().coerceIn(0f, 1f) }, modifier = Modifier.weight(1f))
                }
                val h = 56.dp
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        if (running) Ride.pause()
                        else if (!c.hasGps()) grant.launch(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION))
                        else if (!c.getSystemService(LocationManager::class.java).isProviderEnabled(LocationManager.GPS_PROVIDER)) say("Nyalakan GPS dulu")
                        else { Ride.start(); c.startForegroundService(Intent(c, GpsService::class.java)) }
                    }, shapes = ButtonDefaults.shapesFor(h), modifier = Modifier.weight(1f).height(h)) {
                        Icon(if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, Modifier.size(24.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (running) "Jeda" else if (Ride.state == 2) "Lanjut" else "Mulai", style = MaterialTheme.typography.titleLargeEmphasized)
                    }
                    AnimatedVisibility(Ride.state != 0) {
                        FilledTonalButton(onClick = {
                            if (running) Ride.pause()
                            val trip = Trip(System.currentTimeMillis(), Ride.km, Ride.seconds(), Ride.top, Ride.pts.toList(),
                                Ride.type, Ride.moving, Ride.climb.gain, Ride.log.toList())
                            val short = trip.pts.size < 2 || trip.km < 0.05
                            // catatan trip baru dihapus setelah riwayat benar-benar tersimpan
                            if (!short && !finish(trip)) say("Gagal menyimpan, trip masih aman. Coba lagi.")
                            else {
                                c.stopService(Intent(c, GpsService::class.java)); Ride.reset()
                                if (short) say("Trip terlalu pendek, tidak disimpan")
                            }
                        }, shapes = ButtonDefaults.shapesFor(h), modifier = Modifier.size(width = 72.dp, height = h), contentPadding = PaddingValues(0.dp)) {
                            Icon(Icons.Rounded.Stop, "Selesai", Modifier.size(24.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun Stat(value: String, label: String) =
    Surface(Modifier.fillMaxWidth().height(68.dp), shape = ControlShape, color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = .6f)) {
        Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.Center) {
            Text(value, style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
