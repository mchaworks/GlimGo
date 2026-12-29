package id.touring.app

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
@Composable fun WeekHero(labels: List<String>, km: List<Double>, trips: Int) {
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
                    Text("%.1f".format(if (pick < 0) km.sum() else km[pick]), Modifier.alignByBaseline(), style = MaterialTheme.typography.displayLargeEmphasized)
                    Text(" km", Modifier.alignByBaseline(), style = MaterialTheme.typography.titleLarge)
                }
                Text("$trips trip touring", style = MaterialTheme.typography.bodyMedium)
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

/** Dua kotak: sisa porsi tangki dan trip terakhir. */
@Composable fun HomeTiles(used: Float, last: Trip?, open: (Trip) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(top = 12.dp).height(140.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(Modifier.weight(1f).fillMaxHeight(), shape = PanelShape, color = scheme.tertiaryContainer) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Box(contentAlignment = Alignment.Center) {
                    CircularWavyProgressIndicator(progress = { used.coerceIn(0f, 1f) }, modifier = Modifier.size(80.dp))
                    Text("${(used * 100).toInt()}%", style = MaterialTheme.typography.titleMediumEmphasized)
                }
                Text("dari satu tangki", style = MaterialTheme.typography.labelMedium)
            }
        }
        Surface(onClick = { last?.let(open) }, modifier = Modifier.weight(1f).fillMaxHeight(), shape = PanelShape, color = scheme.secondaryContainer) {
            Column(Modifier.padding(16.dp)) {
                Text("Trip terakhir", style = MaterialTheme.typography.labelMedium)
                if (last != null) Trace(last.pts, Modifier.fillMaxWidth().weight(1f)) else Spacer(Modifier.weight(1f))
                Text(last?.let { "%.1f km".format(it.km) } ?: "Belum ada", style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1)
            }
        }
    }
}
