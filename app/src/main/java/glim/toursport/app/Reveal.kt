package glim.toursport.app

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Gerak buka kartu: cepat di awal, mendarat pelan, tanpa membal. */
val Expand = CubicBezierEasing(.2f, 0f, 0f, 1f)

/** Letak elemen untuk animasi buka kartu. Hanya dibaca saat animasi dimulai, jadi bukan state. */
class Spots {
    var root: LayoutCoordinates? = null
    var hero: LayoutCoordinates? = null
    val cards = HashMap<String, LayoutCoordinates>()
    val icons = HashMap<String, LayoutCoordinates>()

    fun rect(x: LayoutCoordinates?): Rect? {
        val r = root ?: return null
        return if (x != null && r.isAttached && x.isAttached) r.localBoundingBoxOf(x, clipBounds = false) else null
    }
}

/**
 * Halaman yang tumbuh dari kartu [from]: warnanya pekat, bingkainya membesar sampai selayar.
 * Isi tidak diskalakan, jadi tidak pernah gepeng atau bertumpuk. Tanpa kartu asal, cukup memudar.
 */
fun Modifier.reveal(from: () -> Rect?, progress: () -> Float, start: Color, end: Color): Modifier = graphicsLayer {
    val p = progress()
    val card = from()
    if (card == null) alpha = p
    else {
        alpha = (p / .08f).coerceIn(0f, 1f) // pudar singkat saja, supaya daftar di belakang tidak tembus
        if (p < 1f) {
            val bounds = lerp(card, Rect(0f, 0f, size.width, size.height), p)
            val corner = CornerRadius(32.dp.toPx() * (1f - p))
            shape = object : Shape {
                override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
                    Outline.Rounded(RoundRect(bounds, corner))
            }
            clip = true
        }
    }
}.drawBehind { drawRect(lerp(start, end, (progress() / .7f).coerceIn(0f, 1f))) }
    .pointerInput(Unit) {} // sentuhan tidak tembus ke daftar di belakangnya

/** Ikon cookie yang pindah dari kartu ke kepala halaman sambil membesar dan berputar. */
@Composable fun FlyingIcon(car: Boolean, from: Rect, to: Rect, progress: () -> Float) {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.layout { measurable, _ ->
        val r = lerp(from, to, progress())
        val side = r.width.roundToInt()
        val placeable = measurable.measure(Constraints.fixed(side, side))
        layout(side, side) { placeable.place(r.left.roundToInt(), r.top.roundToInt()) }
    }, contentAlignment = Alignment.Center) {
        val cookie = MaterialShapes.Cookie9Sided.toShape()
        Box(Modifier.matchParentSize().graphicsLayer { rotationZ = 90f * progress() }.background(scheme.surface, cookie))
        Icon(if (car) Icons.Rounded.DirectionsCar else Icons.Rounded.TwoWheeler, null, Modifier.fillMaxSize(.5f), tint = scheme.onSurface)
    }
}
