package id.touring.app

import android.content.*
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
import androidx.compose.ui.unit.dp
import org.osmdroid.util.GeoPoint
import java.text.DateFormat
import java.util.Date

private fun date(t: Long) = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(t))
private fun average(t: Trip) = (if (t.moving > 0) t.moving else t.sec * 1000).let { if (it > 0) (t.km * 3_600_000 / it).toInt() else 0 }
private fun share(c: Context, text: String) =
    c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))

/** Halaman dengan judul besar yang mengecil saat digulir. */
@Composable fun Page(title: String, subtitle: String, content: LazyListScope.() -> Unit) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val bg = MaterialTheme.colorScheme.surfaceContainer
    Scaffold(
        Modifier.nestedScroll(scroll.nestedScrollConnection), containerColor = bg,
        topBar = {
            LargeFlexibleTopAppBar(title = { Text(title) }, subtitle = { Text(subtitle) }, scrollBehavior = scroll,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = bg, scrolledContainerColor = bg))
        },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp, top = pad.calculateTopPadding(), bottom = pad.calculateBottomPadding() + 160.dp), content = content)
    }
}

@Composable fun Feed(prefs: SharedPreferences, trips: List<Trip>, open: (Trip) -> Unit, ride: () -> Unit, edit: () -> Unit, sync: @Composable () -> Unit) {
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var menu by rememberSaveable { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    fun within(days: Int) = trips.filter { it.date > now - days * 86_400_000L }
    var kind by rememberSaveable { mutableIntStateOf(-1) }
    var from by rememberSaveable { mutableIntStateOf(0) }
    val shown = (when (filter) { 1 -> within(7); 2 -> within(30); else -> trips }).filter { (kind < 0 || it.type == kind) && (from == 0 || category(it) == from) }
    val week = within(7).filter { it.type == 0 }
    val weekKm = week.sumOf { it.km }
    val range = prefs.number("tank") * prefs.number("kmpl")
    val used = if (range > 0) (weekKm / range).toFloat() else 0f
    BackHandler(menu) { menu = false }

    Box(Modifier.fillMaxSize()) {
        Page("Halo, ${prefs.getString("name", "")}", prefs.getString("bike", "")!!) {
            item {
                Card(Modifier.fillMaxWidth(), shape = PanelShape,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("7 hari terakhir", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            Glim(Pose.Ride, 72.dp, moving = weekKm > 0)
                        }
                        Text("%.1f km".format(weekKm), style = MaterialTheme.typography.displayLargeEmphasized)
                        LinearWavyProgressIndicator(progress = { used.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                        Text("${week.size} trip, setara ${(used * 100).toInt()}% dari satu tangki")
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                    listOf("Semua", "7 hari", "30 hari").forEachIndexed { i, label ->
                        ToggleButton(checked = filter == i, onCheckedChange = { filter = i }, modifier = Modifier.weight(1f),
                            shapes = when (i) {
                                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                2 -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                            }) { Text(label) }
                    }
                }
            }
            item {
                Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Semua jenis", "Touring", "Lari").forEachIndexed { i, n -> FilterChip(kind == i - 1, { kind = i - 1 }, { Text(n) }, shape = ControlShape) }
                }
            }
            item { sync() }
            item { Dashboard(trips) }
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Semua sumber", "Glimtour", "Mi Fitness", "Lainnya").forEachIndexed { i, n -> FilterChip(from == i, { from = i }, { Text(n) }, shape = ControlShape) }
                }
            }
            if (shown.size > 1) item {
                val longest = shown.sortedByDescending { it.km }.take(6)
                Text("Paling jauh", Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.titleLargeEmphasized)
                key(longest.size) {
                    HorizontalMultiBrowseCarousel(state = rememberCarouselState { longest.size }, preferredItemWidth = 220.dp,
                        modifier = Modifier.fillMaxWidth().height(180.dp).padding(bottom = 16.dp), itemSpacing = 8.dp) { i ->
                        val t = longest[i]
                        Surface(onClick = { open(t) }, modifier = Modifier.fillMaxSize().maskClip(PanelShape),
                            color = MaterialTheme.colorScheme.tertiaryContainer) {
                            Column(Modifier.padding(16.dp)) {
                                Trace(t.pts, Modifier.fillMaxWidth().weight(1f))
                                Text("%.1f km".format(t.km), style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1)
                            }
                        }
                    }
                }
            }
            if (shown.isEmpty()) item {
                Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Glim(Pose.Wave, 160.dp)
                    Text("Belum ada trip", style = MaterialTheme.typography.headlineSmallEmphasized)
                }
            }
            itemsIndexed(shown, key = { _, t -> t.date }) { i, t ->
                SegmentedListItem(
                    onClick = { open(t) }, shapes = ListItemDefaults.segmentedShapes(i, shown.size),
                    modifier = Modifier.padding(bottom = ListItemDefaults.SegmentedGap),
                    leadingContent = { ShapeIcon(MaterialShapes.Cookie9Sided.toShape(), 56) { Trace(t.pts, Modifier.size(36.dp)) } },
                    supportingContent = { Text("${if (t.type == 1) "Lari ${pace(runMs(t), t.km)}/km" else "Touring"}${if (t.imported) " · ${sourceName(t)}" else ""} · ${date(t.date)} · ${clock(t.sec)}") },
                ) { Text((if (t.title.isBlank()) "" else "${t.title} · ") + "%.1f km".format(t.km), style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1) }
            }
        }
        FloatingActionButtonMenu(
            expanded = menu, modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(bottom = 76.dp),
            button = {
                ToggleFloatingActionButton(checked = menu, onCheckedChange = { menu = it }) {
                    val icon by remember { derivedStateOf { if (checkedProgress > 0.5f) Icons.Rounded.Close else Icons.Rounded.Add } }
                    Icon(rememberVectorPainter(icon), "Menu", Modifier.animateIcon({ checkedProgress }))
                }
            },
        ) {
            FloatingActionButtonMenuItem(onClick = { menu = false; ride() }, icon = { Icon(Icons.Rounded.PlayArrow, null) }, text = { Text("Mulai trip") })
            FloatingActionButtonMenuItem(onClick = { menu = false; edit() }, icon = { Icon(Icons.Rounded.Edit, null) }, text = { Text("Ubah data motor") })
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

@Composable fun Detail(t: Trip, close: () -> Unit, edit: (Trip) -> Boolean, delete: () -> Unit) {
    var form by rememberSaveable { mutableStateOf(false) }
    val c = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    BackHandler(onBack = close)
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/gpx+xml")) { uri ->
        if (uri != null) runCatching { c.contentResolver.openOutputStream(uri)!!.use { it.write(gpx(t).toByteArray()) } }
            .onFailure { Toast.makeText(c, "Gagal menyimpan GPX", Toast.LENGTH_LONG).show() }
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        Box(Modifier.fillMaxWidth().weight(1f)) {
            Map(line = t.pts, fit = t.pts, modifier = Modifier.fillMaxSize())
            FilledIconButton(onClick = close, shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.statusBarsPadding().padding(12.dp).size(56.dp)) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali") }
        }
        Column(Modifier.weight(1.4f).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("%.1f km".format(t.km), style = MaterialTheme.typography.displayLargeEmphasized)
            if (t.title.isNotBlank()) Text(t.title, style = MaterialTheme.typography.headlineSmallEmphasized)
            if (t.desc.isNotBlank()) Text(t.desc)
            Text(date(t.date) + if (t.isPublic) " · Publik" else " · Pribadi")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Tile(Icons.Rounded.Schedule, clock(t.sec), "durasi", Modifier.weight(1f))
                Tile(Icons.Rounded.Speed, if (t.type == 1) pace(runMs(t), t.km) else "${average(t)}", if (t.type != 1) "rata-rata" else if (knownMoving(t) != null) "pace gerak" else "pace durasi", Modifier.weight(1f))
                if (t.type == 1) Tile(Icons.Rounded.Bolt, splits(t.log).minOrNull()?.let { mmss(it) } ?: "--:--", "KM tercepat", Modifier.weight(1f))
                else Tile(Icons.Rounded.Bolt, "${t.top}", "tertinggi", Modifier.weight(1f))
            }
            val movingSec = (if (t.type == 1) runMs(t) else t.moving) / 1000
            if (t.moving >= 0) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Tile(Icons.Rounded.PlayArrow, clock(movingSec), "bergerak", Modifier.weight(1f))
                Tile(Icons.Rounded.Pause, clock((t.sec - movingSec).coerceAtLeast(0)), "berhenti", Modifier.weight(1f))
            }
            val still = if (t.type == 1) GpsFilter.RUN_STILL else GpsFilter.STILL
            if (t.imported) Text("Diimpor dari ${sourceName(t)} lewat Health Connect")
            t.hr?.let { Text("Detak jantung rata-rata $it bpm") }
            if (t.type == 1) {
                val started = t.log.firstOrNull()?.time?.takeIf { it > 0 }
                val elapsed = if (t.imported) t.sec * 1000 else started?.let { t.date - it }
                Text("Pace rata-rata (bergerak): " + (knownMoving(t)?.let { "${pace(it, t.km)} /km" + if (t.imported) " (perkiraan dari rute)" else "" } ?: "waktu bergerak tidak tersedia"))
                Text(if (elapsed != null) "Pace rata-rata (waktu berlalu): ${pace(elapsed, t.km)} /km" else "Pace dari durasi rekaman: ${pace(t.sec * 1000, t.km)} /km")
                if (t.imported && t.log.isNotEmpty()) Text("Split, grafik, dan rolling dihitung dari titik rute")
            }
            if (t.imported) when (t.routeState) {
                "izin", "" -> if (t.pts.isEmpty()) RouteButton(t, edit)
                "tidak lengkap" -> Text("Rute tidak lengkap; jarak tetap mengikuti data sumber")
                "tidak ada" -> Text("Sumber tidak menyediakan rute")
                "kosong" -> Text("Rute dari sumber kosong")
            }
            val series = remember(t.log) { paceSeries(t.log, still) }
            if (t.type == 1) {
                val laps = remember(t.log) { splits(t.log) }
                val best = remember(t.log) { bestRolling(t.log) }
                Text("Rolling 1 km terbaik: " + (best?.let { "${mmss(it)} /km" } ?: "data belum cukup"))
                Chart("Pace per jarak (atas = cepat)", series, true) { "${mmss(it.toLong())} /km" }
                laps.forEachIndexed { i, ms -> Row(Modifier.fillMaxWidth()) {
                    Text("Km ${i + 1}", Modifier.weight(1f)); Text(mmss(ms) + if (ms == laps.min()) " · tercepat" else "") }
                    LinearProgressIndicator(progress = { (laps.min().toFloat() / ms.coerceAtLeast(1)).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth()) }
            } else Chart("Kecepatan per jarak", series.map { (km, v) -> km to v?.let { 3_600_000 / it } }, false) { "${it.toInt()} km/jam" }
            t.gain?.let { Text("Tanjakan ${it.toInt()} m") }
            Chart("Elevasi", t.log.map { it.km to it.alt }, false) { "${it.toInt()} m" }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { form = true }, shape = ControlShape) { Text("Ubah") }
                OutlinedButton(onClick = { if (!shareGpx(c, t)) Toast.makeText(c, "Gagal membagikan GPX", Toast.LENGTH_LONG).show() }, shape = ControlShape) { Text("Bagikan GPX") }
                OutlinedButton(onClick = { save.launch(gpxName(t)) }, shape = ControlShape) { Text("Simpan GPX") }
            }
            if (form) EditTrip(t, { form = false }, edit)
            Box {
                SplitButtonLayout(
                    leadingButton = {
                        SplitButtonDefaults.LeadingButton(onClick = {
                            share(c, shareText(t.type, t.km, t.sec, if (t.type == 1) knownMoving(t) ?: 0 else t.moving))
                        }) {
                            Icon(Icons.Rounded.Share, null, Modifier.size(SplitButtonDefaults.LeadingIconSize))
                            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                            Text("Bagikan")
                        }
                    },
                    trailingButton = {
                        SplitButtonDefaults.TrailingButton(checked = menu, onCheckedChange = { menu = it }) {
                            val turn by animateFloatAsState(if (menu) 180f else 0f, label = "turn")
                            Icon(Icons.Rounded.KeyboardArrowDown, "Lainnya",
                                Modifier.size(SplitButtonDefaults.TrailingIconSize).graphicsLayer { rotationZ = turn })
                        }
                    },
                )
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Hapus trip") }, leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                        onClick = { menu = false; confirm = true })
                }
            }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        icon = { Glim(Pose.Wave, 80.dp) },
        title = { Text("Hapus trip ini?") },
        confirmButton = { Button(onClick = { confirm = false; delete() }, shapes = ButtonDefaults.shapes()) { Text("Hapus") } },
        dismissButton = { TextButton(onClick = { confirm = false }, shapes = ButtonDefaults.shapes()) { Text("Batal") } },
    )
}

@Composable fun Garage(prefs: SharedPreferences, trips: List<Trip>, edit: () -> Unit) {
    val c = LocalContext.current
    val bike = prefs.getString("bike", "")!!
    val range = prefs.number("tank") * prefs.number("kmpl")
    val total = trips.sumOf { it.km }
    val rows = listOf(
        Triple(Icons.Rounded.LocalGasStation, "%.0f km".format(range), "perkiraan jarak tangki penuh"),
        Triple(Icons.Rounded.Route, "%.1f km".format(total), "total jarak"),
        Triple(Icons.Rounded.Flag, "${trips.size}", "jumlah trip"),
        Triple(Icons.Rounded.Speed, "${trips.maxOfOrNull { it.top } ?: 0} km/jam", "kecepatan tertinggi"),
    )
    Page("Garasi", prefs.getString("name", "")!!) {
        item {
            Column(Modifier.fillMaxWidth().padding(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Glim(Pose.Fuel, 180.dp)
                Text(bike, style = MaterialTheme.typography.headlineMediumEmphasized)
            }
        }
        itemsIndexed(rows) { i, (icon, value, label) ->
            SegmentedListItem(
                onClick = {}, shapes = ListItemDefaults.segmentedShapes(i, rows.size),
                modifier = Modifier.padding(bottom = ListItemDefaults.SegmentedGap),
                leadingContent = { Icon(icon, null) }, supportingContent = { Text(label) },
            ) { Text(value, style = MaterialTheme.typography.titleLargeEmphasized) }
        }
        item {
            ButtonGroup(overflowIndicator = { ButtonGroupDefaults.OverflowIndicator(it) }, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                clickableItem(onClick = edit, label = "Ubah data", weight = 1f)
                clickableItem(onClick = { share(c, "$bike: " + "%.1f km dalam %d trip".format(total, trips.size)) }, label = "Bagikan", weight = 1f)
            }
        }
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
    AlertDialog(onDismissRequest = close, title = { Text("Ubah aktivitas") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Judul") }, singleLine = true, shape = ControlShape)
                OutlinedTextField(desc, { desc = it }, label = { Text("Deskripsi") }, maxLines = 4, shape = ControlShape)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(!shared, { shared = false }, { Text("Pribadi") }, shape = ControlShape)
                    FilterChip(shared, { shared = true }, { Text("Publik") }, shape = ControlShape)
                }
            }
        },
        confirmButton = { Button(onClick = {
            if (save(t.copy(title = title.trim(), desc = desc.trim(), isPublic = shared))) close()
            else Toast.makeText(c, "Gagal menyimpan", Toast.LENGTH_LONG).show()
        }, shape = ControlShape) { Text("Simpan") } },
        dismissButton = { TextButton(onClick = close) { Text("Batal") } })
}
