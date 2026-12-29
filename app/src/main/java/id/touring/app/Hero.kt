package id.touring.app

import androidx.compose.animation.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Kartu minggu ini: garis rute hiasan dan batang km per hari; ketuk batang untuk melihat harinya. */
@Composable fun WeekHero(labels: List<String>, km: List<Double>, info: List<String>) {
    var pick by rememberSaveable { mutableIntStateOf(-1) }
    val scheme = MaterialTheme.colorScheme
    val max = km.max().coerceAtLeast(1.0)
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(36.dp), color = scheme.primaryContainer) {
        Box {
            Canvas(Modifier.align(Alignment.TopEnd).padding(20.dp).size(150.dp, 80.dp)) {
                val w = size.width; val h = size.height
                val path = Path().apply { moveTo(0f, h); cubicTo(w * .4f, h, w * .2f, h * .3f, w * .5f, h * .45f); cubicTo(w * .8f, h * .7f, w * .75f, 0f, w, 0f) }
                drawPath(path, scheme.primary.copy(alpha = .7f), style = Stroke(4.dp.toPx(), cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 10.dp.toPx()))))
                drawCircle(Color(0xFFFFB547), 8.dp.toPx(), Offset(w, 0f))
            }
            Column(Modifier.padding(20.dp)) {
                Text(if (pick < 0) "Minggu ini" else "Hari ${labels[pick]}", style = MaterialTheme.typography.titleMedium)
                Row {
                    AnimatedContent(pick, Modifier.alignByBaseline(), label = "km",
                        transitionSpec = { (slideInVertically { it / 2 } + fadeIn()) togetherWith fadeOut() }) { i ->
                        Text("%.1f".format(if (i < 0) km.sum() else km[i]), style = MaterialTheme.typography.displayLargeEmphasized)
                    }
                    Text(" km", Modifier.alignByBaseline(), style = MaterialTheme.typography.titleLarge)
                }
                Text(info[if (pick < 0) 7 else pick], style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.fillMaxWidth().padding(top = 8.dp).height(116.dp), verticalAlignment = Alignment.Bottom) {
                    km.forEachIndexed { i, v ->
                        val height by animateDpAsState(14.dp + 76.dp * (v / max).toFloat(), MaterialTheme.motionScheme.defaultSpatialSpec<Dp>(), label = "bar")
                        val on = pick == i || (pick < 0 && v > 0)
                        Column(Modifier.weight(1f).clickable(interactionSource = null, indication = null) { pick = if (pick == i) -1 else i },
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.width(30.dp).height(height).clip(CircleShape).background(if (on) scheme.primary else scheme.onPrimaryContainer.copy(alpha = .18f)))
                            Text(labels[i], style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

/** Tiga kategori setara, lalu aktivitas terbaru bergaya daftar tersegmen. */
@Composable fun HomeSummary(trips: List<Trip>, vehicles: List<Vehicle>, open: (Trip) -> Unit) =
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        val scheme = MaterialTheme.colorScheme
        val groups = remember(trips, vehicles) { trips.groupBy { group(it, vehicles) } }
        Row(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Triple("Olahraga", Sport.Lari.icon, scheme.primaryContainer), Triple("Motor", Sport.Touring.icon, scheme.tertiaryContainer),
                Triple("Mobil", Icons.Rounded.DirectionsCar, scheme.secondaryContainer)).forEachIndexed { i, (label, icon, color) ->
                val l = groups[i].orEmpty()
                Surface(Modifier.weight(1f), shape = ControlShape, color = color) {
                    Column(Modifier.padding(12.dp).animateContentSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(icon, null)
                        Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        Text("%.0f km".format(l.sumOf { it.km }), style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1)
                        Text(if (l.isEmpty()) "Belum ada" else "${l.size} sesi", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        Text(clock(l.sumOf { it.sec }), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }
            }
        }
        val recent = remember(trips) { trips.sortedByDescending { it.date }.take(3) }
        if (recent.isNotEmpty()) Text("Terbaru", Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.titleLargeEmphasized)
        recent.forEachIndexed { i, t ->
            val ms = if (t.moving > 0) t.moving else t.sec * 1000
            val rate = if (sport(t.type).foot) "${pace(ms, t.km)} /km" else "${if (ms > 0) (t.km * 3_600_000 / ms).toInt() else 0} km/jam"
            val date = java.text.DateFormat.getDateInstance().format(java.util.Date(t.date))
            SegmentedListItem(onClick = { Splash.from = "r"; open(t) }, modifier = Modifier.shared("r${t.date}"), shapes = ListItemDefaults.segmentedShapes(i, recent.size),
                leadingContent = { ShapeIcon(MaterialShapes.Cookie9Sided.toShape(), 48, listOf(scheme.primaryContainer, scheme.tertiaryContainer, scheme.secondaryContainer)[group(t, vehicles)]) {
                    Icon(if (group(t, vehicles) == 2) Icons.Rounded.DirectionsCar else sport(t.type).icon, null) } },
                supportingContent = { Text("${"%.1f".format(t.km)} km · ${clock(t.sec)} · $rate\n$date" +
                    (vehicles.find { it.id == t.vehicleId }?.let { " · ${it.name}" } ?: "")) },
                trailingContent = { if (t.pts.size > 1) Trace(t.pts, Modifier.size(48.dp)) },
            ) { Text(title(t, vehicles), style = MaterialTheme.typography.titleMedium) }
        }
    }
