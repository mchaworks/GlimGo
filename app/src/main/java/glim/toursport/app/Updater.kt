package glim.toursport.app

import android.content.*
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.ceil

private class Release(val tag: String, val notes: String, val apk: String, val size: Long)
private enum class Phase { Check, Latest, Found, Load, Ready, Fail }

private fun mb(bytes: Float) = "%.1f".format(bytes / 1048576f)
private fun notes(text: String) = text.lines().map { it.trim().trimStart('-', '*', '•', '#', ' ') }.filter { it.isNotBlank() }
private fun repo(c: Context) = c.packageManager.getApplicationInfo(c.packageName, PackageManager.GET_META_DATA).metaData?.getString("repo").orEmpty()
private fun number(v: String) = v.removePrefix("v").split(".").let { p -> (0..2).fold(0) { n, i -> n * 100 + (p.getOrNull(i)?.toIntOrNull() ?: 0) } }
private fun connect(url: String) = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 15000; readTimeout = 30000; setRequestProperty("User-Agent", "GlimGo") }

/** null = belum ada rilis. */
private fun latest(repo: String): Release? {
    val h = connect("https://api.github.com/repos/$repo/releases/latest")
    if (h.responseCode == 404) return null
    val o = JSONObject(h.inputStream.bufferedReader().use { it.readText() })
    val a = o.getJSONArray("assets")
    val apk = (0 until a.length()).map { a.getJSONObject(it) }.first { it.getString("name").endsWith(".apk") }
    return Release(o.getString("tag_name"), o.optString("body"), apk.getString("browser_download_url"), apk.optLong("size"))
}

@Composable private fun VersionChip(text: String, color: androidx.compose.ui.graphics.Color) =
    Surface(shape = CircleShape, color = color) { Text(text, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge) }

@Composable private fun NotesCard(lines: List<String>, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().heightIn(max = 220.dp).clip(PanelShape).background(scheme.surfaceContainerLowest)
        .verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Yang baru", style = MaterialTheme.typography.labelLargeEmphasized, color = scheme.primary)
        lines.ifEmpty { listOf("Tidak ada catatan rilis.") }.forEachIndexed { n, line ->
            Row(Modifier.appear(2 + n.coerceAtMost(4)), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.padding(top = 5.dp).size(10.dp).clip(RoundedCornerShape(4.dp)).background(scheme.primary))
                Text(line)
            }
        }
    }
}

/** Catatan versi ini, hanya kalau app baru saja diperbarui. */
private fun whatsNew(c: Context, prefs: SharedPreferences, version: String): List<String> {
    val info = c.packageManager.getPackageInfo(c.packageName, 0)
    val seen = prefs.getString("seen", null)
    val updated = if (seen == null) info.lastUpdateTime > info.firstInstallTime else seen != version
    val lines = if (updated) runCatching { notes(c.assets.open("changelogs.txt").bufferedReader().use { it.readText() }) }.getOrDefault(emptyList()) else emptyList()
    if (lines.isEmpty()) prefs.edit().putString("seen", version).apply()
    return lines
}

@Composable private fun NewsSheet(version: String, lines: List<String>, close: () -> Unit) {
    val scope = rememberCoroutineScope()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = close, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.appear(0)) { FunShape(96.dp) { Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer) } }
            Column(Modifier.appear(1), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Sudah diperbarui", style = MaterialTheme.typography.headlineSmallEmphasized)
                Text("GlimGo v$version", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            NotesCard(lines)
            Button(onClick = { scope.launch { sheet.hide() }.invokeOnCompletion { close() } }, shapes = ButtonDefaults.shapes(),
                modifier = Modifier.appear(3).fillMaxWidth().height(60.dp)) { Text("Oke, mengerti") }
        }
    }
}

/** Dipasang di Beranda: "Yang baru" sekali sehabis update, lalu tawaran sekali untuk tiap versi yang lebih baru. */
@Composable fun UpdatePopups(prefs: SharedPreferences, busy: Boolean) {
    val c = LocalContext.current
    val version = remember { c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: "?" }
    var news by remember { mutableStateOf(whatsNew(c, prefs, version)) }
    var offer by remember { mutableStateOf<Release?>(null) }
    LaunchedEffect(Unit) {
        // diam saja kalau tidak ada internet
        val r = runCatching { withContext(Dispatchers.IO) { latest(repo(c)) } }.getOrNull() ?: return@LaunchedEffect
        if (number(r.tag) > number(version) && prefs.getString("offered", "") != r.tag) offer = r
    }
    if (busy) return
    if (news.isNotEmpty()) NewsSheet(version, news) { prefs.edit().putString("seen", version).apply(); news = emptyList() }
    else offer?.let { r -> UpdateBody(version, r) { prefs.edit().putString("offered", r.tag).apply(); offer = null } }
}

@Composable fun UpdateSheet(version: String, close: () -> Unit) = UpdateBody(version, null, close)

@Composable private fun UpdateBody(version: String, known: Release?, close: () -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf(if (known == null) Phase.Check else Phase.Found) }
    var found by remember { mutableStateOf(known) }
    var progress by remember { mutableFloatStateOf(0f) }
    var job by remember { mutableStateOf<Job?>(null) }
    var downloadFailed by remember { mutableStateOf(false) }
    val file = remember { File(c.cacheDir, "apk").apply { mkdirs() }.resolve("GlimGo.apk") }
    fun check() {
        job?.cancel()
        job = scope.launch {
            step = Phase.Check; downloadFailed = false
            runCatching { withContext(Dispatchers.IO) { latest(repo(c)) } }
                .onSuccess { found = it; step = if (it != null && number(it.tag) > number(version)) Phase.Found else Phase.Latest }
                .onFailure { if (isActive) step = Phase.Fail }
        }
    }
    fun download() {
        val release = found ?: return
        job?.cancel()
        job = scope.launch {
            step = Phase.Load; progress = 0f; downloadFailed = false
            runCatching {
                withContext(Dispatchers.IO) {
                    val h = connect(release.apk)
                    val total = h.contentLengthLong
                    h.inputStream.use { input -> file.outputStream().use { out ->
                        val buf = ByteArray(65536); var done = 0L
                        while (true) {
                            val n = input.read(buf)
                            ensureActive() // setelah baca, supaya unduhan yang dibatalkan tidak menulis lagi
                            if (n < 0) break
                            out.write(buf, 0, n); done += n
                            if (total > 0) progress = done.toFloat() / total
                        }
                        require(total <= 0 || done == total)
                    } }
                }
            }.onSuccess { step = Phase.Ready }.onFailure { if (isActive) { downloadFailed = true; step = Phase.Fail } }
        }
    }
    fun install() {
        if (!c.packageManager.canRequestPackageInstalls()) {
            c.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}")))
            return
        }
        val uri = FileProvider.getUriForFile(c, "${c.packageName}.files", file)
        c.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }
    LaunchedEffect(Unit) { if (known == null) check() }

    val scheme = MaterialTheme.colorScheme
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    fun dismiss() { scope.launch { sheet.hide() }.invokeOnCompletion { close() } } // turun dulu, baru dilepas
    ModalBottomSheet(onDismissRequest = close, sheetState = sheet,
        containerColor = scheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val busy = step == Phase.Check || step == Phase.Load
            val fail = step == Phase.Fail
            // putaran berhenti mulus ke posisi tegak, tidak melompat
            val spin = remember { Animatable(0f) }
            LaunchedEffect(busy) {
                if (busy) while (true) spin.animateTo(spin.value + 360f, tween(2400, easing = LinearEasing))
                else spin.animateTo(ceil(spin.value / 360f) * 360f, spring(.8f, Spring.StiffnessLow))
            }
            // tiap ganti tahap: bentuk morph dan membal
            var morphs by remember { mutableIntStateOf(0) }
            val pop = remember { Animatable(1f) }
            LaunchedEffect(step) { morphs++; pop.animateTo(1f, spring(.35f, Spring.StiffnessMediumLow), initialVelocity = -3f) }
            val loop = rememberInfiniteTransition(label = "loop")
            val bob by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bob")
            Box(Modifier.graphicsLayer { rotationZ = spin.value; scaleX = pop.value; scaleY = pop.value }) {
                FunShape(96.dp, turns = morphs, fill = if (fail) scheme.errorContainer else scheme.primaryContainer) {
                    Box(Modifier.graphicsLayer { rotationZ = -spin.value; translationY = if (step == Phase.Load) (bob * 8f - 4f).dp.toPx() else 0f }) {
                        AnimatedContent(step, transitionSpec = {
                            (scaleIn(spring(.45f, Spring.StiffnessMedium), initialScale = .3f) + fadeIn()) togetherWith (scaleOut(targetScale = .3f) + fadeOut())
                        }, label = "icon") { s ->
                            Icon(when (s) {
                                Phase.Check -> Icons.Rounded.Refresh; Phase.Found, Phase.Load -> Icons.Rounded.Download
                                Phase.Latest, Phase.Ready -> Icons.Rounded.Check; Phase.Fail -> Icons.Rounded.PriorityHigh
                            }, null, Modifier.size(44.dp), tint = if (s == Phase.Fail) scheme.onErrorContainer else scheme.onPrimaryContainer)
                        }
                    }
                }
            }
            AnimatedContent(step, Modifier.fillMaxWidth(), transitionSpec = { replaceSpec() }, label = "update") { s ->
                Column(Modifier.fillMaxWidth().blurReplace(this, text = false), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(when (s) {
                            Phase.Check -> "Mengecek…"; Phase.Latest -> "Sudah terbaru"; Phase.Found -> "Ada versi baru"
                            Phase.Load -> "Mengunduh"; Phase.Ready -> "Siap dipasang"
                            Phase.Fail -> if (downloadFailed) "Unduhan gagal" else "Tidak bisa mengecek"
                        }, style = MaterialTheme.typography.headlineSmallEmphasized, textAlign = TextAlign.Center)
                        Text(when (s) {
                            Phase.Check -> "Lagi tanya ke GitHub"
                            Phase.Found -> found?.size?.takeIf { it > 0 }?.let { "${mb(it.toFloat())} MB" } ?: "Siap diunduh"
                            Phase.Load -> "Jangan tutup lembar ini"
                            Phase.Ready -> "Android akan minta konfirmasi"
                            Phase.Latest -> "Terpasang v$version"
                            Phase.Fail -> if (downloadFailed) "Periksa internet, lalu coba lagi" else "Periksa internet. Repo juga harus publik"
                        }, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    }
                    if (s == Phase.Found || s == Phase.Load || s == Phase.Ready)
                        Row(Modifier.appear(0), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            VersionChip("v$version", scheme.surfaceContainerHighest)
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, "ke", Modifier.graphicsLayer { translationX = (bob * 4f - 2f).dp.toPx() }, tint = scheme.primary)
                            VersionChip(found?.tag.orEmpty(), scheme.primaryContainer)
                        }
                    if (s == Phase.Found) NotesCard(notes(found?.notes.orEmpty()), Modifier.appear(1))
                    if (s == Phase.Load) Surface(Modifier.appear(1).fillMaxWidth(), shape = PanelShape, color = scheme.surfaceContainerLowest) {
                        val smooth by animateFloatAsState(progress, tween(300, easing = FastOutSlowInEasing), label = "progress")
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                                Text("${(smooth * 100).toInt()}%", style = MaterialTheme.typography.displayMediumEmphasized)
                                val size = found?.size ?: 0L
                                if (size > 0) Text("${mb(smooth * size)} / ${mb(size.toFloat())} MB", color = scheme.onSurfaceVariant)
                            }
                            LinearWavyProgressIndicator(progress = { smooth }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                    Column(Modifier.appear(3), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val action = when (s) {
                            Phase.Found -> "Unduh sekarang"; Phase.Ready -> "Pasang sekarang"; Phase.Latest -> "Cek lagi"
                            Phase.Fail -> "Coba lagi"; else -> null
                        }
                        if (action != null) Button(onClick = {
                                when { s == Phase.Found -> download(); s == Phase.Ready -> install(); s == Phase.Fail && downloadFailed -> download(); else -> check() }
                            }, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth().height(60.dp)) { Text(action) }
                        TextButton(onClick = { if (s == Phase.Load) { job?.cancel(); step = Phase.Found } else dismiss() },
                            shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth().height(48.dp)) {
                            Text(when (s) { Phase.Load -> "Batalkan"; Phase.Found, Phase.Ready -> "Nanti saja"; else -> "Tutup" })
                        }
                    }
                }
            }
        }
    }
}
