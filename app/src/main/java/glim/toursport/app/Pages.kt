package glim.toursport.app

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

private val indo = Locale("id", "ID")
private fun at(t: Trip) = Instant.ofEpochMilli(t.date).atZone(ZoneId.systemDefault())

/** Kartu besar di atas halaman: satu angka utama. */
@Composable fun Banner(label: String, value: String, note: String, icon: ImageVector, color: Color, compact: Boolean = false) =
    Surface(Modifier.fillMaxWidth(), shape = PanelShape, color = color) {
        Row(Modifier.padding(if (compact) 16.dp else 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleMedium)
                Text(value, style = if (compact) MaterialTheme.typography.displaySmallEmphasized else MaterialTheme.typography.displayMediumEmphasized, maxLines = 1)
                Text(note, style = MaterialTheme.typography.bodyMedium)
            }
            FunShape(if (compact) 64.dp else 88.dp) { Icon(icon, null, Modifier.size(if (compact) 32.dp else 40.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer) }
        }
    }

/** Kotak angka berpasangan, warna bergantian. */
@Composable fun Tiles(items: List<Triple<ImageVector, String, String>>, compact: Boolean = false) {
    val s = MaterialTheme.colorScheme
    val colors = listOf(s.primaryContainer, s.tertiaryContainer, s.secondaryContainer, s.surfaceContainerHighest)
    Column(Modifier.padding(top = if (compact) 0.dp else 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(2).forEachIndexed { row, pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEachIndexed { i, (icon, value, label) ->
                    Surface(Modifier.weight(1f), shape = ControlShape, color = colors[(row * 2 + i) % 4]) {
                        if (compact) Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(icon, null)
                            Column {
                                Text(value, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1)
                                Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                        }
                        else Column(Modifier.padding(16.dp)) {
                            Icon(icon, null)
                            Text(value, style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1)
                            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable fun HistoryPage(trips: List<Trip>, open: (Trip) -> Unit) {
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var kind by rememberSaveable { mutableIntStateOf(-1) }
    var from by rememberSaveable { mutableIntStateOf(0) }
    val c = LocalContext.current
    val vehicles = remember(trips) { Vehicles.load(c) }
    val shown = remember(trips, filter, kind, from) {
        val start = when (filter) { 1 -> since(7, System.currentTimeMillis()); 2 -> since(30, System.currentTimeMillis()); else -> 0L }
        trips.filter { it.date >= start && matches(it, kind, vehicles) && (from == 0 || category(it) == from) }.sortedByDescending { it.date }
    }
    val months = remember(shown) { shown.groupBy { YearMonth.from(at(it)) } }
    Page("Riwayat", "Semua perjalananmu") {
        item { Banner("Total ditempuh", "%.1f km".format(shown.sumOf { it.km }), "${shown.size} aktivitas · ${clock(shown.sumOf { it.sec })}",
            Icons.Rounded.Route, MaterialTheme.colorScheme.primaryContainer) }
        item { HistoryHeader(filter, kind, from, shown.size) { a, b, d -> filter = a; kind = b; from = d } }
        if (shown.size > 1) item {
            val longest = remember(shown) { shown.sortedByDescending { it.km }.take(6) }
            Text("Paling jauh", Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.titleLargeEmphasized)
            key(longest.size) {
                HorizontalMultiBrowseCarousel(state = rememberCarouselState { longest.size }, preferredItemWidth = 220.dp,
                    modifier = Modifier.fillMaxWidth().height(180.dp), itemSpacing = 8.dp) { i ->
                    val t = longest[i]
                    Surface(onClick = { open(t) }, modifier = Modifier.fillMaxSize().maskClip(PanelShape), color = MaterialTheme.colorScheme.tertiaryContainer) {
                        Box {
                            RouteMap(t.pts, Modifier.fillMaxSize())
                            // label km hanya muncul saat kartunya sudah penuh
                            val info = carouselItemDrawInfo
                            val full by remember(info) { derivedStateOf { info.maxSize > 0f && info.size >= info.maxSize * .9f } }
                            Box(Modifier.align(Alignment.BottomStart).graphicsLayer { translationX = info.maskRect.left }.padding(12.dp)) {
                                androidx.compose.animation.AnimatedVisibility(full,
                                    enter = androidx.compose.animation.EnterTransition.None,
                                    exit = androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.tween(190)) { 1 }) {
                                    Surface(Modifier.blurReplace(this), shape = CircleShape, color = MaterialTheme.colorScheme.tertiaryContainer) {
                                        Text("%.1f km".format(t.km), Modifier.padding(horizontal = 14.dp, vertical = 6.dp), style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (shown.isEmpty()) item {
            Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FunShape(140.dp) { Icon(Icons.Rounded.Route, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer) }
                Text("Belum ada trip", style = MaterialTheme.typography.headlineSmallEmphasized)
            }
        }
        months.forEach { (month, list) ->
            item(key = month.toString()) { Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy", indo)) + " · %.1f km".format(list.sumOf { it.km }),
                Modifier.padding(top = 16.dp, bottom = 8.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary) }
            itemsIndexed(list, key = { _, t -> t.date }) { i, t ->
                SegmentedListItem(onClick = { Splash.from = "h"; open(t) }, shapes = ListItemDefaults.segmentedShapes(i, list.size),
                    modifier = Modifier.animateItem().shared("h${t.date}").padding(bottom = ListItemDefaults.SegmentedGap),
                    leadingContent = { ShapeIcon(MaterialShapes.Cookie9Sided.toShape(), 56) { Trace(t.pts, Modifier.size(36.dp)) } },
                    supportingContent = { Text(title(t, vehicles) + " · " + at(t).format(DateTimeFormatter.ofPattern("d MMM, HH.mm", indo)) + " · " + clock(t.sec) +
                        if (t.imported) " · ${sourceName(t)}" else "") },
                ) { Text((if (t.title.isBlank()) "" else "${t.title} · ") + "%.1f km".format(t.km), Modifier.shared("km${t.date}"),
                    style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1) }
            }
        }
    }
}

@Composable fun StatsPage(trips: List<Trip>) {
    var days by rememberSaveable { mutableIntStateOf(7) }
    val vehicles = Vehicles.load(LocalContext.current)
    val now = System.currentTimeMillis()
    val shown = if (days == 0) trips else trips.filter { it.date >= since(days, now) && it.date <= now }
    val s = remember(trips, days) { stats(trips, now, days) }
    val months = (5 downTo 0).map { YearMonth.now().minusMonths(it.toLong()) }
    val perMonth = months.map { m -> trips.filter { YearMonth.from(at(it)) == m }.sumOf { it.km } }
    val peak = perMonth.max().coerceAtLeast(1.0)
    fun time(ms: Long?) = ms?.let { "${mmss(it)} /km" } ?: "--"
    val runs = if (s.runs > 0) listOf("Lari" to listOf("${s.runs} lari · %.1f km".format(s.runKm),
        "Pace rata-rata ${time(s.runPaceMs.takeIf { it > 0 })}", "Rolling 1 km terbaik ${time(s.rolling)}")) else emptyList()
    val cards = runs + sections(shown, vehicles)
    FixedPage("Statistik", "Perkembanganmu") {
        Segments(listOf("7 hari", "30 hari", "Semua"), listOf(7, 30, 0).indexOf(days)) { days = listOf(7, 30, 0)[it] }
        Banner("Jarak", "%.1f km".format(s.km), "${s.count} aktivitas · ${activeDays(shown)} hari aktif", Icons.Rounded.Insights, MaterialTheme.colorScheme.primaryContainer, compact = true)
        Tiles(listOf(Triple(Icons.Rounded.Timer, clock(s.sec), "Total durasi"),
            Triple(Icons.Rounded.Straighten, "%.1f km".format(shown.maxOfOrNull { it.km } ?: 0.0), "Trip terjauh"),
            Triple(Icons.Rounded.Speed, shown.maxOfOrNull { it.top }?.takeIf { it > 0 }?.let { "$it km/jam" } ?: "--", "Kecepatan puncak"),
            Triple(Icons.Rounded.Bolt, time(s.fastest), "KM tercepat (lari)")), compact = true)
        // sisa layar: grafik dan rincian, digeser ke samping
        val pager = rememberPagerState { cards.size + 1 }
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), pageSpacing = 8.dp) { page ->
            Surface(Modifier.fillMaxSize(), shape = PanelShape,
                color = if (page == 0) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.secondaryContainer) {
                Column(Modifier.padding(20.dp)) {
                    if (page == 0) {
                        Text("6 bulan terakhir (km)", style = MaterialTheme.typography.titleMedium)
                        Row(Modifier.fillMaxWidth().weight(1f).padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            months.forEachIndexed { i, m ->
                                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("%.0f".format(perMonth[i]), style = MaterialTheme.typography.labelSmall)
                                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                                        Box(Modifier.fillMaxWidth().fillMaxHeight((.1 + .9 * perMonth[i] / peak).toFloat()).clip(CircleShape)
                                            .background(if (i == 5) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant))
                                    }
                                    Text(m.format(DateTimeFormatter.ofPattern("MMM", indo)), style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    } else cards.getOrNull(page - 1)?.let { (name, lines) ->
                        Text(name, style = MaterialTheme.typography.titleMedium)
                        lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    }
                }
            }
        }
        if (cards.isNotEmpty()) Row(Modifier.align(Alignment.CenterHorizontally), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(cards.size + 1) { i ->
                Box(Modifier.size(if (pager.currentPage == i) 16.dp else 6.dp, 6.dp).clip(CircleShape)
                    .background(if (pager.currentPage == i) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant))
            }
        }
    }
}

/** Kartu kendaraan di Garasi, lengkap dengan sisa jarak tangki. */
@Composable fun VehicleCard(v: Vehicle, trips: List<Trip>, main: Boolean, card: Modifier, icon: Modifier, click: () -> Unit) {
    val own = trips.filter { it.type == 0 && it.vehicleId == v.id }
    val full = v.tank * v.kmpl
    val left = remaining(v, trips)
    Surface(onClick = click, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp).then(card), shape = PanelShape,
        color = if (v.car) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.tertiaryContainer) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(icon) { ShapeIcon(MaterialShapes.Cookie9Sided.toShape(), 64, MaterialTheme.colorScheme.surface) {
                    Icon(if (v.car) Icons.Rounded.DirectionsCar else Icons.Rounded.TwoWheeler, null, Modifier.size(32.dp)) } }
                Column(Modifier.weight(1f)) {
                    Text(v.name, style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1)
                    Text((if (v.car) "Mobil" else "Motor") + if (main) " · utama" else "")
                }
            }
            Text("%.1f km".format(own.sumOf { it.km }), style = MaterialTheme.typography.displaySmallEmphasized)
            Text("${own.size} trip" + (left?.let { " · sisa sekitar %.0f km".format(it) } ?: ""))
            val week = own.filter { it.date >= since(7, System.currentTimeMillis()) }.sumOf { it.km }
            if (week > 0) fuelText(week, v)?.let { Text("Perkiraan BBM 7 hari: $it") }
            if (left != null && full > 0) LinearWavyProgressIndicator(progress = { (left / full).toFloat().coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
        }
    }
}
