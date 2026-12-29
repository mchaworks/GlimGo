package id.touring.app

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.*

/** Wallpaper abstrak: tiga gumpalan warna. Buram saat mengisi ([step] >= 0). */
@Composable fun Backdrop(step: Int) {
    val c = MaterialTheme.colorScheme // ikut wallpaper di Android 12+
    val open = remember { Animatable(0f) }
    LaunchedEffect(Splash.ready) { if (Splash.ready) open.animateTo(1f, tween(1200, 100, Smooth)) }
    val calm by animateFloatAsState(if (step < 0) 0f else 1f, tween(900, easing = Smooth), label = "calm")
    Canvas(Modifier.fillMaxSize().blur((56 * calm).dp)) {
        val w = size.width; val h = size.height; val o = open.value
        drawRect(c.surface)
        fun blob(color: Color, x: Float, y: Float, radius: Float, seed: Float) {
            val path = Path()
            for (i in 0..72) {
                val q = i / 72f * 2 * PI.toFloat()
                val r = radius * (.7f + .3f * o) * (1 + .12f * sin(3 * q + seed) + .07f * cos(2 * q + seed * 2))
                val px = x + r * cos(q); val py = y + r * sin(q)
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
            drawPath(path, lerp(c.surface, color, o * (1f - .3f * calm)))
        }
        blob(c.primaryContainer, w * .88f, h * .12f, w * .6f, 1f)
        blob(c.secondaryContainer, 0f, h * .42f, w * .32f, 4f)
        blob(c.tertiaryContainer, w * .92f, h * .99f, w * .52f, 2.5f)
    }
}
