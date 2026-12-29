package glim.toursport.app

import android.os.Build
import androidx.compose.animation.*
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset

/** Memberi ruang gambar di luar batas elemen tanpa mengubah tata letak, supaya buram tidak terpotong kotak. */
fun Modifier.bleed(extra: Dp) = layout { measurable, constraints ->
    val e = extra.roundToPx()
    val p = measurable.measure(constraints.offset(e * 2, e * 2))
    layout((p.width - e * 2).coerceAtLeast(0), (p.height - e * 2).coerceAtLeast(0)) { p.place(-e, -e) }
}

// Angka-angka Blur Replace disalin dari Glimkey (BlurTextTokens).
private const val OUT_MS = 190
private const val IN_MS = 300
private const val IN_DELAY_MS = 70
private val OutEase = CubicBezierEasing(.2f, 0f, 0f, 1f)
private val InEase = CubicBezierEasing(.05f, .7f, .1f, 1f)
private val blurs = HashMap<Int, BlurEffect>() // satu efek per langkah 0,25 px, dipakai ulang

/**
 * Blur Replace seperti Glimkey. [text] true: memburam, memudar, mengecil, dan bergeser 5 dp ke atas.
 * [text] false (blok): tanpa buram karena terlalu berat, seperti BLOCK_BLUR = false di Glimkey.
 */
@Composable fun Modifier.blurReplace(scope: AnimatedVisibilityScope?, text: Boolean = true): Modifier {
    if (scope == null) return this
    val gone by scope.transition.animateFloat(transitionSpec = {
        if (targetState == EnterExitState.Visible) tween(IN_MS, IN_DELAY_MS, InEase) else tween(OUT_MS, easing = OutEase)
    }, label = "replace") { if (it == EnterExitState.Visible) 0f else 1f }
    val leaving = scope.transition.targetState == EnterExitState.PostExit
    return bleed(24.dp).graphicsLayer {
        val k = 1f - gone
        alpha = k * k
        scaleX = 1f - (if (text) .1f else .05f) * gone; scaleY = scaleX
        translationY = (if (leaving) -1f else 1f) * (if (text) 5.dp else 7.5.dp).toPx() * gone
        val step = Math.round(6.dp.toPx() * gone * 4f)
        renderEffect = if (text && step > 0 && Build.VERSION.SDK_INT >= 31)
            blurs.getOrPut(step) { BlurEffect(step / 4f, step / 4f, TileMode.Decal) } else null
    }.padding(24.dp)
}

/** Untuk AnimatedContent yang isinya beranimasi lewat [blurReplace]. */
// geser 1 px hanya untuk menahan isi lama sampai selesai memburam (tanpa lapisan alpha yang memotong)
fun replaceSpec() = ContentTransform(EnterTransition.None, slideOutVertically(tween(OUT_MS)) { 1 },
    sizeTransform = SizeTransform(clip = false))
