package id.touring.app

import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.IntSize
import kotlin.math.ceil
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider

/** Isi yang akan tampak buram di balik elemen kaca. Elemen kaca tidak boleh berada di dalam sumbernya sendiri. */
class Backdrop(val layer: GraphicsLayer) { var origin by mutableStateOf(Offset.Zero) }

@Composable fun rememberBackdrop(): Backdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { Backdrop(layer) }
}

fun Modifier.source(b: Backdrop) = onGloballyPositioned { b.origin = it.positionInRoot() }.drawWithContent {
    b.layer.record { this@drawWithContent.drawContent() }
    drawLayer(b.layer)
}

/** Blur dihitung pada 1/SHRINK resolusi: piksel yang diolah 16x lebih sedikit, hasil buramnya mirip. */
private const val SHRINK = 4f

/** Blur asli mulai Android 12; di bawahnya warna hampir pekat. */
@Composable fun Modifier.glass(b: Backdrop, shape: Shape, tint: Color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = .65f), radius: Dp = 28.dp): Modifier {
    if (Build.VERSION.SDK_INT < 31) return clip(shape).background(tint.copy(alpha = .96f))
    val blurred = rememberGraphicsLayer()
    var at by remember { mutableStateOf(Offset.Zero) }
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { radius.toPx() / SHRINK }
    val effect = remember(px) { BlurEffect(px, px, TileMode.Clamp) }
    return onGloballyPositioned { at = it.positionInRoot() }.clip(shape).drawBehind {
        blurred.renderEffect = effect
        val small = IntSize(ceil(size.width / SHRINK).toInt().coerceAtLeast(1), ceil(size.height / SHRINK).toInt().coerceAtLeast(1))
        blurred.record(size = small) {
            scale(1f / SHRINK, Offset.Zero) { translate(b.origin.x - at.x, b.origin.y - at.y) { drawLayer(b.layer) } }
        }
        scale(SHRINK, Offset.Zero) { drawLayer(blurred) }
        drawRect(tint)
    }
}

/** Memburamkan layar di belakang dialog (Android 12+). Panggil dari dalam isi dialog. */
@Composable fun BlurBehind() {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window
    SideEffect {
        if (Build.VERSION.SDK_INT >= 31 && window != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.apply { blurBehindRadius = 48 }
        }
    }
}
