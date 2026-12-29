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
    val pop = remember { Animatable(0f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = .4f, stiffness = 220f)) }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Logo(160.dp, Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value; rotationZ = (1f - pop.value) * -90f })
            Text("glimgo", style = MaterialTheme.typography.displayMediumEmphasized, color = MaterialTheme.colorScheme.primary)
            Text("Catat setiap perjalananmu", style = MaterialTheme.typography.titleMedium)
        }
        val h = ButtonDefaults.LargeContainerHeight
        Button(onClick = done, shapes = ButtonDefaults.shapesFor(h),
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(24.dp).fillMaxWidth().heightIn(h)) {
            Text("Mulai", style = ButtonDefaults.textStyleFor(h))
        }
    }
}
