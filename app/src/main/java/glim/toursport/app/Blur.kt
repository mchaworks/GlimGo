package glim.toursport.app

import androidx.compose.foundation.background
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Semua panel pekat (warna solid), tanpa blur maupun tembus pandang.
class Backdrop
@Composable fun rememberBackdrop() = remember { Backdrop() }
fun Modifier.source(b: Backdrop) = this
@Composable fun Modifier.glass(b: Backdrop, shape: Shape, tint: Color = MaterialTheme.colorScheme.surfaceContainer, radius: Dp = 0.dp) =
    clip(shape).background(tint.copy(alpha = 1f))
@Composable fun BlurBehind() {}
