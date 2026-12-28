package id.touring.app

import android.content.*
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
private fun average(t: Trip) = if (t.sec > 0) (t.km * 3600 / t.sec).toInt() else 0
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

@Composable fun Feed(prefs: SharedPreferences, trips: List<Trip>, open: (Trip) -> Unit, ride: () -> Unit, edit: () -> Unit) {
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var menu by rememberSaveable { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    fun within(days: Int) = trips.filter { it.date > now - days * 86_400_000L }
    val shown = when (filter) { 1 -> within(7); 2 -> within(30); else -> trips }
    val week = within(7)
    val weekKm = week.sumOf { it.km }
    val range = prefs.number("tank") * prefs.number("kmpl")
    val used = if (range > 0) (weekKm / range).toFloat() else 0f
    BackHandler(menu) { menu = false }

    Box(Modifier.fillMaxSize()) {
        Page("Halo, ${prefs.getString("name", "")}", prefs.getString("bike", "")!!) {
            item {
                Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge,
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
            if (shown.size > 1) item {
                val longest = shown.sortedByDescending { it.km }.take(6)
                Text("Paling jauh", Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.titleLargeEmphasized)
                key(longest.size) {
                    HorizontalMultiBrowseCarousel(state = rememberCarouselState { longest.size }, preferredItemWidth = 220.dp,
                        modifier = Modifier.fillMaxWidth().height(180.dp).padding(bottom = 16.dp), itemSpacing = 8.dp) { i ->
                        val t = longest[i]
                        Surface(onClick = { open(t) }, modifier = Modifier.fillMaxSize().maskClip(MaterialTheme.shapes.extraLarge),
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
                    supportingContent = { Text("${date(t.date)} · ${clock(t.sec)}") },
                ) { Text("%.1f km".format(t.km), style = MaterialTheme.typography.titleLargeEmphasized) }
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
    Surface(modifier, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.secondaryContainer) {
        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null)
            Text(value, style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable fun Detail(t: Trip, close: () -> Unit, delete: () -> Unit) {
    val c = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    BackHandler(onBack = close)
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        Box(Modifier.fillMaxWidth().weight(1f)) {
            Map(line = t.pts, fit = t.pts, modifier = Modifier.fillMaxSize())
            FilledIconButton(onClick = close, shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.statusBarsPadding().padding(12.dp).size(56.dp)) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali") }
        }
        Column(Modifier.navigationBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("%.1f km".format(t.km), style = MaterialTheme.typography.displayLargeEmphasized)
            Text(date(t.date))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Tile(Icons.Rounded.Schedule, clock(t.sec), "durasi", Modifier.weight(1f))
                Tile(Icons.Rounded.Speed, "${average(t)}", "rata-rata", Modifier.weight(1f))
                Tile(Icons.Rounded.Bolt, "${t.top}", "tertinggi", Modifier.weight(1f))
            }
            Box {
                SplitButtonLayout(
                    leadingButton = {
                        SplitButtonDefaults.LeadingButton(onClick = {
                            share(c, "Glimtour %.1f km, %s, rata-rata %d km/jam".format(t.km, clock(t.sec), average(t)))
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

@Composable fun Trace(pts: List<GeoPoint>, modifier: Modifier) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(modifier) {
        if (pts.size < 2) return@Canvas
        val minX = pts.minOf { it.longitude }; val maxY = pts.maxOf { it.latitude }
        val w = pts.maxOf { it.longitude } - minX; val h = maxY - pts.minOf { it.latitude }
        val k = minOf(size.width / maxOf(w, 1e-6), size.height / maxOf(h, 1e-6)) * 0.9
        val path = Path()
        pts.forEachIndexed { i, p ->
            val x = ((size.width - w * k) / 2 + (p.longitude - minX) * k).toFloat()
            val y = ((size.height - h * k) / 2 + (maxY - p.latitude) * k).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
