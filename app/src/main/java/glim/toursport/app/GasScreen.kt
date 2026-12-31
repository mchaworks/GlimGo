package glim.toursport.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import kotlin.math.cos
import kotlin.math.sin
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.ui.platform.LocalFocusManager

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
    var route by Nav.route
    var steps by Nav.steps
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
    DisposableEffect(running) { view.keepScreenOn = running && view.context.getSharedPreferences("user", 0).getBoolean("awake", true); onDispose { view.keepScreenOn = false } }
    fun go(find: () -> GeoPoint?) {
        val from = Ride.here ?: return say("Posisi belum dapat. Tekan Mulai di tempat terbuka.")
        busy = true
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { find()?.let { fetchRoute(from, it, Ride.type) } } }
                .onSuccess { if (it == null) say("Tempat tidak ditemukan") else { route = it.points; steps = it.steps } }
                .onFailure { say("Rute gagal dimuat, cek internet") }
            busy = false
        }
    }
    val focus = LocalFocusManager.current
    var results by remember { mutableStateOf<List<Place>?>(null) }
    var picked by rememberSaveable { mutableStateOf("") }
    var dest by rememberSaveable { mutableStateOf("") }
    suspend fun lookup(q: String) {
        busy = true
        results = withContext(Dispatchers.IO) {
            runCatching { places(q, Ride.here) }.getOrDefault(emptyList()).ifEmpty {
                @Suppress("DEPRECATION")
                runCatching { Geocoder(c).getFromLocationName(q, 3).orEmpty().map { Place(it.getAddressLine(0) ?: q, "", GeoPoint(it.latitude, it.longitude)) } }.getOrDefault(emptyList())
            }
        }
        busy = false
    }
    LaunchedEffect(Incoming.text) { Incoming.text?.let { picked = ""; query = it; Incoming.text = null } }
    LaunchedEffect(query) {
        if (query.length < 3 || query == picked) { results = null; busy = false }
        else { delay(600); lookup(query) }
    }
    fun search() { if (query.isNotBlank()) { picked = ""; scope.launch { lookup(query) } } }
    fun pick(p: Place) {
        picked = p.name; query = p.name; results = null; focus.clearFocus()
        dest = "${p.point.latitude},${p.point.longitude}"
        go { p.point }
    }
    fun maps(to: String) {
        val mode = if (sport(Ride.type).foot) "walking" else if (sport(Ride.type) == Sport.Sepeda) "bicycling" else "two-wheeler"
        runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/dir/?api=1&destination=${Uri.encode(to)}&travelmode=$mode"))) }
            .onFailure { say("Tidak bisa membuka Google Maps") }
    }
    BackHandler(results != null) { results = null }
    val here = Ride.here
    val total = remember(route) { length(route) }
    val at = remember(here, route) { here?.let { progress(route, it) } }
    val left = at?.left
    val guiding = running && here != null && at != null && steps.isNotEmpty()
    val trail = remember(Ride.pts.size) { Ride.pts.toList() }

    val back = rememberBackdrop()
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize()) {
        if (running) GlimMap(back, trail, route, here, Ride.type, Ride.speed, headPx, footPx, Modifier.fillMaxSize()) { p ->
            dest = "${p.latitude},${p.longitude}"; go { p }
        }
        else Map(backdrop = back, line = trail, route = route, here = here, fit = if (Ride.state == 0) route else emptyList(),
            modifier = Modifier.fillMaxSize(), controls = true, top = headPx, bottom = footPx, hold = { p -> dest = "${p.latitude},${p.longitude}"; go { p } })
        if (guiding) TurnBanner(route, steps, here!!, at!!, Modifier.onSizeChanged { headPx = it.height }.statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp))
        else Column {
        Surface(Modifier.onSizeChanged { headPx = it.height }.statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth().glass(back, CircleShape),
            shape = CircleShape, color = Color.Transparent, contentColor = scheme.onSurface) {
            Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                TextField(query, { query = it }, Modifier.weight(1f), singleLine = true,
                    placeholder = { Text("Telusuri di sini") },
                    leadingIcon = { Box(Modifier.size(36.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(scheme.primaryContainer), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Place, null, Modifier.size(20.dp), tint = scheme.onPrimaryContainer) } },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { search() }),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent))
                if (query.isNotEmpty() || route.isNotEmpty()) FilledTonalIconButton(onClick = { query = ""; picked = ""; dest = ""; results = null; Nav.clear() }, shapes = IconButtonDefaults.shapes(), modifier = Modifier.padding(end = 8.dp).size(48.dp)) { Icon(Icons.Rounded.Close, "Hapus") }
                if (busy) ContainedLoadingIndicator(Modifier.size(48.dp))
                else FilledIconButton(onClick = { search() }, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(48.dp)) { Icon(Icons.Rounded.Search, "Cari rute") }
            }
        }
        val found = results
        if (found == null) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (dest.isNotEmpty()) ElevatedAssistChip(onClick = { maps(dest) }, label = { Text("Navigasi di Google Maps") },
                leadingIcon = { Icon(Icons.Rounded.Navigation, null, Modifier.size(18.dp)) }, shape = CircleShape)
            listOf("SPBU" to Icons.Rounded.LocalGasStation, "Rumah makan" to Icons.Rounded.Restaurant, "Bengkel" to Icons.Rounded.Build, "Masjid" to Icons.Rounded.Mosque).forEachIndexed { i, (name, icon) ->
                ElevatedAssistChip(onClick = { picked = ""; query = name }, label = { Text(name) }, shape = CircleShape, modifier = Modifier.pop(i).height(40.dp),
                    leadingIcon = { Icon(icon, null, Modifier.size(18.dp), tint = scheme.primary) })
            }
        }
        else Surface(Modifier.padding(horizontal = 12.dp).fillMaxWidth().heightIn(max = 320.dp), shape = PanelShape, color = scheme.surfaceContainerHigh) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                found.forEach { p ->
                    val away = Ride.here?.let { "%.1f km".format(it.distanceToAsDouble(p.point) / 1000) }
                    Row(Modifier.fillMaxWidth().clickable { pick(p) }.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Icon(Icons.Rounded.Place, null)
                        Column {
                            Text(p.name, maxLines = 1, style = MaterialTheme.typography.titleMedium)
                            Text(listOfNotNull(away, p.area.ifEmpty { null }).joinToString(" · "), maxLines = 1, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (found.isEmpty()) Text("Belum ada di peta. Coba Google Maps, atau tahan lama titiknya di peta.", Modifier.padding(16.dp))
                TextButton(onClick = { maps(query) }, modifier = Modifier.padding(horizontal = 8.dp)) { Text("Cari di Google Maps") }
            }
        }
        }
        if (guiding || results == null) GpsPill(Modifier.align(Alignment.TopCenter)
            .padding(top = with(androidx.compose.ui.platform.LocalDensity.current) { headPx.toDp() } + if (guiding) 8.dp else 60.dp))
        val bottom by animateDpAsState(if (running) 12.dp else 92.dp, label = "bottom")
        Surface(Modifier.align(Alignment.BottomCenter).onSizeChanged { footPx = it.height }.navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = bottom.coerceAtLeast(0.dp)).fillMaxWidth().glass(back, PanelShape),
            shape = PanelShape, color = Color.Transparent, contentColor = scheme.onSurface) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val secs = remember(tick, Ride.state) { Ride.seconds() }
                if (Ride.state == 0) SportPicker(Ride.type) {
                    Ride.type = it
                    // jenis olahraga ganti: hitung ulang rute yang sudah ada
                    val to = dest.split(",").mapNotNull { n -> n.toDoubleOrNull() }
                    if (route.isNotEmpty() && to.size == 2) go { GeoPoint(to[0], to[1]) }
                }
                if (Ride.state != 0) Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                    val foot = sport(Ride.type).foot
                    listOfNotNull("Gerak" to clock(Ride.moving / 1000), "Berhenti" to clock((secs - Ride.moving / 1000).coerceAtLeast(0)),
                        "Rata-rata" to if (foot) "${pace(Ride.moving, Ride.km)} /km" else "${if (Ride.moving > 0) (Ride.km * 3_600_000 / Ride.moving).toInt() else 0} km/jam",
                        if (sport(Ride.type) != Sport.Touring) "Naik" to "${Ride.climb.gain?.toInt() ?: 0} m" else null).forEach { (label, value) ->
                        Column(Modifier.weight(1f)) {
                            Text(label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1)
                            Text(value, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                        }
                    }
                }
                if (running && !Ride.gps()) Text("Mencari GPS…", Modifier.padding(horizontal = 4.dp), color = scheme.error, style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val foot = sport(Ride.type).foot
                    Gauge(Ride.speed / if (foot) 25f else if (sport(Ride.type) == Sport.Sepeda) 60f else 140f,
                        if (!foot) "${Ride.speed}" else if (Ride.mps >= GpsFilter.RUN_STILL) pace((1_000_000 / Ride.mps).toLong(), 1.0) else "--:--",
                        if (foot) "min/km\n${Ride.speed} km/jam" else "km/jam", Modifier.weight(1.1f).height(136.dp).pop(0))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Stat("%.2f km".format(Ride.km), "Jarak", Icons.Rounded.Straighten, RoundedCornerShape(32.dp, 32.dp, 12.dp, 12.dp), Modifier.pop(1))
                        Stat(clock(secs), "Waktu", Icons.Rounded.Timer, RoundedCornerShape(12.dp, 12.dp, 32.dp, 32.dp), Modifier.pop(2))
                    }
                }
                if (left != null && total > 0) Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Sisa %.1f km".format(left), style = MaterialTheme.typography.titleSmall)
                    LinearProgressIndicator(progress = { (1 - left / total).toFloat().coerceIn(0f, 1f) }, modifier = Modifier.weight(1f))
                }
                val h = 64.dp
                val action by animateColorAsState(if (running) scheme.tertiary else scheme.primary, label = "action")
                val spin = remember { Animatable(0f) }
                LaunchedEffect(running) { if (running) spin.animateTo(spin.value + 360f, infiniteRepeatable(tween(6000, easing = LinearEasing))) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        if (running) Ride.pause()
                        else if (!c.hasGps()) grant.launch(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION))
                        else if (!c.getSystemService(LocationManager::class.java).isProviderEnabled(LocationManager.GPS_PROVIDER)) say("Nyalakan GPS dulu")
                        else if (Ride.state == 0 && Ride.type == 0 && Ride.vehicleId.isEmpty()) Ride.ask = true
                        else { c.getSharedPreferences("ride", 0).edit().putString("id", Ride.vehicleId).putBoolean("car", Ride.car).apply(); Ride.start(); c.startForegroundService(Intent(c, GpsService::class.java)) }
                    }, shapes = ButtonDefaults.shapesFor(h), modifier = Modifier.weight(1f).height(h),
                        colors = ButtonDefaults.buttonColors(containerColor = action, contentColor = if (running) scheme.onTertiary else scheme.onPrimary)) {
                        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                            Box(Modifier.fillMaxSize().graphicsLayer { rotationZ = spin.value }.clip(MaterialShapes.Cookie9Sided.toShape()).background(LocalContentColor.current))
                            Icon(if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, Modifier.size(24.dp), tint = action)
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(if (running) "Jeda" else if (Ride.state == 2) "Lanjut" else "Mulai", style = MaterialTheme.typography.titleLargeEmphasized)
                    }
                    AnimatedVisibility(Ride.state != 0) {
                        FilledTonalButton(onClick = {
                            if (running) Ride.pause()
                            val trip = Trip(System.currentTimeMillis(), Ride.km, Ride.seconds(), Ride.top, Ride.pts.toList(),
                                Ride.type, Ride.moving, Ride.climb.gain, Ride.log.toList(), vehicleId = if (Ride.type == 0) Ride.vehicleId else "")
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

/** Muncul membal, bergiliran. */
@Composable private fun Modifier.pop(i: Int): Modifier {
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(i * 60L); p.animateTo(1f, spring(.55f, 300f)) }
    return graphicsLayer { scaleX = .7f + .3f * p.value; scaleY = scaleX; alpha = p.value.coerceIn(0f, 1f) }
}

/** Speedometer busur 270 derajat. */
@Composable private fun Gauge(fraction: Float, value: String, unit: String, modifier: Modifier) {
    val s = MaterialTheme.colorScheme
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), spring(.6f, 120f), label = "gauge")
    Surface(modifier, shape = RoundedCornerShape(32.dp), color = s.primaryContainer) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().padding(12.dp)) {
                val w = 10.dp.toPx(); val d = size.minDimension - w
                val corner = Offset((size.width - d) / 2, (size.height - d) / 2)
                fun arc(color: Color, sweep: Float) = drawArc(color, 135f, sweep, false, corner, Size(d, d), style = Stroke(w, cap = StrokeCap.Round))
                arc(s.onPrimaryContainer.copy(alpha = .15f), 270f)
                val q = f.coerceIn(0f, 1f)
                arc(s.primary, (270f * q).coerceAtLeast(.1f))
                val a = Math.toRadians(135.0 + 270.0 * q)
                drawCircle(s.primary, w * .8f, center + Offset(cos(a).toFloat(), sin(a).toFloat()) * (d / 2))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(value, style = if (value.length > 3) MaterialTheme.typography.headlineMediumEmphasized else MaterialTheme.typography.displayMediumEmphasized, maxLines = 1)
                Text(unit, style = MaterialTheme.typography.labelMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

@Composable private fun Stat(value: String, label: String, icon: ImageVector, shape: Shape, modifier: Modifier) =
    Surface(modifier.fillMaxWidth().height(66.dp), shape = shape, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Row(Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ShapeIcon(MaterialShapes.Cookie9Sided.toShape(), 36, MaterialTheme.colorScheme.secondaryContainer) { Icon(icon, null, Modifier.size(20.dp)) }
            Column {
                Text(value, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1)
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
