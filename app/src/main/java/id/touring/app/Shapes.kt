package id.touring.app

import androidx.compose.animation.*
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

@Composable fun Modifier.shared(key: Any): Modifier {
    val scope = LocalShared.current ?: return this
    val visibility = LocalVisibility.current ?: return this
    return with(scope) { this@shared.sharedBounds(rememberSharedContentState(key), visibility) }
}
