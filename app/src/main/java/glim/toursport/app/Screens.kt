package glim.toursport.app

import androidx.compose.ui.zIndex
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.AnimatedVisibility
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import android.content.*
import androidx.compose.ui.platform.LocalConfiguration
import java.text.SimpleDateFormat
import java.util.Locale
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.ToggleFloatingActionButtonDefaults.animateIcon
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.osmdroid.util.GeoPoint
import java.text.DateFormat
import java.util.Date

private fun date(t: Long) = SimpleDateFormat("d MMM yyyy, HH.mm", Locale("id", "ID")).format(Date(t))
private fun average(t: Trip) = (if (t.moving > 0) t.moving else t.sec * 1000).let { if (it > 0) (t.km * 3_600_000 / it).toInt() else 0 }
private fun share(c: Context, text: String) =
    c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))

/** Animasi masuk halaman: naik sambil memudar. */
@Composable private fun Modifier.pageEnter(intro: Boolean): Modifier {
    val enter = remember { androidx.compose.animation.core.Animatable(if (intro) 0f else 1f) }
    val boot = remember { !Splash.ready }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.withTimeoutOrNull(1000) { while (!Splash.ready) kotlinx.coroutines.delay(16) }
        enter.animateTo(1f, androidx.compose.animation.core.tween(if (boot) 620 else 520, if (boot) 240 else 120, androidx.compose.animation.core.FastOutSlowInEasing))
    }
    return graphicsLayer { alpha = enter.value; translationY = (1 - enter.value) * 40.dp.toPx() }
}

/** Halaman satu layar tanpa gulir. Hanya kalau layarnya pendek sekali (mis. lanskap) baru bisa digulir. */
@Composable fun FixedPage(title: String, subtitle: String, action: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.(Dp) -> Unit) {
    val bg = MaterialTheme.colorScheme.surfaceContainer
    Column(Modifier.fillMaxSize().background(bg)) {
        Header(title, subtitle, action = action)
        // ruang bawah untuk bar navigasi yang melayang
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 92.dp).pageEnter(true)) {
            val height = maxHeight
            Column(if (height < 480.dp) Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).height(520.dp) else Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)) { content(height) }
        }
    }
}

/** Halaman dengan judul besar yang mengecil saat digulir. */
@Composable fun Page(title: String, subtitle: String, back: (() -> Unit)? = null, intro: Boolean = true, content: LazyListScope.() -> Unit) {
    val bg = MaterialTheme.colorScheme.surfaceContainer
    val glass = rememberBackdrop()
    Scaffold(
        containerColor = bg,
        topBar = { Header(title, subtitle, Modifier.glass(glass, HeaderShape, bg), back) },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().pageEnter(intro).source(glass).background(bg), contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp, top = pad.calculateTopPadding(), bottom = pad.calculateBottomPadding() + 112.dp), content = content)
    }
}

@Composable fun Feed(prefs: SharedPreferences, trips: List<Trip>, open: (Trip) -> Unit, ride: () -> Unit, settings: () -> Unit, sync: @Composable () -> Unit) {
    val now = System.currentTimeMillis()
    val context = androidx.compose.ui.platform.LocalContext.current
    Vehicles.migrate(context, prefs)
    val vehicles = remember(trips) { Vehicles.load(context) }
    val today = LocalDate.now()
    fun day(t: Trip) = Instant.ofEpochMilli(t.date).atZone(ZoneId.systemDefault()).toLocalDate()
    val week = remember(trips, today) { trips.filter { day(it) > today.minusDays(7) && day(it) <= today } }
    val hello = when (LocalTime.now().hour) { in 4..10 -> "Pagi"; in 11..14 -> "Siang"; in 15..17 -> "Sore"; else -> "Malam" }

    val name = prefs.getString("name", "")!!
    val last = trips.maxByOrNull { it.date }?.let { "${title(it, vehicles)} ${"%.1f".format(it.km)} km" } ?: "Siap bergerak?"
    FixedPage(name.ifBlank { hello }, if (name.isBlank()) last else "$hello · $last", action = {
        FilledIconButton(onClick = settings, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(56.dp),
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurface)) { Icon(Icons.Rounded.Settings, "Setelan") }
    }) { height ->
        val tight = height < 600.dp
        val days = (6 downTo 0).map { today.minusDays(it.toLong()) }
        val route = trips.filter { it.pts.size > 1 }.maxByOrNull { it.date }
        val caption = route?.let {
            "%.1f km".format(it.km) + if (day(it) <= today.minusDays(7)) " · " + DateFormat.getDateInstance(DateFormat.SHORT).format(Date(it.date)) else ""
        } ?: "Mulai rute pertamamu"
        WeekHero(days.map { listOf("Sn", "Sl", "Rb", "Km", "Jm", "Sb", "Mg")[it.dayOfWeek.value - 1] },
            days.map { d -> week.filter { day(it) == d }.sumOf { it.km } },
            days.map { d -> week.filter { day(it) == d }.let { "${it.size} sesi · ${clock(it.sumOf { t -> t.sec })}" } } +
                "${week.size} sesi · ${clock(week.sumOf { it.sec })} · ${week.map { day(it) }.distinct().size} hari aktif",
            route, caption, tight, open) { if (Ride.state == 0) Ride.ask = true; ride() }
        HomeTiles(trips, vehicles, tight)
        Button(onClick = { if (Ride.state == 0) Ride.ask = true; ride() }, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth().height(if (tight) 52.dp else 64.dp)) {
            Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(8.dp)); Text("Mulai aktivitas", style = MaterialTheme.typography.titleLargeEmphasized)
        }
        sync()
        // aktivitas terbaru hanya sebanyak yang muat; sisanya ada di tab Riwayat
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            RecentTrips(trips, vehicles, (maxHeight / 76.dp).toInt().coerceIn(0, 3), open)
        }
    }
}

@Composable private fun Tile(icon: ImageVector, value: String, label: String, modifier: Modifier) {
    Surface(modifier, shape = ControlShape, color = MaterialTheme.colorScheme.secondaryContainer) {
        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null)
            Text(value, style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** Masuk berurutan: naik + memudar, tiap bagian telat 70 ms. */
@Composable fun Modifier.appear(i: Int): Modifier {
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) { p.animateTo(1f, tween(460, 80 + i * 70, FastOutSlowInEasing)) }
    return graphicsLayer { alpha = p.value; translationY = (1f - p.value) * 36.dp.toPx() }
}

@Composable private fun Stat(icon: ImageVector, value: String, unit: String, label: String, color: Color, modifier: Modifier) {
    Surface(modifier, shape = PanelShape, color = color) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(icon, null)
            Row {
                Text(value, Modifier.alignByBaseline(), style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1, softWrap = false)
                Text(unit, Modifier.alignByBaseline(), style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

@Composable private fun Item(icon: ImageVector, title: String, sub: String, first: Boolean = false, last: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {}, body: (@Composable ColumnScope.() -> Unit)? = null) {
    var open by rememberSaveable { mutableStateOf(false) }
    val top = if (first) 24.dp else 6.dp; val low = if (last) 24.dp else 6.dp
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(top, top, low, low), color = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Column {
            Row(Modifier.clickable(enabled = body != null) { open = !open }.padding(horizontal = 18.dp, vertical = 12.dp).heightIn(min = 44.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Icon(icon, null)
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMediumEmphasized)
                    Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                actions()
                if (body != null) {
                    val turn by animateFloatAsState(if (open) 180f else 0f, label = "open")
                    Icon(Icons.Rounded.KeyboardArrowDown, if (open) "Tutup" else "Buka", Modifier.graphicsLayer { rotationZ = turn })
                }
            }
            if (body != null) AnimatedVisibility(open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = body)
            }
        }
    }
}

@Composable fun Detail(t: Trip, close: () -> Unit, edit: (Trip) -> Boolean, delete: () -> Unit) {
    var form by rememberSaveable { mutableStateOf(false) }
    var full by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var sharing by rememberSaveable { mutableStateOf(false) }
    val c = LocalContext.current
    val s = MaterialTheme.colorScheme
    BackHandler { if (full) full = false else close() }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/gpx+xml")) { uri ->
        if (uri != null) runCatching { c.contentResolver.openOutputStream(uri)!!.use { it.write(gpx(t).toByteArray()) } }
            .onFailure { Toast.makeText(c, "Gagal menyimpan GPX", Toast.LENGTH_LONG).show() }
    }
    val vehicles = remember { Vehicles.load(c) }
    val foot = sport(t.type).foot
    val draw = remember(t.date) { Animatable(0f) }
    LaunchedEffect(t.date) { draw.animateTo(1f, tween(1100, 350, FastOutSlowInEasing)) }
    val line = if (t.pts.size < 2) t.pts else t.pts.take((draw.value * t.pts.size).toInt().coerceAtLeast(1))
    val dense = LocalDensity.current
    AnimatedVisibility(sharing, Modifier.zIndex(2f), enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) { Surface { ShareScreen(t) { sharing = false } } }
    Box(Modifier.fillMaxSize().background(s.surface)) {
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Box(Modifier.fillMaxWidth().height(300.dp).clip(HeaderShape)) {
                    Map(line = line, fit = t.pts, modifier = Modifier.fillMaxSize(),
                        top = with(dense) { 72.dp.roundToPx() }, bottom = with(dense) { 52.dp.roundToPx() })
                    Box(Modifier.matchParentSize().clickable(onClickLabel = "Perbesar peta") { full = true })
                }
                // kartu menimpa peta 52 dp
                Column(Modifier.layout { m, k ->
                    val p = m.measure(k); val up = 52.dp.roundToPx()
                    layout(p.width, p.height - up) { p.place(0, -up) }
                }.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(Modifier.fillMaxWidth().appear(0), shape = RoundedCornerShape(36.dp), color = s.primaryContainer) {
                        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(shape = CircleShape, color = s.tertiaryContainer) {
                                Text(title(t, vehicles), Modifier.padding(horizontal = 14.dp, vertical = 5.dp), style = MaterialTheme.typography.labelLargeEmphasized)
                            }
                            Row(Modifier.shared("km${t.date}")) {
                                Text("%.1f".format(t.km * draw.value), Modifier.alignByBaseline(), style = MaterialTheme.typography.displayLargeEmphasized)
                                Text(" km", Modifier.alignByBaseline(), style = MaterialTheme.typography.headlineSmallEmphasized)
                            }
                            if (t.title.isNotBlank()) Text(t.title, style = MaterialTheme.typography.headlineSmallEmphasized)
                            if (t.desc.isNotBlank()) Text(t.desc)
                            Text(SimpleDateFormat("d MMM yyyy, HH.mm", Locale("id", "ID")).format(Date(t.date)) + if (t.isPublic) " · Publik" else " · Pribadi")
                        }
                    }
                    Row(Modifier.appear(1), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Stat(Icons.Rounded.Schedule, clock(t.sec), "", "Durasi", s.secondaryContainer, Modifier.weight(1f))
                        Stat(Icons.Rounded.Speed, if (foot) pace(runMs(t), t.km) else "${average(t)}", if (foot) " /km" else " km/j",
                            if (!foot) "Rata-rata" else if (knownMoving(t) != null) "Pace gerak" else "Pace durasi", s.tertiaryContainer, Modifier.weight(1f))
                        Stat(Icons.Rounded.Bolt, if (foot) splits(t.log).minOrNull()?.let { mmss(it) } ?: "--:--" else "${t.top}",
                            if (foot) "" else " km/j", if (foot) "KM tercepat" else "Tertinggi", s.primaryContainer, Modifier.weight(1f))
                    }
                    if (t.imported && (t.routeState == "izin" || t.routeState == "") && t.pts.isEmpty()) RouteButton(t, edit)
                    Column(Modifier.appear(2), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val still = if (foot) GpsFilter.RUN_STILL else GpsFilter.STILL
                        val series = remember(t.log) { paceSeries(t.log, still) }
                        val paced = series.count { it.second != null } > 1
                        val high = t.log.count { it.alt != null } > 1
                        Item(Icons.Rounded.BarChart, if (foot) "Pace per jarak" else "Kecepatan per jarak", if (paced) "Ketuk untuk grafik" else "Belum ada data", first = true,
                            body = if (!paced) null else ({
                                if (foot) {
                                    Chart("Pace (atas = cepat)", series, true) { "${mmss(it.toLong())} /km" }
                                    Text("Rolling 1 km terbaik: " + (bestRolling(t.log)?.let { "${mmss(it)} /km" } ?: "data belum cukup"))
                                    val laps = splits(t.log)
                                    laps.forEachIndexed { i, ms ->
                                        Row(Modifier.fillMaxWidth()) { Text("Km ${i + 1}", Modifier.weight(1f)); Text(mmss(ms) + if (ms == laps.min()) " · tercepat" else "") }
                                        LinearProgressIndicator(progress = { (laps.min().toFloat() / ms.coerceAtLeast(1)).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                                    }
                                } else Chart("Kecepatan", series.map { (km, v) -> km to v?.let { 3_600_000 / it } }, false) { "${it.toInt()} km/jam" }
                            }))
                        Item(Icons.Rounded.Terrain, "Elevasi", t.gain?.let { "Tanjakan ${it.toInt()} m" } ?: if (high) "Ketuk untuk grafik" else "Belum ada data",
                            body = if (!high) null else ({ Chart("Elevasi", t.log.map { it.km to it.alt }, false) { "${it.toInt()} m" } }))
                        val moving = (if (foot) runMs(t) else t.moving) / 1000
                        val notes = buildList {
                            if (t.moving >= 0) add("Bergerak ${clock(moving)} · berhenti ${clock((t.sec - moving).coerceAtLeast(0))}")
                            if (t.type == 0) vehicles.find { it.id == t.vehicleId }?.let { x ->
                                add("Kendaraan: ${x.name}"); fuelText(t.km, x)?.let { add("Perkiraan BBM: $it") }
                            }
                            t.hr?.let { add("Detak jantung rata-rata $it bpm") }
                            if (foot) {
                                add("Pace bergerak: " + (knownMoving(t)?.let { "${pace(it, t.km)} /km" + if (t.imported) " (perkiraan dari rute)" else "" } ?: "tidak tersedia"))
                                val started = t.log.firstOrNull()?.time?.takeIf { it > 0 }
                                val elapsed = if (t.imported) t.sec * 1000 else started?.let { t.date - it }
                                add(if (elapsed != null) "Pace waktu berlalu: ${pace(elapsed, t.km)} /km" else "Pace durasi rekaman: ${pace(t.sec * 1000, t.km)} /km")
                            }
                            if (t.imported) {
                                add("Diimpor dari ${sourceName(t)} lewat Health Connect")
                                if (t.log.isNotEmpty()) add("Split, grafik, dan rolling dihitung dari titik rute")
                                when (t.routeState) {
                                    "tidak lengkap" -> add("Rute tidak lengkap; jarak tetap mengikuti data sumber")
                                    "tidak ada" -> add("Sumber tidak menyediakan rute")
                                    "kosong" -> add("Rute dari sumber kosong")
                                }
                            }
                        }
                        if (notes.isNotEmpty()) Item(Icons.Rounded.Info, "Rincian", "Waktu bergerak dan info lain", body = { notes.forEach { Text(it) } })
                        Item(Icons.Rounded.Description, "File GPX", "Rute perjalanan ini", last = true, actions = {
                            FilledTonalIconButton(onClick = { if (!shareGpx(c, t)) Toast.makeText(c, "Gagal membagikan GPX", Toast.LENGTH_LONG).show() }, shapes = IconButtonDefaults.shapes()) { Icon(Icons.Rounded.IosShare, "Bagikan GPX") }
                            FilledTonalIconButton(onClick = { save.launch(gpxName(t)) }, shapes = IconButtonDefaults.shapes()) { Icon(Icons.Rounded.Download, "Simpan GPX") }
                        })
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
            Row(Modifier.appear(3).navigationBarsPadding().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    SplitButtonLayout(
                        leadingButton = {
                            SplitButtonDefaults.LeadingButton(onClick = { sharing = true }, modifier = Modifier.width((LocalConfiguration.current.screenWidthDp - 156).dp).height(56.dp)) {
                                Icon(Icons.Rounded.IosShare, null); Spacer(Modifier.width(8.dp))
                                Text("Bagikan", style = MaterialTheme.typography.titleMediumEmphasized)
                            }
                        },
                        trailingButton = {
                            SplitButtonDefaults.TrailingButton(checked = menu, onCheckedChange = { menu = it }, modifier = Modifier.height(56.dp)) {
                                val turn by animateFloatAsState(if (menu) 180f else 0f, label = "turn")
                                Icon(Icons.Rounded.KeyboardArrowDown, "Lainnya", Modifier.graphicsLayer { rotationZ = turn })
                            }
                        },
                    )
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Hapus trip") }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = { menu = false; confirm = true })
                    }
                }
                FilledTonalIconButton(onClick = { form = true }, modifier = Modifier.size(56.dp), shapes = IconButtonDefaults.shapes()) { Icon(Icons.Rounded.Edit, "Ubah") }
            }
        }
        AnimatedVisibility(full, enter = fadeIn() + scaleIn(initialScale = .92f), exit = fadeOut() + scaleOut(targetScale = .92f)) {
            Map(line = t.pts, fit = t.pts, controls = true, modifier = Modifier.fillMaxSize())
        }
        FilledTonalIconButton(onClick = { if (full) full = false else close() }, modifier = Modifier.statusBarsPadding().padding(16.dp).size(52.dp), shapes = IconButtonDefaults.shapes()) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali")
        }
    }
    if (form) EditTrip(t, { form = false }, edit)
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        icon = { Icon(Icons.Rounded.Delete, null) },
        title = { BlurBehind(); Text("Hapus trip ini?") },
        confirmButton = { Button(onClick = { confirm = false; delete() }, shapes = ButtonDefaults.shapes()) { Text("Hapus") } },
        dismissButton = { TextButton(onClick = { confirm = false }, shapes = ButtonDefaults.shapes()) { Text("Batal") } },
    )
}

@Composable fun Garage(prefs: SharedPreferences, trips: List<Trip>, save: (List<Trip>) -> Boolean, edit: () -> Unit, back: () -> Unit) {
    val c = LocalContext.current
    var list by remember { mutableStateOf(Vehicles.load(c)) }
    var sel by rememberSaveable { mutableStateOf("") }
    var form by remember { mutableStateOf<Vehicle?>(null) }
    var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    var main by remember { mutableStateOf(Vehicles.default(c)?.id) }
    fun put(v: Vehicle) { Vehicles.put(c, v); list = Vehicles.load(c) }
    androidx.activity.compose.BackHandler(sel.isNotEmpty()) { sel = "" }
    // daftar tetap tergambar di belakang (posisi gulir aman); halaman detail tumbuh dari kartunya di atas daftar
    var shown by remember { mutableStateOf(sel) } // kendaraan yang halamannya masih tergambar
    val open = remember { androidx.compose.animation.core.Animatable(if (sel.isEmpty()) 0f else 1f) }
    val at = remember { Spots() }
    var from by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var fromIcon by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var toIcon by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    val flying by remember { derivedStateOf { shown.isNotEmpty() && fromIcon != null && toIcon != null && open.value < 1f } }
    LaunchedEffect(sel) {
        if (sel.isNotEmpty()) {
            shown = sel
            open.animateTo(1f, androidx.compose.animation.core.tween(500, easing = Expand))
        } else if (shown.isNotEmpty()) {
            val alive = list.any { it.id == shown && !it.deleted } // yang dihapus cukup memudar
            from = if (alive) at.rect(at.cards[shown]) else null
            fromIcon = if (alive) at.rect(at.icons[shown]) else null
            toIcon = at.rect(at.hero)
            open.animateTo(0f, androidx.compose.animation.core.tween(360, easing = Smooth)) // Expand melambat di ujung, kartu jadi menggantung
            shown = ""
        }
    }

    @Composable fun Content(v: Vehicle?) {
    Page(v?.name ?: "Garasi", v?.let { if (it.car) "Mobil" else "Motor" } ?: "Motor dan mobilmu", if (v == null) null else ({ sel = "" }), v == null) {
        if (v == null) {
            val active = list.filter { !it.deleted }
            if (active.isEmpty()) item {
                Column(Modifier.fillParentMaxHeight(.92f).fillMaxWidth().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
                    FunShape(160.dp) { Icon(Icons.Rounded.TwoWheeler, null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer) }
                    Text("Garasi masih kosong", style = MaterialTheme.typography.headlineSmallEmphasized)
                    Text("Tambah motor atau mobil buat pantau jarak dan bensinnya.", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    Button(onClick = { form = Vehicle("v${System.currentTimeMillis()}", false, "") }, shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(56.dp)) {
                        Icon(Icons.Rounded.TwoWheeler, null); Text("Tambah motor", Modifier.padding(start = 8.dp))
                    }
                    FilledTonalButton(onClick = { form = Vehicle("v${System.currentTimeMillis()}", true, "") }, shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.fillMaxWidth().height(56.dp)) {
                        Icon(Icons.Rounded.DirectionsCar, null); Text("Tambah mobil", Modifier.padding(start = 8.dp))
                    }
                    TextButton(onClick = edit) { Text("Ubah profil") }
                }
            } else {
                items(active.size, key = { active[it].id }) { i ->
                    val x = active[i]
                    VehicleCard(x, trips, x.id == main,
                        Modifier.onGloballyPositioned { at.cards[x.id] = it },
                        Modifier.onGloballyPositioned { at.icons[x.id] = it }.graphicsLayer { alpha = if (flying && shown == x.id) 0f else 1f },
                    ) {
                        if (shown.isEmpty()) {
                            from = at.rect(at.cards[x.id]); fromIcon = at.rect(at.icons[x.id]); toIcon = null
                            sel = x.id
                        }
                    }
                }
                item { Button(onClick = { form = Vehicle("v${System.currentTimeMillis()}", false, "") }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) { Text("Tambah kendaraan") } }
                item { TextButton(onClick = edit) { Text("Ubah profil") } }
            }
        } else {
            val own = trips.filter { it.type == 0 && it.vehicleId == v.id }.sortedByDescending { it.date }
            val km = own.sumOf { it.km }
            item {
                VehicleHero(v, "%.1f km".format(km), "${own.size} trip · ${clock(own.sumOf { it.sec })}",
                    Modifier.onGloballyPositioned { at.hero = it; if (sel.isNotEmpty()) toIcon = at.rect(it) }
                        .graphicsLayer { alpha = if (flying) 0f else 1f })
            }
            item {
                Tiles(listOfNotNull(Triple(Icons.Rounded.Route, "%.1f km".format(if (own.isEmpty()) 0.0 else km / own.size), "Rata-rata per trip"),
                    fuelText(km, v)?.let { Triple(Icons.Rounded.LocalGasStation, it, "BBM terpakai") },
                    (v.tank * v.kmpl).takeIf { it > 0 }?.let { Triple(Icons.Rounded.Straighten, "%.0f km".format(it), "Tangki penuh") },
                    remaining(v, trips)?.let { Triple(Icons.Rounded.Speed, "%.0f km".format(it), "Perkiraan sisa") }))
            }
            item {
                Column(Modifier.padding(top = 12.dp)) {
                    Button(onClick = { put(v.copy(filledAt = System.currentTimeMillis())) }, modifier = Modifier.fillMaxWidth()) { Text("Tangki baru diisi penuh") }
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val tight = PaddingValues(horizontal = 8.dp)
                        FilledTonalButton(onClick = { form = v }, modifier = Modifier.weight(1f), shapes = ButtonDefaults.shapes(), contentPadding = tight) { Text("Ubah", maxLines = 1) }
                        if (v.id != main) FilledTonalButton(onClick = {
                            Vehicles.setDefault(c, v.id); main = v.id
                            if (Ride.state == 0) { Ride.vehicleId = v.id; Ride.car = v.car }
                        }, modifier = Modifier.weight(1.4f), shapes = ButtonDefaults.shapes(), contentPadding = tight) { Text("Jadikan utama", maxLines = 1) }
                        OutlinedButton(enabled = Ride.state == 0 || Ride.vehicleId != v.id, onClick = {
                            confirm = "Hapus ${v.name}? Riwayat tetap disimpan." to {
                                put(v.copy(deleted = true)); main = Vehicles.default(c)?.id; sel = ""
                                if (Ride.vehicleId == v.id) Ride.vehicleId = ""
                            }
                        }, modifier = Modifier.weight(1f), shapes = ButtonDefaults.shapes(), contentPadding = tight) { Text("Hapus", maxLines = 1) }
                    }
                    val loose = trips.count { it.type == 0 && it.vehicleId.isEmpty() }
                    if (loose > 0) OutlinedButton(onClick = {
                        confirm = "Kaitkan $loose trip tanpa kendaraan ke ${v.name}?" to {
                            if (!save(trips.map { if (it.type == 0 && it.vehicleId.isEmpty()) it.copy(vehicleId = v.id) else it }))
                                Toast.makeText(c, "Gagal menyimpan", Toast.LENGTH_LONG).show()
                        }
                    }) { Text("Kaitkan $loose trip lama") }
                }
            }
            if (own.isNotEmpty()) item {
                Text("Riwayat trip", Modifier.padding(start = 8.dp, top = 16.dp, bottom = 8.dp), color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLargeEmphasized)
            }
            items(own.size) { i ->
                val top = if (i == 0) 24.dp else 6.dp; val low = if (i == own.lastIndex) 24.dp else 6.dp
                Surface(Modifier.fillMaxWidth().padding(bottom = 4.dp), shape = RoundedCornerShape(top, top, low, low),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Row(Modifier.padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Icon(Icons.Rounded.Route, null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("%.1f km".format(own[i].km), style = MaterialTheme.typography.titleMediumEmphasized)
                            Text("${date(own[i].date)} · ${clock(own[i].sec)}", style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
    }

    Box(Modifier.fillMaxSize().onGloballyPositioned { at.root = it }) {
        Box(if (sel.isNotEmpty()) Modifier.clearAndSetSemantics {} else Modifier) { Content(null) }
        list.find { it.id == shown }?.let { v ->
            val scheme = MaterialTheme.colorScheme
            Box(Modifier.fillMaxSize().reveal({ from }, { open.value },
                if (v.car) scheme.secondaryContainer else scheme.tertiaryContainer, scheme.surfaceContainer)) {
                // isi baru muncul setelah bingkai mulai membesar, dan hilang duluan saat menutup
                Box(Modifier.graphicsLayer { alpha = ((open.value - .3f) / .7f).coerceIn(0f, 1f) }) {
                    key(v.id) { Content(v) }
                }
            }
            val a = fromIcon; val b = toIcon
            if (flying && a != null && b != null) FlyingIcon(v.car, a, b) { open.value }
        }
    }
    form?.let { VehicleForm(it, trips.none { t -> t.vehicleId == it.id }, { form = null }) { new -> put(new); main = Vehicles.default(c)?.id; form = null } }
    confirm?.let { (text, run) ->
        AlertDialog(onDismissRequest = { confirm = null }, text = { Text(text) },
            confirmButton = { TextButton(onClick = { run(); confirm = null }) { Text("Ya") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Batal") } })
    }
}

/** Bagian atas detail kendaraan; [icon] menandai tempat mendarat ikon dari kartu. */
@Composable private fun VehicleHero(v: Vehicle, total: String, note: String, icon: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth().padding(bottom = 12.dp), shape = PanelShape, color = if (v.car) scheme.secondaryContainer else scheme.tertiaryContainer) {
        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(icon.size(112.dp), contentAlignment = Alignment.Center) {
                val cookie = MaterialShapes.Cookie9Sided.toShape()
                Box(Modifier.matchParentSize().graphicsLayer { rotationZ = 90f }.background(scheme.surface, cookie))
                Icon(if (v.car) Icons.Rounded.DirectionsCar else Icons.Rounded.TwoWheeler, null, Modifier.size(56.dp), tint = scheme.onSurface)
            }
            Text(total, style = MaterialTheme.typography.displayMediumEmphasized)
            Text(note)
        }
    }
}

private val Fuels = listOf("Pertalite", "Pertamax", "Solar")

@Composable private fun VehicleForm(v: Vehicle, canType: Boolean, close: () -> Unit, done: (Vehicle) -> Unit) {
    var car by remember { mutableStateOf(v.car) }
    fun num(d: Double) = if (d > 0) d.toString().removeSuffix(".0") else ""
    val f = remember { mutableStateListOf(v.name, v.brand, v.model, v.nick, v.fuel, num(v.tank), num(v.kmpl), num(v.price)) }
    var other by remember { mutableStateOf(v.fuel.isNotEmpty() && v.fuel !in Fuels) }
    fun n(i: Int) = f[i].replace(',', '.').toDoubleOrNull()?.takeIf { it >= 0 && it.isFinite() } ?: 0.0
    val scheme = MaterialTheme.colorScheme

    @Composable fun Input(i: Int, label: String, modifier: Modifier = Modifier.fillMaxWidth(), number: Boolean = false) =
        OutlinedTextField(f[i], { f[i] = it }, modifier, label = { Text(label, maxLines = 1) }, singleLine = true, shape = MaterialTheme.shapes.large,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                keyboardType = if (number) androidx.compose.ui.text.input.KeyboardType.Decimal else androidx.compose.ui.text.input.KeyboardType.Text))
    @Composable fun Group(title: String) = Text(title, Modifier.padding(top = 8.dp), color = scheme.primary, style = MaterialTheme.typography.titleMedium)

    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // pratinjau langsung
            Surface(Modifier.fillMaxWidth(), shape = PanelShape, color = if (car) scheme.secondaryContainer else scheme.tertiaryContainer) {
                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Icon(if (car) Icons.Rounded.DirectionsCar else Icons.Rounded.TwoWheeler, null, Modifier.size(40.dp))
                    Column {
                        Text(f[0].ifBlank { if (car) "Nama mobilmu" else "Nama motormu" }, style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1)
                        Text(listOf(f[1], f[2], f[3]).filter { it.isNotBlank() }.joinToString(" · ").ifEmpty { "Pratinjau" }, maxLines = 1)
                    }
                }
            }
            if (canType) Segments(listOf("Motor", "Mobil"), if (car) 1 else 0) { car = it == 1 }
            Group("Identitas")
            Input(0, "Nama")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Input(1, "Merek", Modifier.weight(1f))
                Input(2, "Model", Modifier.weight(1f))
            }
            Input(3, "Julukan / pelat (opsional)")
            Group("Bahan bakar")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Fuels.forEach { x ->
                    FilterChip(selected = !other && f[4] == x, onClick = { other = false; f[4] = if (f[4] == x) "" else x }, label = { Text(x) })
                }
                FilterChip(selected = other, onClick = { other = !other; f[4] = "" }, label = { Text("Lainnya") })
            }
            if (other) Input(4, "Jenis BBM")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Input(5, "Tangki (L)", Modifier.weight(1f), number = true)
                Input(6, "km/L", Modifier.weight(1f), number = true)
            }
            Input(7, "Harga per liter (opsional)", number = true)
        }
        Button(enabled = f[0].isNotBlank(), shapes = ButtonDefaults.shapes(),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp).heightIn(56.dp),
            onClick = { done(v.copy(car = car, name = f[0].trim(), brand = f[1], model = f[2], nick = f[3], fuel = f[4], tank = n(5), kmpl = n(6), price = n(7))) },
        ) { Text("Simpan", style = MaterialTheme.typography.titleMedium) }
    }
}

/** Grafik terhadap jarak; ketuk atau geser untuk melihat nilai. Nilai kosong memutus garis. */
@Composable private fun Chart(title: String, data: List<Pair<Double, Double?>>, invert: Boolean, label: (Double) -> String) {
    val values = data.mapNotNull { it.second }
    if (values.size < 2) { Text("$title: data tidak tersedia"); return }
    val lo = values.min(); val hi = values.max(); val end = data.last().first.coerceAtLeast(0.001)
    val color = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    var at by remember(data) { mutableStateOf<Double?>(null) }
    val mark = kotlin.math.ceil(end / 10).coerceAtLeast(1.0)
    val picked = at?.let { x -> data.minBy { kotlin.math.abs(it.first - x) } }
    Text("$title · ${label(lo)} sampai ${label(hi)}")
    Text(picked?.let { (km, v) -> "Km %.2f: ".format(km) + (v?.let(label) ?: "tidak ada data") } ?: "Ketuk grafik · garis tiap ${mark.toInt()} km",
        style = MaterialTheme.typography.labelMedium)
    Spacer(Modifier.fillMaxWidth().height(96.dp)
        .pointerInput(data) { detectTapGestures { at = it.x / size.width * end } }
        .pointerInput(data) { detectHorizontalDragGestures { change, _ -> at = change.position.x / size.width * end } }
        .drawWithCache {
            // jalur dibuat sekali per data/ukuran, maksimal ~300 titik
            val path = Path(); var gap = true
            val every = (data.size / 300).coerceAtLeast(1)
            data.forEachIndexed { i, (km, v) ->
                if (v == null) { gap = true; return@forEachIndexed }
                if (!gap && i % every != 0 && i != data.lastIndex) return@forEachIndexed
                val f = ((v - lo) / (hi - lo).coerceAtLeast(1.0)).toFloat()
                val x = (km / end).toFloat() * size.width
                val y = size.height * if (invert) f else 1 - f
                if (gap) path.moveTo(x, y) else path.lineTo(x, y)
                gap = false
            }
            val stroke = Stroke(2.dp.toPx(), cap = StrokeCap.Round)
            onDrawBehind {
                var k = mark
                while (k < end) { val x = (k / end).toFloat() * size.width; drawLine(grid, Offset(x, 0f), Offset(x, size.height)); k += mark }
                drawPath(path, color, style = stroke)
                at?.let { val x = (it / end).toFloat() * size.width; drawLine(color, Offset(x, 0f), Offset(x, size.height)) }
            }
        })
}

@Composable fun Trace(pts: List<GeoPoint>, modifier: Modifier) {
    val color = MaterialTheme.colorScheme.primary
    Spacer(modifier.drawWithCache {
        val path = Path()
        if (pts.size >= 2) {
            val every = (pts.size / 200).coerceAtLeast(1)
            val line = pts.filterIndexed { i, _ -> i % every == 0 || i == pts.lastIndex }
            val minX = line.minOf { it.longitude }; val maxY = line.maxOf { it.latitude }
            val w = line.maxOf { it.longitude } - minX; val h = maxY - line.minOf { it.latitude }
            val k = minOf(size.width / maxOf(w, 1e-6), size.height / maxOf(h, 1e-6)) * 0.9
            line.forEachIndexed { i, p ->
                val x = ((size.width - w * k) / 2 + (p.longitude - minX) * k).toFloat()
                val y = ((size.height - h * k) / 2 + (maxY - p.latitude) * k).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
        }
        val stroke = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        onDrawBehind { drawPath(path, color, style = stroke) }
    })
}

private fun shareGpx(c: Context, t: Trip) = runCatching {
    val f = File(c.cacheDir, "gpx").apply { mkdirs() }.resolve(gpxName(t))
    f.writeText(gpx(t))
    val uri = FileProvider.getUriForFile(c, "${c.packageName}.files", f)
    val i = Intent(Intent.ACTION_SEND).setType("application/gpx+xml").putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    i.clipData = ClipData.newRawUri("", uri)
    c.startActivity(Intent.createChooser(i, null))
}.isSuccess

@Composable private fun EditTrip(t: Trip, close: () -> Unit, save: (Trip) -> Boolean) {
    val c = LocalContext.current
    var title by rememberSaveable { mutableStateOf(t.title) }
    var desc by rememberSaveable { mutableStateOf(t.desc) }
    var shared by rememberSaveable { mutableStateOf(t.isPublic) }
    AlertDialog(onDismissRequest = close, title = { BlurBehind(); Text("Ubah aktivitas") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Judul") }, singleLine = true, shape = ControlShape)
                OutlinedTextField(desc, { desc = it }, label = { Text("Deskripsi") }, maxLines = 4, shape = ControlShape)
                Segments(listOf("Pribadi", "Publik"), if (shared) 1 else 0) { shared = it == 1 }
            }
        },
        confirmButton = { Button(onClick = {
            if (save(t.copy(title = title.trim(), desc = desc.trim(), isPublic = shared))) close()
            else Toast.makeText(c, "Gagal menyimpan", Toast.LENGTH_LONG).show()
        }, shapes = ButtonDefaults.shapes()) { Text("Simpan") } },
        dismissButton = { TextButton(onClick = close) { Text("Batal") } })
}
