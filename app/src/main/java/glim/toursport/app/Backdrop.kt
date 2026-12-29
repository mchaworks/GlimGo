package glim.toursport.app

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlin.math.*

/** Wallpaper: tiga cahaya gradasi radial, tanpa blur. Lebih redup saat mengisi ([step] >= 0). */
@Composable fun Backdrop(step: Int) {
    val c = MaterialTheme.colorScheme // ikut wallpaper di Android 12+
    val open = remember { Animatable(0f) }
    LaunchedEffect(Splash.ready) { if (Splash.ready) open.animateTo(1f, tween(1200, 100, Smooth)) }
    val calm by animateFloatAsState(if (step < 0) 0f else 1f, tween(900, easing = Smooth), label = "calm")
    // sambutan: berputar terus. Setup: maju/mundur seperempat putaran tiap halaman.
    val angle = remember { Animatable(0f) }
    var base by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(step, Splash.ready) {
        if (!Splash.ready) return@LaunchedEffect
        if (step < 0) while (true) angle.animateTo(angle.value + 360f, tween(16000, easing = LinearEasing))
        else {
            val from = base ?: (ceil(angle.value / 90f) * 90f).also { base = it }
            angle.animateTo(from + (step + 1) * 90f, tween(900, easing = Smooth))
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width; val h = size.height; val o = open.value
        drawRect(c.surface)
        fun glow(color: Color, x: Float, y: Float, radius: Float) {
            // geser pusat cahaya mengikuti lintasan elips mengelilingi tengah layar
            val dx = x / (w / 2) - 1; val dy = y / (h / 2) - 1
            val q = atan2(dy, dx) + angle.value * (PI.toFloat() / 180f)
            val d = hypot(dx, dy)
            val center = Offset(w / 2 * (1 + d * cos(q)), h / 2 * (1 + d * sin(q)))
            val r = radius * (.7f + .3f * o)
            val a = o * (.55f - .2f * calm) // sengaja redup supaya teks tetap terbaca
            drawCircle(Brush.radialGradient(0f to color.copy(alpha = a), .45f to color.copy(alpha = a * .6f),
                1f to color.copy(alpha = 0f), center = center, radius = r), r, center)
        }
        glow(c.primaryContainer, w * .88f, h * .12f, w * .95f)
        glow(c.secondaryContainer, 0f, h * .42f, w * .65f)
        glow(c.tertiaryContainer, w * .92f, h * .99f, w * .8f)
    }
}
