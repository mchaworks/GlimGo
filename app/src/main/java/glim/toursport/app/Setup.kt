package glim.toursport.app

import android.Manifest
import android.content.SharedPreferences
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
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
    val pages = if (picked.isEmpty() || "Touring" in picked) listOf(0, 1, 4, 2, 3) else listOf(0, 1, 4)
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
    val progress by animateFloatAsState((step + 1f) / pages.size, tween(GLIDE, easing = Smooth), label = "progress")
    val backSlot by animateDpAsState(if (step > 0) 76.dp else 0.dp, tween(400, easing = Smooth), label = "back")
    val keyboard = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    val app = LocalVisibility.current // untuk elemen yang datang dari layar sambutan
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        val short = maxHeight < 700.dp
        val gap = if (short) 8.dp else 12.dp
        Column(Modifier.fillMaxSize().padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(gap)) {
            Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.height(48.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = .1f), androidx.compose.foundation.shape.CircleShape).padding(start = 12.dp, end = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Logo(36.dp, Modifier.glide("logo").clickable { taps++ })
                    Text("GlimGo", Modifier.padding(start = 12.dp), style = MaterialTheme.typography.headlineSmallEmphasized, color = MaterialTheme.colorScheme.onSurface)
                }
            }
            Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AnimatedContent(step, transitionSpec = { replaceSpec() }, label = "count") {
                    Text("Langkah ${it + 1} dari ${pages.size}", Modifier.blurReplace(this), style = MaterialTheme.typography.labelLarge)
                }
                LinearWavyProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
            }
            // satu bentuk yang menetap dan morph; disembunyikan kalau ruangnya dibutuhkan
            AnimatedVisibility(!keyboard && !(this@BoxWithConstraints.maxHeight < 880.dp && pages[step] == 3),
                enter = expandVertically(tween(400, easing = Smooth)) + fadeIn(tween(300, 100)),
                exit = shrinkVertically(tween(400, easing = Smooth)) + fadeOut(tween(150))) {
                Box(Modifier.padding(start = 24.dp, top = 8.dp)) {
                    Box(Modifier.glide("w-shape", app)) { Hero(pages[step], Modifier.size(if (short) 88.dp else 128.dp)) }
                }
            }
            // seluruh isi halaman bergerak sebagai satu kesatuan, tidak ada yang tertinggal
            AnimatedContent(pages[step], Modifier.weight(1f).fillMaxWidth().clipToBounds(), transitionSpec = {
                val dir = if (pages.indexOf(targetState) > pages.indexOf(initialState)) 1 else -1
                (fadeIn(tween(300, 120, Smooth)) + slideInHorizontally(tween(420, easing = Smooth)) { dir * it / 8 }) togetherWith
                    (fadeOut(tween(120)) + slideOutHorizontally(tween(420, easing = Smooth)) { -dir * it / 8 })
            }, label = "step") { s ->
                val scroll = rememberScrollState()
                // gulir hanya aktif kalau isinya memang tidak muat
                Column(Modifier.fillMaxSize().verticalScroll(scroll, enabled = scroll.maxValue > 0).padding(horizontal = 24.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(gap)) {
                    Text(listOf("Nama kamu", "Olahraga kamu", "Motor kamu", "Bensin motormu", "Punya jam tangan?")[s],
                        style = if (short) MaterialTheme.typography.headlineMediumEmphasized else MaterialTheme.typography.displaySmallEmphasized)
                    Text(listOf("Dipakai untuk sapaan di beranda.", "Pilih yang mau kamu catat. Boleh lebih dari satu.", "Ketik atau pilih nama motormu.", "Isi kira-kira saja. Bisa diubah nanti.", "Lihat cara mengimpor aktivitasnya, atau lewati. Panduan ini juga ada di Beranda.")[s],
                        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    when (s) {
                        0 -> {
                            Field("Nama panggilan", name, ::next) { name = it }
                            DataTools(p, taps >= 5) {
                                name = p.getString("name", "")!!; bike = p.getString("bike", "")!!; sports = p.getString("sports", "Touring")!!
                                tank = p.number("tank").toFloat().takeIf { it > 0 } ?: 5f; kmpl = p.number("kmpl").toFloat().takeIf { it > 0 } ?: 40f
                            }
                        }
                        1 -> {
                            Choices(Sport.entries.map { it.label }, 2,
                            listOf(Icons.Rounded.TwoWheeler, Icons.Rounded.DirectionsRun, Icons.Rounded.DirectionsWalk, Icons.Rounded.Hiking, Icons.Rounded.DirectionsBike, Icons.Rounded.Terrain),
                            { it in picked }) { x, on -> sports = (if (on) picked + x else picked - x).joinToString(",") }
                        }
                        2 -> {
                            Field("Motor", bike, ::next) { bike = it }
                            Choices(listOf("Beat", "Vario", "Scoopy", "NMAX", "Aerox", "Vespa"), 3, emptyList(), { bike == it }) { x, _ -> bike = x; focus.clearFocus() }
                        }
                        4 -> WatchGuide()
                        else -> {
                            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.tertiaryContainer) {
                                Column(Modifier.padding(if (short) 12.dp else 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("Sekali full bisa sekitar")
                                    Text("%.0f km".format(tank * kmpl), style = if (short) MaterialTheme.typography.displaySmallEmphasized else MaterialTheme.typography.displayLargeEmphasized)
                                }
                            }
                            Gauge("Tangki %.1f liter".format(tank), Modifier, tank, 2f..30f) { tank = (it * 2).roundToInt() / 2f }
                            Gauge("Konsumsi %.0f km/liter".format(kmpl), Modifier, kmpl, 10f..80f) { kmpl = it.roundToInt().toFloat() }
                            Text("Setelah ini app minta izin lokasi untuk merekam rute. Boleh ditolak dulu.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            // kaki selalu di posisi yang sama; tombol kembali tumbuh tanpa terpotong
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(backSlot).height(64.dp)) {
                    if (backSlot > 0.dp) OutlinedIconButton(onClick = { if (step > 0) step-- }, shapes = IconButtonDefaults.shapes(),
                        border = BorderStroke(2.dp, MaterialTheme.colorScheme.onSurface),
                        modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true).graphicsLayer {
                            val k = backSlot / 76.dp
                            scaleX = k; scaleY = k; alpha = k; transformOrigin = TransformOrigin(0f, .5f)
                        }.size(64.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", tint = MaterialTheme.colorScheme.onSurface)
                    }
                }
                // Lewati: tombol kecil di kiri Lanjut; melebar dan menyusut halus
                AnimatedVisibility(step < pages.lastIndex || pages[step] == 4,
                    enter = expandHorizontally(tween(400, easing = Smooth)) + fadeIn(tween(300, 100)),
                    exit = shrinkHorizontally(tween(400, easing = Smooth)) + fadeOut(tween(150))) {
                    FilledTonalButton(onClick = ::advance, shapes = ButtonDefaults.shapes(), contentPadding = PaddingValues(horizontal = 16.dp),
                        modifier = Modifier.padding(end = 8.dp).heightIn(48.dp)) { Text("Lewati", maxLines = 1) }
                }
                Button(onClick = ::next, shapes = ButtonDefaults.shapesFor(ButtonDefaults.MediumContainerHeight), enabled = ready,
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    modifier = Modifier.glide("cta").weight(1f).height(64.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, null)
                    AnimatedContent(step < pages.lastIndex, transitionSpec = { replaceSpec() }, label = "cta") { more ->
                        Text(if (more) "Lanjut" else "Selesai", Modifier.blurReplace(this).padding(start = 12.dp), style = MaterialTheme.typography.titleLarge, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** Bentuk M3 Expressive yang morph ke bentuk halaman berikutnya, ikonnya ikut berganti. */
@Composable private fun Hero(page: Int, modifier: Modifier) {
    val shapes = listOf(MaterialShapes.Sunny, MaterialShapes.Cookie9Sided, MaterialShapes.Clover4Leaf, MaterialShapes.Pill, MaterialShapes.Sunny)
    var from by remember { mutableIntStateOf(page) }
    var to by remember { mutableIntStateOf(page) }
    val t = remember { Animatable(1f) }
    val spec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    LaunchedEffect(page) {
        if (page != to) { from = to; to = page; t.snapTo(0f) }
        t.animateTo(1f, spec)
    }
    val morph = remember(from, to) { Morph(shapes[from], shapes[to]) }
    val color = MaterialTheme.colorScheme.primaryContainer
    val path = remember { Path() }
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height
            path.rewind()
            morph.asCubics(t.value).forEachIndexed { i, c ->
                if (i == 0) path.moveTo(c.anchor0X * w, c.anchor0Y * h)
                path.cubicTo(c.control0X * w, c.control0Y * h, c.control1X * w, c.control1Y * h, c.anchor1X * w, c.anchor1Y * h)
            }
            path.close()
            drawPath(path, color)
        }
        AnimatedContent(page, Modifier.fillMaxSize(.45f), transitionSpec = {
            (fadeIn(tween(250, 100)) + scaleIn(tween(350, 100, Smooth), initialScale = .5f)) togetherWith (fadeOut(tween(100)) + scaleOut(tween(200), targetScale = .5f))
        }, label = "icon") {
            Icon(listOf(Icons.Rounded.WavingHand, Icons.Rounded.DirectionsRun, Icons.Rounded.TwoWheeler, Icons.Rounded.LocalGasStation, Icons.Rounded.Watch)[it], null,
                Modifier.fillMaxSize(), tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

/** Grid tombol pilih M3 Expressive, lebarnya rata. */
@Composable private fun Choices(labels: List<String>, columns: Int, icons: List<ImageVector>, checked: (String) -> Boolean, toggle: (String, Boolean) -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.chunked(columns).forEachIndexed { r, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEachIndexed { i, label ->
                    ToggleButton(checked = checked(label), onCheckedChange = { toggle(label, it) },
                        modifier = Modifier.weight(1f).height(56.dp), contentPadding = PaddingValues(horizontal = 12.dp)) {
                        icons.getOrNull(r * columns + i)?.let { Icon(it, null, Modifier.padding(end = 8.dp).size(20.dp)) }
                        Text(label, maxLines = 1)
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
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
