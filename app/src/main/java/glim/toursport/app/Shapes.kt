package glim.toursport.app

import androidx.compose.animation.core.spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.*
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Rect
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

val ControlShape = RoundedCornerShape(24.dp)
val PanelShape = RoundedCornerShape(32.dp)
val HeaderShape = RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp)
val AppShapes = Shapes(RoundedCornerShape(16.dp), RoundedCornerShape(20.dp), RoundedCornerShape(24.dp), RoundedCornerShape(28.dp), RoundedCornerShape(36.dp))

val LocalShared = compositionLocalOf<SharedTransitionScope?> { null }
val LocalVisibility = compositionLocalOf<AnimatedVisibilityScope?> { null }

@Composable fun Modifier.shared(key: Any, visibility: AnimatedVisibilityScope? = LocalVisibility.current): Modifier {
    val scope = LocalShared.current ?: return this
    if (visibility == null) return this
    return with(scope) { this@shared.sharedBounds(rememberSharedContentState(key), visibility) }
}

private val Morphing = BoundsTransform { _, _ -> spring(dampingRatio = .86f, stiffness = 360f, visibilityThreshold = Rect.VisibilityThreshold) }

/** Morph dengan pegas halus. [panel] diukur ulang mengikuti bingkai, jadi isinya tidak gepeng. */
@Composable fun Modifier.morph(key: String, panel: Boolean = false): Modifier {
    val scope = LocalShared.current ?: return this
    val visibility = LocalVisibility.current ?: return this
    return with(scope) {
        val state = rememberSharedContentState(key)
        if (panel) this@morph.sharedBounds(state, visibility, boundsTransform = Morphing,
            resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds, clipInOverlayDuringTransition = OverlayClip(PanelShape))
        else this@morph.sharedBounds(state, visibility, boundsTransform = Morphing)
    }
}

/** Gerak setup: pelan di awal dan akhir, tanpa membal. */
val Smooth = CubicBezierEasing(.4f, 0f, .2f, 1f)
const val GLIDE = 800

/** Seperti [shared], tetapi mengalir pelan; dipakai di sambutan dan setup. */
@Composable fun Modifier.glide(key: Any, visibility: AnimatedVisibilityScope? = LocalVisibility.current): Modifier {
    val scope = LocalShared.current ?: return this
    if (visibility == null) return this
    return with(scope) {
        this@glide.sharedBounds(rememberSharedContentState(key), visibility,
            enter = fadeIn(tween(550, 200)), exit = fadeOut(tween(450)),
            boundsTransform = BoundsTransform { _, _ -> tween<Rect>(GLIDE, easing = Smooth) })
    }
}
