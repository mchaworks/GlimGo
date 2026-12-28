package id.touring.app

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/** Sekali saja: cahaya terbang masuk, meletup jadi Glim, lalu nama app muncul. */
@Composable fun Intro(done: () -> Unit) {
    val fly = remember { Animatable(0f) }
    val pop = remember { Animatable(0f) }
    var words by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        fly.animateTo(1f, tween(1100, easing = FastOutSlowInEasing))
        pop.animateTo(1f, spring(dampingRatio = .4f, stiffness = 220f))
        words = true
    }
    Box(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null) { words = true }) {
        if (pop.value == 0f) Canvas(Modifier.fillMaxSize()) {
            // jejak kunang-kunang: titik depan paling terang
            repeat(10) { i ->
                val f = (fly.value - i * .03f).coerceAtLeast(0f)
                val at = Offset(size.width * f / 2, size.height * (.9f - .5f * f) + sin(f * 3 * PI).toFloat() * 80.dp.toPx())
                drawCircle(Color(0xFFFFD95A), (14 - i).dp.toPx(), at, alpha = 1f - i * .09f)
            }
        }
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Glim(Pose.Wave, 240.dp, Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value; rotationZ = (1f - pop.value) * -90f })
            AnimatedVisibility(words, enter = fadeIn() + slideInVertically { it }) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("glimtour", style = MaterialTheme.typography.displayMediumEmphasized, color = MaterialTheme.colorScheme.primary)
                    Text("Aku Glim, teman jalanmu!", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        AnimatedVisibility(words, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(24.dp), enter = fadeIn() + scaleIn()) {
            val h = ButtonDefaults.LargeContainerHeight
            Button(onClick = done, shapes = ButtonDefaults.shapesFor(h), modifier = Modifier.fillMaxWidth().heightIn(h)) {
                Text("Kenalan yuk", style = ButtonDefaults.textStyleFor(h))
            }
        }
    }
}
