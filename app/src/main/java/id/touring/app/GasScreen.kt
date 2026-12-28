package id.touring.app

import android.annotation.SuppressLint
import android.content.*
import android.location.*
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.toArgb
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

@Composable fun Map(line: List<GeoPoint>, modifier: Modifier, route: List<GeoPoint> = emptyList(), here: GeoPoint? = null,
                    fit: List<GeoPoint> = emptyList(), hold: (GeoPoint) -> Unit = {}) {
    val c = LocalContext.current
    val main = MaterialTheme.colorScheme.primary.toArgb()
    val alt = MaterialTheme.colorScheme.tertiary.toArgb()
    val map = remember {
        MapView(c).apply {
            setTileSource(TileSourceFactory.MAPNIK); setMultiTouchControls(true); controller.setZoom(16.0)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        }
    }
    DisposableEffect(map) { map.onResume(); onDispose { map.onPause(); map.onDetach() } }
    AndroidView(factory = { map }, modifier = modifier.clipToBounds(), update = { m ->
        m.overlays.clear()
        m.overlays.add(MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint) = false
            override fun longPressHelper(p: GeoPoint): Boolean { hold(p); return true }
        }))
        fun draw(pts: List<GeoPoint>, color: Int) = m.overlays.add(Polyline(m).apply { setPoints(pts); outlinePaint.color = color; outlinePaint.strokeWidth = 14f })
        draw(route, alt); draw(line, main)
        here?.let { p -> m.overlays.add(Marker(m).apply { position = p; setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM) }) }
        m.overlays.add(CopyrightOverlay(c))
        if (fit.size > 1) m.post { m.zoomToBoundingBox(BoundingBox.fromGeoPoints(fit), false, 80) }
        else here?.let { m.controller.setCenter(it) }
        m.invalidate()
    })
}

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
    fun say(s: String) = Toast.makeText(c, s, Toast.LENGTH_LONG).show()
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
    val left = if (here == null || route.size < 2) null else length(route.drop(route.indices.minBy { route[it].distanceToAsDouble(here) }))

    Box(Modifier.fillMaxSize()) {
        Map(line = Ride.pts.toList(), route = route, here = here, fit = if (Ride.state == 0) route else emptyList(),
            modifier = Modifier.fillMaxSize(), hold = { p -> go { p } })
        Surface(Modifier.statusBarsPadding().padding(12.dp).fillMaxWidth(), shape = CircleShape, shadowElevation = 6.dp) {
            Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                TextField(query, { query = it }, Modifier.weight(1f), singleLine = true,
                    placeholder = { Text("Mau ke mana?") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { search() }),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent))
                if (route.isNotEmpty()) IconButton(onClick = { route = emptyList() }, shapes = IconButtonDefaults.shapes()) { Icon(Icons.Rounded.Close, "Hapus rute") }
                if (busy) ContainedLoadingIndicator(Modifier.size(48.dp))
                else FilledIconButton(onClick = { search() }, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(48.dp)) { Icon(Icons.Rounded.Search, "Cari rute") }
            }
        }
        val bottom by animateDpAsState(if (running) 12.dp else 88.dp, label = "bottom")
        Surface(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = bottom.coerceAtLeast(0.dp)).fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge, shadowElevation = 6.dp) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                val secs = remember(tick, Ride.state) { Ride.seconds() }
                val speed by animateFloatAsState((Ride.speed / 140f).coerceIn(0f, 1f), label = "speed")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(172.dp), contentAlignment = Alignment.Center) {
                        CircularWavyProgressIndicator(progress = { speed }, modifier = Modifier.fillMaxSize())
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${Ride.speed}", style = MaterialTheme.typography.displayLargeEmphasized)
                            Text("km/jam")
                        }
                    }
                    Column(Modifier.weight(1f).padding(start = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("%.2f km".format(Ride.km), style = MaterialTheme.typography.headlineMediumEmphasized)
                        Text(clock(secs), style = MaterialTheme.typography.headlineMediumEmphasized)
                        Glim(Pose.Ride, 72.dp, moving = running && Ride.speed > 0)
                        left?.let { Text("sisa %.1f km".format(it), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.tertiary) }
                    }
                }
                if (left != null && total > 0) LinearWavyProgressIndicator(
                    progress = { (1 - left / total).toFloat().coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                val h = ButtonDefaults.LargeContainerHeight
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        if (running) Ride.pause()
                        else if (!c.hasGps()) say("Izin lokasi belum aktif")
                        else if (!c.getSystemService(LocationManager::class.java).isProviderEnabled(LocationManager.GPS_PROVIDER)) say("Nyalakan GPS dulu")
                        else { Ride.start(); c.startForegroundService(Intent(c, GpsService::class.java)) }
                    }, shapes = ButtonDefaults.shapesFor(h), modifier = Modifier.weight(1f).heightIn(h)) {
                        Icon(if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, Modifier.size(32.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (running) "Jeda" else if (Ride.state == 2) "Lanjut" else "Mulai", style = MaterialTheme.typography.titleLargeEmphasized)
                    }
                    AnimatedVisibility(Ride.state != 0) {
                        FilledTonalButton(onClick = {
                            if (running) Ride.pause()
                            val trip = Trip(System.currentTimeMillis(), Ride.km, Ride.seconds(), Ride.top, Ride.pts.toList())
                            val short = trip.pts.size < 2 || trip.km < 0.05
                            // catatan trip baru dihapus setelah riwayat benar-benar tersimpan
                            if (!short && !finish(trip)) say("Gagal menyimpan, trip masih aman. Coba lagi.")
                            else {
                                c.stopService(Intent(c, GpsService::class.java)); Ride.reset()
                                if (short) say("Trip terlalu pendek, tidak disimpan")
                            }
                        }, shapes = ButtonDefaults.shapesFor(h), modifier = Modifier.heightIn(h)) {
                            Icon(Icons.Rounded.Stop, "Selesai", Modifier.size(32.dp))
                        }
                    }
                }
            }
        }
    }
}
