package glim.toursport.app

import androidx.compose.animation.*
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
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

/** Kartu minggu ini: jejak rute terakhir dan batang km per hari; ketuk batang untuk melihat harinya. */
@Composable fun WeekHero(labels: List<String>, km: List<Double>, info: List<String>, route: Trip?, caption: String, tight: Boolean, open: (Trip) -> Unit, ride: () -> Unit) {
    var pick by rememberSaveable { mutableIntStateOf(-1) }
    val scheme = MaterialTheme.colorScheme
    val max = km.max().coerceAtLeast(1.0)
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(36.dp), color = scheme.primaryContainer) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(if (pick < 0) "Minggu ini" else "Hari ${labels[pick]}", style = MaterialTheme.typography.titleMedium)
                    Row {
                        AnimatedContent(pick, Modifier.alignByBaseline(), label = "km",
                            transitionSpec = { (slideInVertically { it / 2 } + fadeIn()) togetherWith fadeOut() }) { i ->
                            Text("%.1f".format(if (i < 0) km.sum() else km[i]), style = MaterialTheme.typography.displayMediumEmphasized, maxLines = 1)
                        }
                        Text(" km", Modifier.alignByBaseline(), style = MaterialTheme.typography.titleLarge)
                    }
                }
                LastRoute(route, caption, open, ride)
            }
            // selebar kartu supaya tidak terpotong oleh kotak peta
            Text(info[if (pick < 0) 7 else pick], Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
            if (!tight) Row(Modifier.fillMaxWidth().padding(top = 8.dp).height(if (km.sum() > 0) 76.dp else 36.dp) /* kosong: rapatkan */, verticalAlignment = Alignment.Bottom) {
                km.forEachIndexed { i, v ->
                    val height by animateDpAsState(10.dp + 38.dp * (v / max).toFloat(), MaterialTheme.motionScheme.defaultSpatialSpec<Dp>(), label = "bar")
                    val on = pick == i || (pick < 0 && v > 0)
                    Column(Modifier.weight(1f).clickable(interactionSource = null, indication = null) { pick = if (pick == i) -1 else i },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.width(30.dp).height(height).clip(CircleShape).background(if (on) scheme.primary else scheme.onPrimaryContainer.copy(alpha = .18f)))
                        Text(labels[i], style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

/** Peta rute terakhir, senada dengan kartu; tanpa rute, tombol cookie yang membuka layar Gas. */
@Composable private fun LastRoute(route: Trip?, caption: String, open: (Trip) -> Unit, ride: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val tone = lerp(scheme.primaryContainer, scheme.onPrimaryContainer, .08f)
    Surface(onClick = { if (route == null) ride() else { Splash.from = "w"; open(route) } },
        modifier = (if (route != null) Modifier.shared("w${route.date}") else Modifier).size(136.dp, 112.dp),
        shape = RoundedCornerShape(28.dp), color = tone, contentColor = scheme.onPrimaryContainer) {
        if (route != null) Box {
            RouteMap(route.pts, Modifier.fillMaxSize(), wide = 136.dp, land = tone, ink = scheme.onPrimaryContainer)
            Surface(Modifier.align(Alignment.BottomCenter).padding(6.dp), shape = CircleShape, color = scheme.primaryContainer.copy(alpha = .9f),
                contentColor = scheme.onPrimaryContainer) {
                Text(caption, Modifier.padding(horizontal = 10.dp, vertical = 2.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
        }
        else Column(Modifier.fillMaxSize().padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
            Box(contentAlignment = Alignment.Center) {
                val turn by rememberInfiniteTransition(label = "cookie").animateFloat(0f, 360f,
                    infiniteRepeatable(tween(14000, easing = LinearEasing)), label = "turn")
                val cookie = MaterialShapes.Cookie9Sided.toShape()
                Box(Modifier.size(60.dp).graphicsLayer { rotationZ = turn }.background(scheme.primary, cookie))
                Icon(Icons.Rounded.PlayArrow, "Mulai aktivitas", Modifier.size(30.dp), tint = scheme.onPrimary)
            }
            Text(caption, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 2)
        }
    }
}

/** Tiga kategori setara. */
@Composable fun HomeTiles(trips: List<Trip>, vehicles: List<Vehicle>, tight: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val groups = remember(trips, vehicles) { trips.groupBy { group(it, vehicles) } }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Triple("Olahraga", Sport.Lari.icon, scheme.primaryContainer), Triple("Motor", Sport.Touring.icon, scheme.tertiaryContainer),
            Triple("Mobil", Icons.Rounded.DirectionsCar, scheme.secondaryContainer)).forEachIndexed { i, (label, icon, color) ->
            val l = groups[i].orEmpty()
            Surface(Modifier.weight(1f), shape = ControlShape, color = color) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (!tight) Icon(icon, null)
                    Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    Text("%.0f km".format(l.sumOf { it.km }), style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1)
                    Text(if (l.isEmpty()) "Belum ada" else "${l.size} sesi", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
        }
    }
}

/** Aktivitas terbaru bergaya daftar tersegmen, sebanyak [count]. */
@Composable fun RecentTrips(trips: List<Trip>, vehicles: List<Vehicle>, count: Int, open: (Trip) -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        val scheme = MaterialTheme.colorScheme
        val recent = remember(trips, count) { trips.sortedByDescending { it.date }.take(count) }
        recent.forEachIndexed { i, t ->
            val date = java.text.DateFormat.getDateInstance().format(java.util.Date(t.date))
            SegmentedListItem(onClick = { Splash.from = "r"; open(t) }, modifier = Modifier.shared("r${t.date}"), shapes = ListItemDefaults.segmentedShapes(i, recent.size),
                leadingContent = { ShapeIcon(MaterialShapes.Cookie9Sided.toShape(), 48, listOf(scheme.primaryContainer, scheme.tertiaryContainer, scheme.secondaryContainer)[group(t, vehicles)]) {
                    Icon(if (group(t, vehicles) == 2) Icons.Rounded.DirectionsCar else sport(t.type).icon, null) } },
                supportingContent = { Text("${"%.1f".format(t.km)} km · ${clock(t.sec)} · $date", maxLines = 1) },
                trailingContent = { if (t.pts.size > 1) Trace(t.pts, Modifier.size(48.dp)) },
            ) { Text(title(t, vehicles), style = MaterialTheme.typography.titleMedium, maxLines = 1) }
        }
    }
