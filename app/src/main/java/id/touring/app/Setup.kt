package id.touring.app

import android.Manifest
import android.content.SharedPreferences
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.graphics.Path
import androidx.graphics.shapes.Morph
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Suppress("DEPRECATION") // Slider berbasis value masih didukung dan paling ringkas
@Composable fun Setup(p: SharedPreferences, done: () -> Unit) {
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
    val motion = MaterialTheme.motionScheme
    val progress by animateFloatAsState((step + 1f) / pages.size, motion.slowSpatialSpec(), label = "progress")

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Logo(56.dp, Modifier.clickable { taps++ })
            Text("glimgo", style = MaterialTheme.typography.headlineSmallEmphasized, color = MaterialTheme.colorScheme.primary)
        }
        Text("Langkah ${step + 1} dari ${pages.size}", style = MaterialTheme.typography.labelLarge)
        LinearWavyProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
        SharedTransitionLayout(Modifier.weight(1f)) {
        AnimatedContent(pages[step], Modifier.fillMaxSize(), transitionSpec = {
            val dir = if (targetState > initialState) 1 else -1
            (slideInHorizontally(motion.defaultSpatialSpec<IntOffset>()) { dir * it } + fadeIn()) togetherWith
                (slideOutHorizontally(motion.defaultSpatialSpec<IntOffset>()) { -dir * it } + fadeOut())
        }, label = "step") { s ->
            BoxWithConstraints(Modifier.fillMaxSize()) {
            val short = maxHeight < 560.dp
            val hero = (maxHeight * .22f).coerceIn(64.dp, 160.dp)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = if (short) 4.dp else 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (short) 8.dp else 16.dp)) {
                Hero(s, Modifier.sharedElement(rememberSharedContentState("hero"), this@AnimatedContent).size(if (s == 0) hero else hero * .8f))
                Text(listOf("Nama kamu", "Olahraga kamu", "Motor kamu", "Bensin motormu")[s],
                    style = if (short) MaterialTheme.typography.headlineMediumEmphasized else MaterialTheme.typography.displaySmallEmphasized, textAlign = TextAlign.Center)
                Text(listOf("Dipakai untuk sapaan di beranda.", "Pilih yang mau kamu catat. Boleh lebih dari satu.", "Ketik atau pilih nama motormu.", "Isi kira-kira saja. Tidak tahu? Langsung tekan Selesai.")[s],
                    style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                when (s) {
                    0 -> {
                        Field("Nama panggilan", name, ::next) { name = it }
                        DataTools(p, taps >= 5) {
                            name = p.getString("name", "")!!; bike = p.getString("bike", "")!!; sports = p.getString("sports", "Touring")!!
                            tank = p.number("tank").toFloat().takeIf { it > 0 } ?: 5f; kmpl = p.number("kmpl").toFloat().takeIf { it > 0 } ?: 40f
                        }
                    }
                    1 -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                        Sport.entries.forEach { x ->
                            ToggleButton(checked = x.label in picked, onCheckedChange = { on -> sports = (if (on) picked + x.label else picked - x.label).joinToString(",") }) { Text(x.label) }
                        }
                    }
                    2 -> {
                        Field("Motor", bike, ::next) { bike = it }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                            listOf("Beat", "Vario", "Scoopy", "NMAX", "Aerox", "Vespa").forEach {
                                ToggleButton(checked = bike == it, onCheckedChange = { _ -> bike = it; focus.clearFocus() }) { Text(it) }
                            }
                        }
                    }
                    else -> {
                        Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.tertiaryContainer) {
                            Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Sekali full bisa sekitar")
                                Text("%.0f km".format(tank * kmpl), style = if (short) MaterialTheme.typography.displaySmallEmphasized else MaterialTheme.typography.displayLargeEmphasized)
                            }
                        }
                        Gauge("Tangki %.1f liter".format(tank), tank, 2f..30f) { tank = (it * 2).roundToInt() / 2f }
                        Gauge("Konsumsi %.0f km/liter".format(kmpl), kmpl, 10f..80f) { kmpl = it.roundToInt().toFloat() }
                    }
                }
            }
        }
        }
        }
        if (step == pages.lastIndex) Text("Setelah ini app minta izin lokasi untuk merekam rute. Boleh ditolak dulu.", style = MaterialTheme.typography.bodySmall)
        val h = ButtonDefaults.LargeContainerHeight
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (step > 0) FilledTonalIconButton(onClick = { step-- }, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(h)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali")
            }
            Button(onClick = ::next, shapes = ButtonDefaults.shapesFor(h), enabled = ready,
                modifier = Modifier.weight(1f).heightIn(h)) { Text(if (step < pages.lastIndex) "Lanjut" else "Selesai", style = ButtonDefaults.textStyleFor(h)) }
        }
        if (step < pages.lastIndex) TextButton(onClick = ::advance, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Lewati") }
    }
}

@Composable private fun Hero(page: Int, modifier: Modifier) {
    val shapes = listOf(MaterialShapes.Sunny, MaterialShapes.Cookie9Sided, MaterialShapes.Clover4Leaf, MaterialShapes.Pill)
    val morph = remember(page) { Morph(shapes[if (page == 0) 3 else page - 1], shapes[page]) }
    val t = remember { Animatable(0f) }
    val spec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    LaunchedEffect(page) { t.animateTo(1f, spec) }
    val color = MaterialTheme.colorScheme.primaryContainer
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height; val path = Path()
            morph.asCubics(t.value).forEachIndexed { i, c ->
                if (i == 0) path.moveTo(c.anchor0X * w, c.anchor0Y * h)
                path.cubicTo(c.control0X * w, c.control0Y * h, c.control1X * w, c.control1Y * h, c.anchor1X * w, c.anchor1Y * h)
            }
            drawPath(path, color)
        }
        Icon(listOf(Icons.Rounded.WavingHand, Icons.Rounded.DirectionsRun, Icons.Rounded.TwoWheeler, Icons.Rounded.LocalGasStation)[page], null,
            Modifier.fillMaxSize(.45f), tint = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

@Suppress("DEPRECATION")
@Composable private fun Gauge(label: String, value: Float, range: ClosedFloatingPointRange<Float>, set: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.titleLargeEmphasized)
        Slider(value = value, onValueChange = set, valueRange = range)
    }
}

@Composable fun Field(label: String, v: String, submit: () -> Unit = {}, set: (String) -> Unit) =
    OutlinedTextField(v, set, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true, shape = MaterialTheme.shapes.extraLarge,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { submit() }))
