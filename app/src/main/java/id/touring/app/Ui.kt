package id.touring.app

import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.drawBehind
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.graphics.Path
import androidx.graphics.shapes.Morph
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Grup tombol tersambung M3 Expressive untuk memilih satu dari beberapa. */
@Composable fun Segments(labels: List<String>, selected: Int, modifier: Modifier = Modifier, pick: (Int) -> Unit) =
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        labels.forEachIndexed { i, n ->
            ToggleButton(checked = selected == i, onCheckedChange = { pick(i) }, modifier = Modifier.weight(1f),
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    labels.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                }, contentPadding = PaddingValues(horizontal = 6.dp)) { Text(n, maxLines = 1) }
        }
    }

/** Bentuk yang berputar dan morph saat diketuk. */
@Composable fun FunShape(size: Dp, turns: Int = 0, content: @Composable () -> Unit) {
    var taps by rememberSaveable { mutableIntStateOf(0) }
    val n = turns + taps
    val turn by animateFloatAsState(n * 135f, MaterialTheme.motionScheme.slowSpatialSpec(), label = "turn")
    val shapes = listOf(MaterialShapes.Sunny, MaterialShapes.Cookie9Sided, MaterialShapes.Clover4Leaf)
    val morph = remember(n) { Morph(shapes[(n + 2) % 3], shapes[n % 3]) }
    val t = remember(n) { Animatable(0f) }
    val spec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    LaunchedEffect(n) { t.animateTo(1f, spec) }
    val color = MaterialTheme.colorScheme.primaryContainer
    val path = remember { Path() }
    Box(Modifier.size(size).clickable(interactionSource = null, indication = null) { taps++ }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().graphicsLayer { rotationZ = turn }) {
            val w = this.size.width; val h = this.size.height
            path.rewind()
            morph.asCubics(t.value).forEachIndexed { i, c ->
                if (i == 0) path.moveTo(c.anchor0X * w, c.anchor0Y * h)
                path.cubicTo(c.control0X * w, c.control0Y * h, c.control1X * w, c.control1Y * h, c.anchor1X * w, c.anchor1Y * h)
            }
            drawPath(path, color)
        }
        content()
    }
}

@Composable fun Logo(size: Dp, modifier: Modifier = Modifier) {
    val pop = remember { Animatable(0f) }
    val ring = remember { Animatable(1f) }
    val seen = remember { Splash.landed }
    LaunchedEffect(Splash.landed) {
        if (Splash.landed == seen) return@LaunchedEffect
        launch { ring.snapTo(0f); ring.animateTo(1f, tween(900, easing = androidx.compose.animation.core.LinearOutSlowInEasing)) }
        // mendarat: gepeng dari ukuran pas (tanpa lompatan), lalu membal dan diam
        pop.snapTo(0f); pop.animateTo(0f, spring(dampingRatio = .34f, stiffness = 420f), initialVelocity = 4.2f)
    }
    val color = colorResource(R.color.ic_back)
    Surface(modifier.size(size).onGloballyPositioned { Splash.logo = it.boundsInWindow() }
        .drawBehind {
            // dua riak, yang kedua menyusul
            for (lag in listOf(0f, .25f)) {
                val t = (ring.value - lag) / (1f - lag)
                if (t > 0f && t < 1f) drawCircle(color, this.size.minDimension / 2 * (1 + t * .9f), alpha = (1 - t) * (1 - t) * .45f)
            }
        }
        .graphicsLayer { alpha = if (Splash.flying) 0f else 1f; scaleX = 1f + pop.value; scaleY = 1f - pop.value }, shape = CircleShape, color = color) {
        Icon(painterResource(R.drawable.logo), "Glimgo", Modifier.fillMaxSize().graphicsLayer { scaleX = 1.5f; scaleY = 1.5f }, tint = Color.Unspecified)
    }
}

