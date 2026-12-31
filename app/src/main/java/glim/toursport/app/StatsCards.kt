package glim.toursport.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private val dayNames = listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min")

class Category(val name: String, val icon: ImageVector, val trips: List<Trip>, val facts: List<Pair<String, String>>, val note: String? = null)

private fun perDay(t: List<Trip>) = DoubleArray(7).also { d -> t.forEach { d[at(it).dayOfWeek.value - 1] += it.km } }
private fun avg(t: List<Trip>): String {
    val ms = t.sumOf { if (it.moving > 0) it.moving else it.sec * 1000 }
    return if (ms > 0) "${(t.sumOf { it.km } * 3_600_000 / ms).toInt()}" else "--"
}
private fun top(t: List<Trip>) = t.maxOfOrNull { it.top }?.takeIf { it > 0 }?.toString() ?: "--"

fun categories(t: List<Trip>, v: List<Vehicle>): List<Category> {
    val out = mutableListOf<Category>()
    val run = t.filter { it.type == 1 || it.type == 5 }
    if (run.isNotEmpty()) {
        val km = run.sumOf { it.km }
        out.add(Category("Lari", Icons.Rounded.DirectionsRun, run, listOf("${run.size}" to "lari",
            (if (km > 0) mmss((run.sumOf { runMs(it) } / km).toLong()) else "--") to "pace /km",
            (run.mapNotNull { bestRolling(it.log) }.minOrNull()?.let { mmss(it) } ?: "--") to "1 km terbaik")))
    }
    val bike = t.filter { it.type == Sport.Sepeda.ordinal }
    if (bike.isNotEmpty()) out.add(Category("Sepeda", Icons.Rounded.DirectionsBike, bike,
        listOf("${bike.size}" to "aktivitas", avg(bike) to "rata km/j", top(bike) to "maks km/j")))
    val walk = t.filter { it.type == Sport.Jalan.ordinal || it.type == Sport.Hiking.ordinal }
    if (walk.isNotEmpty()) out.add(Category("Jalan & hiking", Icons.Rounded.Hiking, walk, listOf("${walk.size}" to "aktivitas",
        clock(walk.sumOf { it.sec }) to "durasi",
        (walk.mapNotNull { it.gain }.let { g -> if (g.isEmpty()) "--" else "${g.sum().toInt()} m" }) to "tanjakan")))
    listOf(1 to "Motor", 2 to "Mobil").forEach { (g, name) ->
        val l = t.filter { group(it, v) == g }
        if (l.isEmpty()) return@forEach
        val used = v.mapNotNull { car -> litres(l.filter { it.vehicleId == car.id }.sumOf { it.km }, car)?.takeIf { it > 0 }?.let { it to it * car.price } }
        val cost = used.sumOf { it.second }
        val fuel = if (used.isEmpty()) null else "Perkiraan BBM %.2f L".format(used.sumOf { it.first }) + if (cost > 0) " · Rp%,.0f".format(cost) else ""
        out.add(Category(name, if (g == 2) Icons.Rounded.DirectionsCar else Icons.Rounded.TwoWheeler, l,
            listOf("${l.size}" to "trip", avg(l) to "rata km/j", top(l) to "maks km/j"), fuel))
    }
    return out
}

@Composable private fun grow(key: Any): Float {
    val p = remember(key) { Animatable(0f) }
    LaunchedEffect(key) { p.animateTo(1f, tween(700, 80, FastOutSlowInEasing)) }
    return p.value
}

@Composable private fun Fact(value: String, label: String, modifier: Modifier) {
    Surface(modifier, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(horizontal = 6.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Angka penting di atas, grafik jarak per hari mengisi sisa kartu. */
@Composable fun CategoryCard(g: Category) {
    val scheme = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxSize().padding(16.dp)) {
        val tall = maxHeight >= 200.dp
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(g.icon, null)
                Text(g.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("%.1f km".format(g.trips.sumOf { it.km }), style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { g.facts.forEach { Fact(it.first, it.second, Modifier.weight(1f)) } }
            if (tall) {
                val days = remember(g.trips) { perDay(g.trips) }
                val peak = days.max().coerceAtLeast(.1)
                val p = grow(g.trips)
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    days.forEachIndexed { i, km ->
                        Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (km > 0) "%.0f".format(km) else "", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                                Box(Modifier.fillMaxWidth().fillMaxHeight((.08 + .92 * km / peak * p).toFloat()).clip(CircleShape)
                                    .background(if (km == peak) scheme.primary else scheme.outlineVariant))
                            }
                            Text(dayNames[i], style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                    }
                }
                if (g.note != null) Text(g.note, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Sebaran aktivitas sebagai donat, plus rata-rata dan hari favorit. */
@Composable fun SpreadCard(t: List<Trip>, v: List<Vehicle>) {
    val scheme = MaterialTheme.colorScheme
    val colors = listOf(scheme.primary, scheme.tertiary, scheme.outline, scheme.inversePrimary, scheme.secondary)
    val parts = remember(t, v) { t.groupBy { title(it, v) }.toList().sortedByDescending { it.second.size } }
    val days = remember(t) { IntArray(7).also { d -> t.forEach { d[at(it).dayOfWeek.value - 1]++ } } }
    val p = grow(t)
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Sebaran aktivitas", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val thick = 18.dp.toPx()
                    val d = (size.minDimension - thick).coerceAtLeast(0f)
                    val corner = Offset((size.width - d) / 2, (size.height - d) / 2)
                    var from = -90f
                    parts.forEachIndexed { i, part ->
                        val sweep = 360f * part.second.size / t.size
                        val gap = if (parts.size > 1) 4f else 0f
                        drawArc(colors[i % colors.size], from, (sweep - gap).coerceAtLeast(1f) * p, false, corner, Size(d, d), style = Stroke(thick))
                        from += sweep
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${t.size}", style = MaterialTheme.typography.headlineMediumEmphasized)
                    Text("aktivitas", style = MaterialTheme.typography.labelSmall)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                parts.take(5).forEachIndexed { i, (name, l) ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.padding(top = 4.dp).size(10.dp).clip(CircleShape).background(colors[i % colors.size]))
                        Column {
                            Text(name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${l.size * 100 / t.size}%% · %.1f km".format(l.sumOf { it.km }), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Fact("%.1f km".format(t.sumOf { it.km } / t.size), "rata-rata per aktivitas", Modifier.weight(1f))
            Fact(dayNames[days.indices.maxBy { days[it] }], "hari paling rajin", Modifier.weight(1f))
        }
    }
}
