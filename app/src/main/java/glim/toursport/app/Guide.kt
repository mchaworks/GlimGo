package glim.toursport.app

import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private class Watch(val name: String, val app: String, val pkg: String, val steps: List<String>)

private val watches = listOf(
    Watch("Garmin", "Garmin Connect", "com.garmin.android.apps.connectmobile", listOf(
        "Pasangkan jam di Garmin Connect, lalu sinkronkan.",
        "Buka Lainnya, Pengaturan, Health Connect. Di sebagian versi ada di Aplikasi Terhubung.",
        "Izinkan Olahraga, Jarak, Detak jantung, dan Tanjakan.")),
    Watch("Xiaomi", "Mi Fitness", "com.xiaomi.wearable", listOf(
        "Pasangkan Xiaomi Watch, Redmi Watch, atau Smart Band di Mi Fitness.",
        "Buka Profil, Data pihak ketiga, Health Connect.",
        "Sambungkan dan izinkan semua data olahraga. Peta rute bisa jadi tidak ikut.")),
    Watch("Samsung", "Samsung Health", "com.sec.android.app.shealth", listOf(
        "Pasangkan Galaxy Watch, lalu buka Samsung Health.",
        "Buka menu titik tiga, Pengaturan, Health Connect.",
        "Izinkan Samsung Health menulis data Olahraga dan Jarak.")),
    Watch("Amazfit", "Zepp", "com.huami.watch.hmwatchmanager", listOf(
        "Pasangkan jam di Zepp, lalu sinkronkan.",
        "Buka Profil, Pengaturan, Health Connect.",
        "Aktifkan berbagi data olahraga dan jarak.")),
    Watch("Pixel / Fitbit", "Google Health", "com.fitbit.FitbitMobile", listOf(
        "Pasangkan jam di aplikasi Google Health.",
        "Sambungkan aplikasinya ke Health Connect.",
        "Izinkan menulis data Olahraga dan Jarak.")),
    Watch("Lainnya", "Health Sync", "nl.appyhapps.healthsync", listOf(
        "Huawei, Coros, Polar, Suunto, dan lainnya: cari menu Health Connect di aplikasi jam.",
        "Kalau tidak ada, pasang Health Sync (aplikasi pihak ketiga).",
        "Pilih aplikasi jam sebagai sumber dan Health Connect sebagai tujuan.")),
)

private val finish = listOf(
    "Buka Health Connect, Izin aplikasi, lalu pastikan aplikasi jam boleh menulis.",
    "Selesaikan setup, lalu di Beranda GlimGo cari Sinkronisasi dan izinkan Olahraga dan Jarak.",
    "Tekan Sinkron sekarang. Belum muncul? Sinkronkan jam dulu, lalu ulangi.",
)

@Composable fun WatchGuide(index: Int = 0, count: Int = 1, flat: Boolean = false) {
    var open by rememberSaveable { mutableStateOf(false) }
    if (flat) SettingLine(Icons.Rounded.Watch, "Impor dari jam tangan", "Garmin, Xiaomi, Samsung, dan lainnya") { open = true }
    else SegmentedListItem(onClick = { open = true }, shapes = ListItemDefaults.segmentedShapes(index, count),
        leadingContent = { Icon(Icons.Rounded.Watch, null) },
        supportingContent = { Text("Garmin, Xiaomi, Samsung, dan lainnya") },
    ) { Text("Impor dari jam tangan", style = MaterialTheme.typography.titleMedium) }
    if (open) Dialog({ open = false }, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) { Guide { open = false } }
}

/** Teks yang berganti dengan Blur Replace, sama seperti bagian lain di app. */
@Composable private fun Swap(text: String, modifier: Modifier = Modifier) =
    AnimatedContent(text, modifier, transitionSpec = { replaceSpec() }, label = "swap") { Text(it, Modifier.blurReplace(this)) }

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Guide(close: () -> Unit) {
    val c = LocalContext.current
    var pick by rememberSaveable { mutableIntStateOf(0) }
    var done by rememberSaveable(pick) { mutableIntStateOf(0) }
    val watch = watches[pick]
    val steps = watch.steps + finish
    val finished = Integer.bitCount(done)
    val progress by animateFloatAsState(finished / steps.size.toFloat(), tween(GLIDE, easing = Smooth), label = "done")
    fun start(i: Intent?) {
        if (i == null || runCatching { c.startActivity(i) }.isFailure) Toast.makeText(c, "Aplikasinya belum terpasang", Toast.LENGTH_SHORT).show()
    }
    Surface(Modifier.fillMaxSize()) {
        Page("Impor dari jam", "Lewat Health Connect", close) {
            item {
                Surface(Modifier.fillMaxWidth(), shape = PanelShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Flow(pick)
                        Swap(if (finished == steps.size) "Siap, semua langkah selesai" else "$finished dari ${steps.size} langkah selesai")
                        LinearWavyProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            item { Text("Jam kamu", Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.titleLargeEmphasized) }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    watches.forEachIndexed { i, w -> ToggleButton(checked = pick == i, onCheckedChange = { pick = i }) { Text(w.name) } }
                }
            }
            item { Text("Langkah", Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.titleLargeEmphasized) }
            items(steps.size) { i ->
                val on = done and (1 shl i) != 0
                val tint by androidx.compose.animation.animateColorAsState(
                    if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                    tween(400, easing = Smooth), label = "badge")
                SegmentedListItem(onClick = { done = done xor (1 shl i) }, shapes = ListItemDefaults.segmentedShapes(i, steps.size),
                    modifier = Modifier.padding(bottom = ListItemDefaults.SegmentedGap),
                    leadingContent = {
                        Surface(Modifier.size(40.dp), shape = CircleShape, color = tint) {
                            AnimatedContent(on, transitionSpec = { replaceSpec() }, label = "mark") { ok ->
                                Box(Modifier.fillMaxSize().blurReplace(this, false), contentAlignment = Alignment.Center) {
                                    if (ok) Icon(Icons.Rounded.Check, "Selesai") else Text("${i + 1}", style = MaterialTheme.typography.titleMedium)
                                }
                            }
                        }
                    },
                ) { Swap(steps[i]) }
            }
            item {
                Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { start(c.packageManager.getLaunchIntentForPackage(watch.pkg)) }, shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.fillMaxWidth().height(56.dp)) { Swap("Buka ${watch.app}") }
                    FilledTonalButton(onClick = {
                        start(Intent(if (Build.VERSION.SDK_INT >= 34) "android.health.connect.action.HEALTH_HOME_SETTINGS" else "androidx.health.ACTION_HEALTH_CONNECT_SETTINGS"))
                    }, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("Buka Health Connect") }
                }
            }
        }
    }
}

/** Jam, aplikasi jam, Health Connect, GlimGo. Bentuknya morph saat merek diganti. */
@Composable private fun Flow(pick: Int) {
    val t by rememberInfiniteTransition(label = "flow").animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = Smooth)), label = "t")
    val color = MaterialTheme.colorScheme.primary
    val rail = MaterialTheme.colorScheme.surfaceContainerHighest
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxWidth().height(56.dp)) {
                val y = size.height / 2; val a = size.width / 8
                drawLine(rail, Offset(a, y), Offset(size.width - a, y), 6.dp.toPx())
                drawCircle(color, 8.dp.toPx(), Offset(a + t * (size.width - 2 * a), y))
            }
            Row {
                listOf(Icons.Rounded.Watch, Icons.Rounded.PhoneAndroid, Icons.Rounded.Favorite, Icons.Rounded.Route).forEachIndexed { i, icon ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        FunShape(52.dp, pick + i) { Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer) }
                    }
                }
            }
        }
        Row {
            listOf("Jam", "App jam", "Health", "GlimGo").forEach {
                Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
