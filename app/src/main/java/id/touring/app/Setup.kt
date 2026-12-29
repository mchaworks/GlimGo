package id.touring.app

import android.Manifest
import android.content.SharedPreferences
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Suppress("DEPRECATION") // Slider berbasis value masih didukung dan paling ringkas
@Composable fun Setup(p: SharedPreferences, onStep: (Int) -> Unit, done: () -> Unit) {
    val c = LocalContext.current
    val focus = LocalFocusManager.current
    var name by rememberSaveable { mutableStateOf(p.getString("name", "")!!) }
    var bike by rememberSaveable { mutableStateOf(p.getString("bike", "")!!) }
    var tank by rememberSaveable { mutableFloatStateOf(p.number("tank").toFloat().takeIf { it > 0 } ?: 5f) }
    var kmpl by rememberSaveable { mutableFloatStateOf(p.number("kmpl").toFloat().takeIf { it > 0 } ?: 40f) }
    var step by rememberSaveable { mutableIntStateOf(0) }
    var sports by rememberSaveable { mutableStateOf(p.getString("sports", "Touring")!!) }
    var taps by rememberSaveable { mutableIntStateOf(0) }
    val picked = sports.split(",").filter { it.isNotEmpty() }
    val pages = if (picked.isEmpty() || "Touring" in picked) listOf(0, 1, 2, 3) else listOf(0, 1)
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        p.edit().putString("name", name).putString("bike", bike).putString("tank", tank.toString()).putString("kmpl", kmpl.toString()).putString("sports", sports.ifBlank { "Touring" }).apply()
        done()
    }
    val ready = when (pages[step]) { 0 -> name.isNotBlank(); 1 -> picked.isNotEmpty(); 2 -> bike.isNotBlank(); else -> true }
    fun advance() {
        focus.clearFocus()
        if (step < pages.lastIndex) step++ else ask.launch(buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION); add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.toTypedArray())
    }
    fun next() { if (ready) advance() }
    BackHandler(step > 0) { step-- }
    LaunchedEffect(step) { onStep(step) }
    val motion = MaterialTheme.motionScheme
    val progress by animateFloatAsState((step + 1f) / pages.size, tween(GLIDE, easing = Smooth), label = "progress")

    val app = LocalVisibility.current // untuk elemen yang datang dari layar sambutan
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Logo(36.dp, Modifier.glide("logo").clickable { taps++ })
            Text("glimgo", style = MaterialTheme.typography.headlineSmallEmphasized, color = MaterialTheme.colorScheme.primary)
        }
        AnimatedContent(step, transitionSpec = { replaceSpec() }, label = "count") {
            Text("Langkah ${it + 1} dari ${pages.size}", Modifier.blurReplace(this), style = MaterialTheme.typography.labelLarge)
        }
        LinearWavyProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
        // bleed + padding dalam: area gulir lebih lebar dari isinya, jadi buram tidak terpotong
        AnimatedContent(pages[step], Modifier.weight(1f).fillMaxWidth().bleed(24.dp), transitionSpec = { replaceSpec() }, label = "step") { s ->
            val page = this
            BoxWithConstraints(Modifier.fillMaxSize()) {
            val short = maxHeight < 560.dp
            val hero = (maxHeight * .22f).coerceIn(64.dp, 160.dp)
            // tiap elemen berganti sendiri; halaman pertama juga menyusul layar sambutan
            @Composable fun Modifier.swap(text: Boolean = false) = blurReplace(page, text).let { if (s == 0) it.blurReplace(app, text) else it }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = if (short) 4.dp else 16.dp),
                verticalArrangement = Arrangement.spacedBy(if (short) 8.dp else 16.dp)) {
                // bentuk ikon: shared element, tidak diburamkan
                Box(if (s == 0) Modifier.glide("w-shape", app) else Modifier) { Hero(s, Modifier.glide("hero", page).size(if (s == 0) hero else hero * .8f)) }
                Box(Modifier.swap(text = true)) {
                    Text(listOf("Nama kamu", "Olahraga kamu", "Motor kamu", "Bensin motormu")[s],
                        style = if (short) MaterialTheme.typography.headlineMediumEmphasized else MaterialTheme.typography.displaySmallEmphasized)
                }
                Box(Modifier.swap(text = true)) {
                    Text(listOf("Dipakai untuk sapaan di beranda.", "Pilih yang mau kamu catat. Boleh lebih dari satu.", "Ketik atau pilih nama motormu.", "Isi kira-kira saja. Tidak tahu? Langsung tekan Selesai.")[s],
                        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                when (s) {
                    0 -> {
                        Box(Modifier.swap()) { Field("Nama panggilan", name, ::next) { name = it } }
                        DataTools(p, taps >= 5, Modifier.swap()) {
                            name = p.getString("name", "")!!; bike = p.getString("bike", "")!!; sports = p.getString("sports", "Touring")!!
                            tank = p.number("tank").toFloat().takeIf { it > 0 } ?: 5f; kmpl = p.number("kmpl").toFloat().takeIf { it > 0 } ?: 40f
                        }
                    }
                    1 -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Sport.entries.forEachIndexed { i, x ->
                            ToggleButton(checked = x.label in picked, modifier = Modifier.swap(),
                                onCheckedChange = { on -> sports = (if (on) picked + x.label else picked - x.label).joinToString(",") }) { Text(x.label) }
                        }
                    }
                    2 -> {
                        Box(Modifier.swap()) { Field("Motor", bike, ::next) { bike = it } }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Beat", "Vario", "Scoopy", "NMAX", "Aerox", "Vespa").forEachIndexed { i, x ->
                                ToggleButton(checked = bike == x, modifier = Modifier.swap(),
                                    onCheckedChange = { _ -> bike = x; focus.clearFocus() }) { Text(x) }
                            }
                        }
                    }
                    else -> {
                        Surface(Modifier.swap().fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.tertiaryContainer) {
                            Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Sekali full bisa sekitar")
                                Text("%.0f km".format(tank * kmpl), style = if (short) MaterialTheme.typography.displaySmallEmphasized else MaterialTheme.typography.displayLargeEmphasized)
                            }
                        }
                        Gauge("Tangki %.1f liter".format(tank), Modifier.swap(), tank, 2f..30f) { tank = (it * 2).roundToInt() / 2f }
                        Gauge("Konsumsi %.0f km/liter".format(kmpl), Modifier.swap(), kmpl, 10f..80f) { kmpl = it.roundToInt().toFloat() }
                    }
                }
            }
            }
            }
        }
        AnimatedVisibility(step == pages.lastIndex) {
            Text("Setelah ini app minta izin lokasi untuk merekam rute. Boleh ditolak dulu.", style = MaterialTheme.typography.bodySmall)
        }
        Row {
            AnimatedVisibility(step > 0, enter = expandHorizontally(tween(GLIDE, easing = Smooth)) + fadeIn(tween(GLIDE)), exit = shrinkHorizontally(tween(GLIDE, easing = Smooth)) + fadeOut(tween(350))) {
                OutlinedIconButton(onClick = { if (step > 0) step-- }, shapes = IconButtonDefaults.shapes(),
                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.onSurface), modifier = Modifier.padding(end = 16.dp).size(64.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", tint = MaterialTheme.colorScheme.onSurface)
                }
            }
            Button(onClick = ::next, shapes = ButtonDefaults.shapesFor(ButtonDefaults.MediumContainerHeight), enabled = ready,
                modifier = Modifier.glide("cta").weight(1f).heightIn(64.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, null)
                AnimatedContent(step < pages.lastIndex, transitionSpec = { replaceSpec() }, label = "cta") { more ->
                    Text(if (more) "Lanjut" else "Selesai", Modifier.blurReplace(this).padding(start = 12.dp), style = MaterialTheme.typography.titleLarge)
                }
            }
        }
        AnimatedVisibility(step < pages.lastIndex, Modifier.align(Alignment.CenterHorizontally)) { TextButton(onClick = ::advance) { Text("Lewati") } }
    }
}

@Composable private fun Hero(page: Int, modifier: Modifier) {
    val shapes = listOf(MaterialShapes.Sunny, MaterialShapes.Cookie9Sided, MaterialShapes.Clover4Leaf, MaterialShapes.Pill)
    Box(modifier.background(MaterialTheme.colorScheme.primaryContainer, shapes[page].toShape()), contentAlignment = Alignment.Center) {
        Icon(listOf(Icons.Rounded.WavingHand, Icons.Rounded.DirectionsRun, Icons.Rounded.TwoWheeler, Icons.Rounded.LocalGasStation)[page], null,
            Modifier.fillMaxSize(.45f), tint = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

@Suppress("DEPRECATION")
@Composable private fun Gauge(label: String, modifier: Modifier, value: Float, range: ClosedFloatingPointRange<Float>, set: (Float) -> Unit) {
    Column(modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.titleLargeEmphasized)
        Slider(value = value, onValueChange = set, valueRange = range)
    }
}

@Composable fun Field(label: String, v: String, submit: () -> Unit = {}, set: (String) -> Unit) =
    OutlinedTextField(v, set, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true, shape = MaterialTheme.shapes.extraLarge,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { submit() }))
