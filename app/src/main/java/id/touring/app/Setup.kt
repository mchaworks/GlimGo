package id.touring.app

import android.Manifest
import android.content.SharedPreferences
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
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
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (c.hasGps()) { p.edit().putString("name", name).putString("bike", bike).putString("tank", tank.toString()).putString("kmpl", kmpl.toString()).apply(); done() }
        else Toast.makeText(c, "Izin lokasi presisi dibutuhkan untuk merekam trip", Toast.LENGTH_LONG).show()
    }
    val ready = when (step) { 0 -> name.isNotBlank(); 1 -> bike.isNotBlank(); else -> true }
    fun next() {
        if (!ready) return
        focus.clearFocus()
        if (step < 2) step++ else ask.launch(buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION); add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.toTypedArray())
    }
    BackHandler(step > 0) { step-- }
    val motion = MaterialTheme.motionScheme
    val progress by animateFloatAsState((step + 1) / 3f, motion.slowSpatialSpec(), label = "progress")

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("glimtour", style = MaterialTheme.typography.headlineSmallEmphasized, color = MaterialTheme.colorScheme.primary)
        LinearWavyProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
        AnimatedContent(step, Modifier.weight(1f), transitionSpec = {
            val dir = if (targetState > initialState) 1 else -1
            (slideInHorizontally(motion.defaultSpatialSpec<IntOffset>()) { dir * it } + fadeIn()) togetherWith
                (slideOutHorizontally(motion.defaultSpatialSpec<IntOffset>()) { -dir * it } + fadeOut())
        }, label = "step") { s ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Hero(s)
                Text(listOf("Halo, rider!", "Partner jalanmu?", "Isi bensin dulu")[s],
                    style = MaterialTheme.typography.displaySmallEmphasized, textAlign = TextAlign.Center)
                Text(listOf("Enaknya dipanggil siapa?", "Pilih atau ketik sendiri motormu.", "Biar kami bisa kira-kira jarak tempuhmu.")[s],
                    style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                when (s) {
                    0 -> Field("Nama panggilan", name, ::next) { name = it }
                    1 -> {
                        Field("Motor", bike, ::next) { bike = it }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                            listOf("Beat", "Vario", "Scoopy", "NMAX", "Aerox", "Vespa").forEach {
                                FilterChip(selected = bike == it, onClick = { bike = it; focus.clearFocus() }, label = { Text(it) })
                            }
                        }
                    }
                    else -> {
                        Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.tertiaryContainer) {
                            Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Sekali full bisa sekitar")
                                Text("%.0f km".format(tank * kmpl), style = MaterialTheme.typography.displayLargeEmphasized)
                            }
                        }
                        Gauge("Tangki %.1f liter".format(tank), tank, 2f..30f) { tank = (it * 2).roundToInt() / 2f }
                        Gauge("Konsumsi %.0f km/liter".format(kmpl), kmpl, 10f..80f) { kmpl = it.roundToInt().toFloat() }
                    }
                }
            }
        }
        val h = ButtonDefaults.LargeContainerHeight
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (step > 0) FilledTonalIconButton(onClick = { step-- }, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(h)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali")
            }
            Button(onClick = ::next, shapes = ButtonDefaults.shapesFor(h), enabled = ready,
                modifier = Modifier.weight(1f).heightIn(h)) { Text(if (step < 2) "Lanjut" else "Gas!", style = ButtonDefaults.textStyleFor(h)) }
        }
    }
}

/** Bentuk di belakang ikon berputar tiap ganti langkah atau diketuk. */
@Composable private fun Hero(step: Int) {
    var taps by rememberSaveable { mutableIntStateOf(0) }
    val turn by animateFloatAsState((step + taps) * 135f, MaterialTheme.motionScheme.slowSpatialSpec(), label = "turn")
    val shape = listOf(MaterialShapes.Sunny, MaterialShapes.Cookie9Sided, MaterialShapes.Clover4Leaf)[(step + taps) % 3].toShape()
    Box(Modifier.size(160.dp).clickable(interactionSource = null, indication = null) { taps++ }, contentAlignment = Alignment.Center) {
        Surface(Modifier.fillMaxSize().graphicsLayer { rotationZ = turn }, shape = shape, color = MaterialTheme.colorScheme.primaryContainer) {}
        Glim(Pose.entries[step], 164.dp)
    }
}

@Suppress("DEPRECATION")
@Composable private fun Gauge(label: String, value: Float, range: ClosedFloatingPointRange<Float>, set: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.titleLargeEmphasized)
        Slider(value = value, onValueChange = set, valueRange = range, track = { SliderDefaults.Track(it, Modifier.height(32.dp)) })
    }
}

@Composable fun Field(label: String, v: String, submit: () -> Unit = {}, set: (String) -> Unit) =
    OutlinedTextField(v, set, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true, shape = MaterialTheme.shapes.extraLarge,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { submit() }))
