package id.touring.app

import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/** Sekali saja: logo meletup lalu nama app. */
@Composable fun Intro(done: () -> Unit) {
    // Android 12+: logo sudah diantar splash, jadi diam di tempat; teksnya yang menyusul
    val pop = remember { Animatable(if (android.os.Build.VERSION.SDK_INT >= 31) 1f else 0f) }
    val text = remember { Animatable(0f) }
    LaunchedEffect(Splash.ready) { if (Splash.ready) text.animateTo(1f, tween(600, 350, FastOutSlowInEasing)) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = .4f, stiffness = 220f)) }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Logo(160.dp, Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value; rotationZ = (1f - pop.value) * -90f })
            Text("glimgo", Modifier.graphicsLayer { alpha = text.value; translationY = (1 - text.value) * 24.dp.toPx() }, style = MaterialTheme.typography.displayMediumEmphasized, color = MaterialTheme.colorScheme.primary)
            Text("Catat setiap perjalananmu", Modifier.graphicsLayer { alpha = text.value; translationY = (1 - text.value) * 36.dp.toPx() }, style = MaterialTheme.typography.titleMedium)
        }
        val h = ButtonDefaults.LargeContainerHeight
        Button(onClick = done, shapes = ButtonDefaults.shapesFor(h),
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(24.dp).fillMaxWidth().heightIn(h)) {
            Text("Mulai", style = ButtonDefaults.textStyleFor(h))
        }
    }
}
