package id.touring.app

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.Dp

enum class Pose { Wave, Ride, Fuel }

private val Purple = Color(0xFF8E7AC8); private val Deep = Color(0xFF4A3B75); private val Cream = Color(0xFFFFF4EC)
private val Pink = Color(0xFFFF8FAB); private val Sun = Color(0xFFFFD95A); private val Ink = Color(0xFF2A1F47)

private fun p(d: String) = PathParser().parsePathString(d).toPath()
private val body = p("M120 42C176 42 198 90 198 136C198 190 164 212 120 212C76 212 42 190 42 136C42 90 64 42 120 42Z")
private val face = p("M58 128C58 94 94 90 120 108C146 90 182 94 182 128C182 166 156 182 120 182C84 182 58 166 58 128Z")
private val helmet = p("M50 102C48 20 192 20 190 102C150 80 90 80 50 102Z")
private val shine = p("M70 68Q80 48 102 42")
private val star = p("M120 49l5 10 11 1.5-8 8 2 11-10-5-10 5 2-11-8-8 11-1.5Z")
private val wings = p("M56 132C22 96 0 112 8 132C14 150 40 150 56 140ZM184 132C218 96 240 112 232 132C226 150 200 150 184 140Z")
private val antenna = p("M98 48Q90 14 70 20M142 48Q150 14 170 20")
private val happy = p("M82 131q12-15 24 0M134 131q12-15 24 0")
private val mouth = p("M108 147Q120 170 132 147Z")
private val waveArm = p("M58 158Q30 148 24 120"); private val restArm = p("M182 162Q194 174 190 188")
private val rideArms = p("M66 164Q62 178 82 176M174 164Q178 178 158 176")
private val fuelArms = p("M66 166Q70 196 96 196M174 166Q170 196 144 196")
private val scooter = p("M40 218Q46 182 84 190L96 208H146Q158 180 192 192Q208 202 204 218Z")
private val handle = p("M80 176H160M120 178V194"); private val wind = p("M214 140h18M212 214h22")
private val cap = p("M106 182v-9h28v9"); private val drop = p("M120 187q-11 13-8 18a9 9 0 0016 0q3-5-8-18Z")
private val heart = p("M0 0c-16-10-10-24 0-16c10-8 16 6 0 16Z")

private fun line(w: Float) = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round)
private fun DrawScope.oval(c: Color, x: Float, y: Float, rx: Float, ry: Float, alpha: Float = 1f) =
    drawOval(c, Offset(x - rx, y - ry), Size(rx * 2, ry * 2), alpha)

@Composable private fun InfiniteTransition.loop(ms: Int, mode: RepeatMode = RepeatMode.Reverse) =
    animateFloat(0f, 1f, infiniteRepeatable(tween(ms, easing = if (mode == RepeatMode.Reverse) FastOutSlowInEasing else LinearEasing), mode), label = "glim")

/** Maskot Glim. moving = false bikin skuternya diam. */
@Composable fun Glim(pose: Pose, size: Dp, modifier: Modifier = Modifier, moving: Boolean = true) {
    val t = rememberInfiniteTransition(label = "glim")
    val bob by t.loop(1200); val flap by t.loop(220); val wave by t.loop(450)
    val spin by t.loop(600, RepeatMode.Restart); val float by t.loop(2000, RepeatMode.Restart)
    val eye by t.animateFloat(1f, 1f, infiniteRepeatable(keyframes { durationMillis = 3600; 1f at 3300; .1f at 3450 }), label = "blink")
    Canvas(modifier.size(size).semantics { contentDescription = "Glim, maskot Glimtour" }) {
        val k = this.size.width / 260f
        withTransform({ scale(k, k, Offset.Zero); translate(10f, 10f) }) {
            oval(Deep, 120f, 232f, 60f - 12f * bob, 7f, .15f)
            val lift = if (pose == Pose.Ride) (if (moving) -4f * wave else 0f) else -10f * bob
            translate(top = lift) {
                drawCircle(Sun, 32f + 9f * bob, Offset(190f, 180f), alpha = .35f)
                drawCircle(Sun, 22f, Offset(186f, 178f)); drawCircle(Color.White, 5f, Offset(194f, 171f))
                scale(1f - .14f * flap, 1f, Offset(120f, 138f)) { drawPath(wings, Color(0xFFD8F1FF)); drawPath(wings, Deep, style = line(3.5f)) }
                if (pose != Pose.Ride) { oval(Deep, 94f, 210f, 18f, 11f); oval(Deep, 146f, 210f, 18f, 11f) }
                rotate(-6f + 12f * bob, Offset(120f, 66f)) {
                    drawPath(antenna, Deep, style = line(5f))
                    listOf(68f, 172f).forEach { drawCircle(Sun, 9f, Offset(it, 21f)); drawCircle(Deep, 9f, Offset(it, 21f), style = line(3f)) }
                }
                drawPath(body, Purple); drawPath(face, Cream)
                drawPath(helmet, Pink); drawPath(helmet, Color(0xFFD9567A), style = line(4f))
                drawPath(shine, Color.White, alpha = .7f, style = line(7f))
                drawPath(star, Sun); drawPath(star, Color.White, style = line(2.5f))
                if (pose == Pose.Ride) drawPath(happy, Ink, style = line(6f))
                else listOf(94f, 146f).forEach { x ->
                    scale(1f, eye, Offset(x, 130f)) {
                        oval(Ink, x, 129f, 12f, 15f)
                        drawCircle(Color.White, 5.5f, Offset(x + 4, 123f)); drawCircle(Color.White, 2.5f, Offset(x - 4, 136f))
                    }
                }
                oval(Pink, 76f, 151f, 12f, 7f, .55f); oval(Pink, 164f, 151f, 12f, 7f, .55f)
                drawPath(mouth, Color(0xFF7A2E4E)); oval(Pink, 120f, 156f, 6f, 3f)
                when (pose) {
                    Pose.Wave -> { rotate(28f * wave, Offset(58f, 158f)) { drawPath(waveArm, Purple, style = line(18f)) }; drawPath(restArm, Purple, style = line(18f)) }
                    Pose.Ride -> {
                        drawPath(scooter, Color(0xFF5CC9B5)); drawPath(rideArms, Purple, style = line(18f)); drawPath(handle, Deep, style = line(7f))
                        listOf(66f, 178f).forEach { x ->
                            drawCircle(Ink, 17f, Offset(x, 222f))
                            rotate(if (moving) spin * 360f else 0f, Offset(x, 222f)) {
                                drawLine(Cream, Offset(x - 9, 222f), Offset(x + 9, 222f), 3f); drawLine(Cream, Offset(x, 213f), Offset(x, 231f), 3f)
                            }
                        }
                        if (moving) translate(left = -10f + 32f * spin) { drawPath(wind, Deep, alpha = 1f - spin, style = line(5f)) }
                    }
                    Pose.Fuel -> {
                        drawPath(cap, Deep, style = line(7f))
                        drawRoundRect(Color(0xFFFF6F61), Offset(92f, 180f), Size(56f, 42f), CornerRadius(12f))
                        drawPath(drop, Sun); drawPath(fuelArms, Purple, style = line(18f))
                        listOf(22f to 0f, 212f to .5f).forEach { (x, late) ->
                            val f = (float + late) % 1f
                            translate(x, 120f - 70f * f) { drawPath(heart, Pink, alpha = 1f - f) }
                        }
                    }
                }
            }
        }
    }
}
