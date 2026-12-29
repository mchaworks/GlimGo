package glim.toursport.app

import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.toPath
import kotlinx.coroutines.delay

/** Halaman pertama setup: logo diantar splash, sisanya menyusul bergantian. */
@Composable fun Intro(p: SharedPreferences, done: () -> Unit) {
    val c = LocalContext.current
    val pick = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) restore(c, p, uri)
            .onSuccess { Toast.makeText(c, it, Toast.LENGTH_LONG).show(); done() }
            .onFailure { Toast.makeText(c, "File cadangan tidak bisa dipulihkan", Toast.LENGTH_LONG).show() }
    }
    // Android 12+: logo sudah diantar splash, jadi diam di tempat
    val pop = remember { Animatable(if (Build.VERSION.SDK_INT >= 31) 1f else 0f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = .4f, stiffness = 220f)) }
    val scheme = MaterialTheme.colorScheme
    val screen = LocalVisibility.current

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 32.dp, vertical = 24.dp)) {
        FilledTonalButton(
            onClick = { pick.launch(arrayOf("application/json", "application/octet-stream")) },
            shapes = ButtonDefaults.shapes(),
            colors = ButtonDefaults.filledTonalButtonColors(containerColor = scheme.onSurface.copy(alpha = .12f), contentColor = scheme.onSurface),
            contentPadding = PaddingValues(horizontal = 24.dp),
            modifier = Modifier.blurReplace(screen, text = false).rise(900, -32f).heightIn(48.dp),
        ) {
            Icon(Icons.Rounded.Restore, null)
            Text("Pulihkan data", Modifier.padding(start = 12.dp))
        }
        // bisa digulir supaya aman di layar pendek atau huruf besar
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Bottom) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // jangan bungkus logo dengan animasi posisi: splash mengukur letaknya sejak awal
                Logo(56.dp, Modifier.glide("logo").graphicsLayer { scaleX = pop.value; scaleY = pop.value; rotationZ = (1f - pop.value) * -90f })
                Spacer(Modifier.width(4.dp))
                ShapeRow()
            }
            Spacer(Modifier.height(24.dp))
            val title = MaterialTheme.typography.displaySmallEmphasized.copy(fontSize = 40.sp, lineHeight = 48.sp)
            Column(Modifier.blurReplace(screen)) {
                Text("Selamat datang", Modifier.rise(760), style = title)
                Text("di GlimGo", Modifier.rise(840), style = title)
            }
            Box(Modifier.padding(top = 16.dp).blurReplace(screen)) {
                Text("Catat setiap perjalananmu. Kita siapkan dulu, sebentar saja.",
                    Modifier.rise(920), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(72.dp))
        Row(Modifier.rise(1000, 56f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            OutlinedIconButton(
                onClick = { runCatching { c.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } },
                shapes = IconButtonDefaults.shapes(),
                border = BorderStroke(2.dp, scheme.onSurface),
                modifier = Modifier.size(64.dp),
            ) { Icon(Icons.Rounded.AccessibilityNew, "Aksesibilitas", tint = scheme.onSurface) }
            Button(onClick = done, shapes = ButtonDefaults.shapesFor(ButtonDefaults.MediumContainerHeight),
                modifier = Modifier.glide("cta").weight(1f).heightIn(64.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, null)
                Text("Mulai", Modifier.padding(start = 12.dp), style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}

/** Muncul dari bawah (atau atas bila [from] negatif) setelah splash mulai pergi. */
@Composable private fun Modifier.rise(after: Int, from: Float = 28f): Modifier {
    val t = remember { Animatable(0f) }
    LaunchedEffect(Splash.ready) {
        if (Splash.ready) { delay(after.toLong()); t.animateTo(1f, spring(dampingRatio = .7f, stiffness = 200f)) }
    }
    return graphicsLayer { alpha = t.value.coerceIn(0f, 1f); translationY = (1f - t.value) * from.dp.toPx() }
}

/** Empat bentuk M3 Expressive, terus berubah bentuk selama sambutan tampil. */
@Composable private fun ShapeRow() {
    val kinds = listOf(MaterialShapes.Cookie9Sided, MaterialShapes.Circle, MaterialShapes.Triangle, MaterialShapes.Square)
    var turn by remember { mutableIntStateOf(0) }
    val t = remember { Animatable(0f) }
    // tiap putaran, setiap posisi berubah ke bentuk tetangganya
    val morphs = remember(turn) { List(4) { Morph(kinds[(it + turn) % 4], kinds[(it + turn + 1) % 4]) } }
    LaunchedEffect(Splash.ready) {
        if (!Splash.ready) return@LaunchedEffect
        delay(1600)
        while (true) {
            t.animateTo(1f, spring(dampingRatio = .65f, stiffness = 180f))
            delay(700)
            turn = (turn + 1) % 4
            t.snapTo(0f)
        }
    }
    val color = MaterialTheme.colorScheme.primary
    val path = remember { android.graphics.Path() }
    morphs.forEachIndexed { i, morph ->
        Box((if (i == 0) Modifier.glide("w-shape") else Modifier).rise(620 + i * 90, 16f).size(30.dp).drawBehind {
            morph.toPath(t.value, path)
            scale(size.width, size.height, Offset.Zero) { drawPath(path.asComposePath(), color) }
        })
    }
}
