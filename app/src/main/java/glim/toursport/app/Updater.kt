package glim.toursport.app

import android.content.*
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private class Release(val tag: String, val notes: String, val apk: String)
private enum class Phase { Check, Latest, Found, Load, Ready, Fail }

private fun number(v: String) = v.removePrefix("v").split(".").let { p -> (0..2).fold(0) { n, i -> n * 100 + (p.getOrNull(i)?.toIntOrNull() ?: 0) } }
private fun connect(url: String) = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 15000; readTimeout = 30000; setRequestProperty("User-Agent", "GlimGo") }

/** null = belum ada rilis. */
private fun latest(repo: String): Release? {
    val h = connect("https://api.github.com/repos/$repo/releases/latest")
    if (h.responseCode == 404) return null
    val o = JSONObject(h.inputStream.bufferedReader().use { it.readText() })
    val a = o.getJSONArray("assets")
    val apk = (0 until a.length()).map { a.getJSONObject(it) }.first { it.getString("name").endsWith(".apk") }
    return Release(o.getString("tag_name"), o.optString("body"), apk.getString("browser_download_url"))
}

@Composable fun UpdateSheet(version: String, close: () -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf(Phase.Check) }
    var found by remember { mutableStateOf<Release?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var error by remember { mutableStateOf("") }
    val file = remember { File(c.cacheDir, "apk").apply { mkdirs() }.resolve("GlimGo.apk") }
    fun check() = scope.launch {
        step = Phase.Check
        val repo = c.packageManager.getApplicationInfo(c.packageName, PackageManager.GET_META_DATA).metaData?.getString("repo").orEmpty()
        runCatching { withContext(Dispatchers.IO) { latest(repo) } }
            .onSuccess { found = it; step = if (it != null && number(it.tag) > number(version)) Phase.Found else Phase.Latest }
            .onFailure { error = "Tidak bisa mengecek. Periksa internet; repo harus publik."; step = Phase.Fail }
    }
    fun download() = scope.launch {
        step = Phase.Load; progress = 0f
        runCatching {
            withContext(Dispatchers.IO) {
                val h = connect(found!!.apk)
                val total = h.contentLengthLong
                h.inputStream.use { input -> file.outputStream().use { out ->
                    val buf = ByteArray(65536); var done = 0L
                    while (true) {
                        ensureActive()
                        val n = input.read(buf); if (n < 0) break
                        out.write(buf, 0, n); done += n
                        if (total > 0) progress = done.toFloat() / total
                    }
                    require(total <= 0 || done == total)
                } }
            }
        }.onSuccess { step = Phase.Ready }.onFailure { error = "Unduhan gagal, coba lagi."; step = Phase.Fail }
    }
    fun install() {
        if (!c.packageManager.canRequestPackageInstalls()) {
            c.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}")))
            return
        }
        val uri = FileProvider.getUriForFile(c, "${c.packageName}.files", file)
        c.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }
    LaunchedEffect(Unit) { check() }
    ModalBottomSheet(onDismissRequest = close) {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val spin by rememberInfiniteTransition(label = "spin").animateFloat(0f, 360f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "turn")
            val busy = step == Phase.Check || step == Phase.Load
            Box(Modifier.graphicsLayer { rotationZ = if (busy) spin else 0f }) {
                FunShape(104.dp) { Icon(if (step == Phase.Latest || step == Phase.Ready) Icons.Rounded.Check else Icons.Rounded.SystemUpdate, null,
                    Modifier.size(44.dp).graphicsLayer { rotationZ = if (busy) -spin else 0f }) }
            }
            AnimatedContent(step, transitionSpec = { replaceSpec() }, label = "update") { s ->
                Column(Modifier.fillMaxWidth().blurReplace(this), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(when (s) {
                        Phase.Check -> "Mengecek…"; Phase.Latest -> "Sudah versi terbaru"; Phase.Found -> "${found?.tag} tersedia"
                        Phase.Load -> "Mengunduh…"; Phase.Ready -> "Siap dipasang"; Phase.Fail -> "Gagal"
                    }, style = MaterialTheme.typography.headlineSmallEmphasized)
                    Text(when (s) {
                        Phase.Found -> found?.notes.orEmpty(); Phase.Fail -> error; Phase.Load -> "${(progress * 100).toInt()}%"
                        Phase.Ready -> "Android akan minta konfirmasi"; else -> "Terpasang: v$version"
                    }, textAlign = TextAlign.Center)
                    if (s == Phase.Load) LinearWavyProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    val action = when (s) { Phase.Found -> "Unduh"; Phase.Ready -> "Pasang sekarang"; Phase.Fail -> "Coba lagi"; else -> null }
                    if (action != null) Button(onClick = { when (s) { Phase.Found -> download(); Phase.Ready -> install(); else -> check() } },
                        shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth().height(56.dp)) { Text(action) }
                }
            }
        }
    }
}
