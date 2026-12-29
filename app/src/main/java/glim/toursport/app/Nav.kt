package glim.toursport.app

import androidx.compose.animation.*
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.dp
import org.osmdroid.util.GeoPoint
import kotlin.math.*

/** type mengikuti kode manuver Valhalla; begin = indeks titik rute tempat manuver terjadi. */
class Step(val type: Int, val street: String, val begin: Int)
class Route(val points: List<GeoPoint>, val steps: List<Step>)

/** Disimpan di luar layar supaya rute tidak hilang saat pindah tab. */
object Nav {
    val route = mutableStateOf(emptyList<GeoPoint>())
    val steps = mutableStateOf(emptyList<Step>())
    fun clear() { route.value = emptyList(); steps.value = emptyList() }
}

/** segment = ruas terdekat, off = jarak (m) dari rute, left = sisa rute (km). */
class Progress(val segment: Int, val off: Double, val left: Double)

fun progress(route: List<GeoPoint>, here: GeoPoint): Progress? {
    if (route.size < 2) return null
    val kx = 111_320 * cos(Math.toRadians(here.latitude)); val ky = 110_540.0
    var best = 0; var off = Double.MAX_VALUE
    for (i in 0 until route.lastIndex) {
        val ax = (route[i].longitude - here.longitude) * kx; val ay = (route[i].latitude - here.latitude) * ky
        val dx = (route[i + 1].longitude - here.longitude) * kx - ax; val dy = (route[i + 1].latitude - here.latitude) * ky - ay
        val len = dx * dx + dy * dy
        val t = if (len == 0.0) 0.0 else (-(ax * dx + ay * dy) / len).coerceIn(0.0, 1.0)
        val d = hypot(ax + t * dx, ay + t * dy)
        if (d < off) { off = d; best = i }
    }
    return Progress(best, off, along(route, here, best, route.lastIndex) / 1000)
}

/** Jarak (m) dari posisi sekarang mengikuti rute sampai titik ke-end. */
private fun along(route: List<GeoPoint>, here: GeoPoint, segment: Int, end: Int): Double {
    var sum = here.distanceToAsDouble(route[segment + 1])
    for (i in segment + 1 until end) sum += route[i].distanceToAsDouble(route[i + 1])
    return sum
}

private fun meters(m: Double) = if (m >= 1000) "%.1f km".format(m / 1000) else "${(m / 10).roundToInt() * 10} m"

private fun turn(type: Int) = when (type) {
    4, 5, 6 -> "Sampai tujuan" to Icons.Rounded.Flag
    9, 18, 20, 23 -> "Serong kanan" to Icons.Rounded.TurnSlightRight
    10 -> "Belok kanan" to Icons.Rounded.TurnRight
    11 -> "Belok tajam kanan" to Icons.Rounded.TurnSharpRight
    12 -> "Putar balik" to Icons.Rounded.UTurnRight
    13 -> "Putar balik" to Icons.Rounded.UTurnLeft
    14 -> "Belok tajam kiri" to Icons.Rounded.TurnSharpLeft
    15 -> "Belok kiri" to Icons.Rounded.TurnLeft
    16, 19, 21, 24 -> "Serong kiri" to Icons.Rounded.TurnSlightLeft
    25, 37, 38 -> "Gabung jalur" to Icons.Rounded.Merge
    26 -> "Masuk bundaran" to Icons.Rounded.RoundaboutLeft
    27 -> "Keluar bundaran" to Icons.Rounded.RoundaboutLeft
    else -> "Lurus terus" to Icons.Rounded.Straight
}

/** Pengganti search bar selama rekaman berjalan. */
@Composable fun TurnBanner(route: List<GeoPoint>, steps: List<Step>, here: GeoPoint, at: Progress, modifier: Modifier = Modifier) {
    val n = steps.indexOfFirst { it.begin > at.segment }.let { if (it < 0) steps.lastIndex else it }
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val away = at.off > 60
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(Modifier.fillMaxWidth(), shape = PanelShape, color = scheme.primary, contentColor = scheme.onPrimary) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                FunShape(80.dp, turns = n) {
                    Icon(if (away) Icons.Rounded.WrongLocation else turn(steps[n].type).second, null, Modifier.size(48.dp), tint = scheme.onPrimaryContainer)
                }
                AnimatedContent(n, Modifier.weight(1f), transitionSpec = {
                    (slideInVertically(spring(dampingRatio = .6f, stiffness = 400f)) { -it } + fadeIn()) togetherWith
                        (slideOutVertically(motion.fastSpatialSpec()) { it } + fadeOut())
                }, label = "turn") { k ->
                    val i = k.coerceAtMost(steps.lastIndex)
                    Column {
                        Text(if (away) meters(at.off) else meters(along(route, here, at.segment, steps[i].begin.coerceIn(at.segment + 1, route.lastIndex))),
                            style = MaterialTheme.typography.displaySmallEmphasized, maxLines = 1)
                        Text(if (away) "Keluar dari rute" else turn(steps[i].type).first, style = MaterialTheme.typography.titleLargeEmphasized)
                        if (!away && steps[i].street.isNotEmpty()) Text(steps[i].street, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    }
                }
            }
        }
        if (!away && n < steps.lastIndex) Surface(Modifier.padding(start = 16.dp), shape = CircleShapeChip, color = scheme.primaryContainer) {
            Text("Lalu ${turn(steps[n + 1].type).first.lowercase()}", Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge)
        }
    }
}

private val CircleShapeChip = androidx.compose.foundation.shape.CircleShape
