package glim.toursport.app

import androidx.compose.animation.*
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.Canvas
import kotlinx.coroutines.delay
import kotlin.math.abs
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
import androidx.compose.ui.graphics.StrokeCap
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

/** 0→1 memantul, bergiliran per [i]; diulang saat [key] berubah. */
@Composable private fun rise(key: Any, i: Int = 0): Float {
    val p = remember(key) { Animatable(0f) }
    LaunchedEffect(key) { delay(80L + i * 55); p.animateTo(1f, spring(.6f, 220f)) }
    return p.value
}

/** Teks yang bergulir saat nilainya ganti. */
@Composable private fun Roll(text: String, style: TextStyle) = AnimatedContent(text, label = "roll",
    transitionSpec = { (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut()) }) { Text(it, style = style, maxLines = 1) }

@Composable private fun Fact(value: String, label: String, modifier: Modifier, color: Color = MaterialTheme.colorScheme.surfaceContainerHighest, shape: Shape = ControlShape) {
    Surface(modifier, shape = shape, color = color) {
        Column(Modifier.padding(horizontal = 6.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

/** Grafik pil: bisa diketuk, pil terpilih diberi bintang berputar. */
@Composable private fun Pills(values: List<Double>, labels: List<String>, selected: Int, modifier: Modifier, pick: (Int) -> Unit) {
    val s = MaterialTheme.colorScheme
    val peak = values.max().coerceAtLeast(.1)
    val spin by rememberInfiniteTransition(label = "star").animateFloat(0f, 360f, infiniteRepeatable(tween(8000, easing = LinearEasing)), label = "spin")
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        values.forEachIndexed { i, v ->
            val on = i == selected
            val p = rise(values, i)
            val fill by animateColorAsState(if (on) s.primary else s.primaryContainer, label = "fill")
            Column(Modifier.weight(1f).fillMaxHeight().clip(CircleShape).clickable { pick(i) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (v > 0) "%.0f".format(v) else "", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                Box(Modifier.weight(1f).fillMaxWidth().clip(CircleShape).background(s.surfaceContainerHighest), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.fillMaxWidth().fillMaxHeight((.12 + .88 * v / peak * p).toFloat().coerceIn(0f, 1f)).clip(CircleShape).background(fill), contentAlignment = Alignment.TopCenter) {
                        if (on) Box(Modifier.padding(top = 4.dp).size(14.dp).graphicsLayer { rotationZ = spin }.clip(MaterialShapes.Sunny.toShape()).background(s.onPrimary))
                    }
                }
                Text(labels[i], style = if (on) MaterialTheme.typography.labelMediumEmphasized else MaterialTheme.typography.labelSmall,
                    color = if (on) s.primary else s.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

@Composable fun MonthsCard(labels: List<String>, km: List<Double>) {
    val s = MaterialTheme.colorScheme
    var pick by rememberSaveable { mutableIntStateOf(km.lastIndex) }
    BoxWithConstraints(Modifier.fillMaxSize().padding(16.dp)) {
        val tall = maxHeight >= 220.dp
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("6 bulan terakhir", style = MaterialTheme.typography.titleMedium)
                    Roll("%.1f km".format(km[pick]), MaterialTheme.typography.headlineSmallEmphasized)
                }
                val before = km.getOrNull(pick - 1) ?: 0.0
                if (before > 0) {
                    val change = ((km[pick] / before - 1) * 100).toInt()
                    Surface(shape = CircleShape, color = if (change >= 0) s.secondaryContainer else s.tertiaryContainer) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(if (change >= 0) Icons.Rounded.TrendingUp else Icons.Rounded.TrendingDown, "dibanding bulan sebelumnya", Modifier.size(18.dp))
                            Text("${abs(change)}%", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
            Pills(km, labels, pick, Modifier.weight(1f).fillMaxWidth()) { pick = it }
            if (tall) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Fact("%.1f km".format(km.sum()), "total", Modifier.weight(1f), s.primaryContainer, RoundedCornerShape(24.dp, 8.dp, 8.dp, 24.dp))
                Fact("%.1f km".format(km.average()), "rata-rata per bulan", Modifier.weight(1f), s.tertiaryContainer, RoundedCornerShape(8.dp, 24.dp, 24.dp, 8.dp))
            }
        }
    }
}

/** Angka penting di atas, grafik jarak per hari mengisi sisa kartu. */
@Composable fun CategoryCard(g: Category) {
    val s = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxSize().padding(16.dp)) {
        val tall = maxHeight >= 200.dp
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ShapeIcon(MaterialShapes.Cookie9Sided.toShape(), 40, s.primaryContainer) { Icon(g.icon, null, tint = s.onPrimaryContainer) }
                Text(g.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("%.1f km".format(g.trips.sumOf { it.km }), style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1)
            }
            val colors = listOf(s.primaryContainer, s.secondaryContainer, s.tertiaryContainer)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                g.facts.forEachIndexed { i, f -> Fact(f.first, f.second, Modifier.weight(1f), colors[i % 3],
                    RoundedCornerShape(if (i == 0) 24.dp else 8.dp, if (i == g.facts.lastIndex) 24.dp else 8.dp, if (i == g.facts.lastIndex) 24.dp else 8.dp, if (i == 0) 24.dp else 8.dp)) }
            }
            if (tall) {
                val days = remember(g.trips) { perDay(g.trips).toList() }
                var pick by remember(days) { mutableIntStateOf(days.indices.maxBy { days[it] }) }
                Pills(days, dayNames, pick, Modifier.weight(1f).fillMaxWidth()) { pick = it }
                Text(g.note ?: "${dayNames[pick]} · %.1f km".format(days[pick]), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Sebaran aktivitas: donat dan legenda yang bisa diketuk. */
@Composable fun SpreadCard(t: List<Trip>, v: List<Vehicle>) {
    val s = MaterialTheme.colorScheme
    val colors = listOf(s.primary, s.tertiary, s.outline, s.inversePrimary, s.secondary)
    val parts = remember(t, v) { t.groupBy { title(it, v) }.toList().sortedByDescending { it.second.size } }
    val days = remember(t) { IntArray(7).also { d -> t.forEach { d[at(it).dayOfWeek.value - 1]++ } } }
    var pick by remember(parts) { mutableIntStateOf(-1) }
    val p = rise(parts)
    val widths = parts.indices.map { animateDpAsState(if (it == pick) 24.dp else 16.dp, spring(.5f, 300f), label = "arc").value }
    BoxWithConstraints(Modifier.fillMaxSize().padding(16.dp)) {
        val tall = maxHeight >= 220.dp
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Sebaran aktivitas", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.weight(1f).fillMaxHeight().clickable(interactionSource = null, indication = null) { pick = -1 }, contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val d = (size.minDimension - 24.dp.toPx()).coerceAtLeast(0f)
                        val corner = Offset((size.width - d) / 2, (size.height - d) / 2)
                        val q = p.coerceIn(0f, 1f)
                        var from = -180f + 90f * q
                        parts.forEachIndexed { i, part ->
                            val thick = widths[i].toPx()
                            val gap = if (parts.size == 1) 0f else Math.toDegrees((thick / (d / 2).coerceAtLeast(1f)).toDouble()).toFloat() + 3f
                            val sweep = 360f * part.second.size / t.size * q
                            drawArc(colors[i % colors.size], from + gap / 2, (sweep - gap).coerceAtLeast(.1f), false, corner, Size(d, d),
                                style = Stroke(thick, cap = if (parts.size == 1) StrokeCap.Butt else StrokeCap.Round))
                            from += sweep
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val n = parts.getOrNull(pick)?.second?.size
                        Roll("${n ?: t.size}", MaterialTheme.typography.headlineMediumEmphasized)
                        Text(if (n == null) "aktivitas" else "${n * 100 / t.size}%", style = MaterialTheme.typography.labelSmall)
                    }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    parts.forEachIndexed { i, (name, l) ->
                        val r = rise(parts, i + 1)
                        val back by animateColorAsState(if (i == pick) s.secondaryContainer else s.surfaceContainerHighest, label = "legend")
                        Surface(onClick = { pick = if (pick == i) -1 else i }, shape = CircleShape, color = back,
                            modifier = Modifier.fillMaxWidth().graphicsLayer { translationX = (1 - r) * 48.dp.toPx(); alpha = r.coerceIn(0f, 1f) }) {
                            Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(Modifier.size(12.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(colors[i % colors.size]))
                                Column {
                                    Text(name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("%.1f km".format(l.sumOf { it.km }), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
            if (tall) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Fact("%.1f km".format(t.sumOf { it.km } / t.size), "rata-rata per aktivitas", Modifier.weight(1f), s.primaryContainer, RoundedCornerShape(24.dp, 8.dp, 8.dp, 24.dp))
                Fact(dayNames[days.indices.maxBy { days[it] }], "hari paling rajin", Modifier.weight(1f), s.tertiaryContainer, RoundedCornerShape(8.dp, 24.dp, 24.dp, 8.dp))
            }
        }
    }
}
