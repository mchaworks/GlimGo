package id.touring.app

import androidx.compose.foundation.background
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Blur asli dihapus: merekam dan memburamkan peta tiap frame terlalu berat. Panel kini nyaris pekat.
class Backdrop
@Composable fun rememberBackdrop() = remember { Backdrop() }
fun Modifier.source(b: Backdrop) = this
@Composable fun Modifier.glass(b: Backdrop, shape: Shape, tint: Color = MaterialTheme.colorScheme.surfaceContainer, radius: Dp = 0.dp) =
    clip(shape).background(tint.copy(alpha = .95f))
@Composable fun BlurBehind() {}
