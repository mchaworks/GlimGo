package glim.toursport.app

import android.animation.*
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.animation.LinearInterpolator
import android.view.animation.PathInterpolator
import android.window.SplashScreenView
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Rect
import kotlin.math.*

object Splash {
    var logo: Rect? = null
    var from by mutableStateOf("r") // asal kartu yang dibuka
    var ready by mutableStateOf(Build.VERSION.SDK_INT < 31)
    var flying by mutableStateOf(false)
    var landed by mutableIntStateOf(0)
}

/** Pegas teredam: melewati tujuan sedikit, lalu menetap di 1. */
fun settle(t: Float, damping: Float, freq: Float): Float {
    if (t <= 0f) return 0f
    val k = sqrt(1 - damping * damping)
    return 1 - exp(-damping * freq * t) * (cos(freq * k * t) + damping / k * sin(freq * k * t))
}

private const val FLIGHT = 780f // ms

/** Lebar gambar logo yang benar-benar tampil di splash (tiap HP bisa beda), diukur dari pikselnya. */
private fun markWidth(icon: View): Float {
    val fallback = icon.width * LOGO_PART
    return runCatching {
        val shot = Bitmap.createBitmap(icon.width, icon.height, Bitmap.Config.ARGB_8888)
        icon.draw(Canvas(shot))
        val row = IntArray(shot.width)
        var left = shot.width; var right = -1
        for (y in 0 until shot.height) {
            shot.getPixels(row, 0, shot.width, 0, y, shot.width, 1)
            for (x in row.indices) if (row[x] ushr 24 > 127) { left = min(left, x); right = max(right, x) }
        }
        shot.recycle()
        if (right < left) fallback else (right - left + 1).toFloat()
    }.getOrDefault(fallback)
}

private const val LOGO_PART = .45f // lebar gambar dibanding kanvas logo.xml

@android.annotation.TargetApi(31)
fun splashExit(view: SplashScreenView) {
    var waited = 0
    fun begin() {
        Splash.ready = true
        val icon = view.iconView; val to = Splash.logo?.takeUnless { it.isEmpty }
        // tunggu layout sebentar kalau posisi logo belum ada
        if (icon != null && to == null && waited++ < 8) { view.postOnAnimation { begin() }; return }
        if (icon == null || to == null) { view.animate().alpha(0f).setDuration(300).withEndAction { view.remove() }.start(); return }
        Splash.flying = true
        val at = IntArray(2); icon.getLocationInWindow(at)
        val dx = to.center.x - at[0] - icon.width / 2f; val dy = to.center.y - at[1] - icon.height / 2f
        val end = to.width * LOGO_ZOOM * LOGO_PART / markWidth(icon)
        val ease = PathInterpolator(.62f, 0f, .2f, 1f)
        fun progress(ms: Float) = ease.getInterpolation(((ms - 100f) / (FLIGHT - 100f)).coerceIn(0f, 1f))
        // lintasan Bezier: naik dulu, lalu membelok ke tujuan
        fun x(p: Float) = 2 * (1 - p) * p * dx * .05f + p * p * dx
        fun y(p: Float) = 2 * (1 - p) * p * dy * .7f + p * p * dy
        val shader = if (Build.VERSION.SDK_INT >= 33) motionShader() else null
        ValueAnimator.ofFloat(0f, FLIGHT).apply {
            duration = FLIGHT.toLong(); interpolator = LinearInterpolator()
            addUpdateListener {
                val ms = it.animatedValue as Float
                val p = progress(ms)
                val crouch = if (ms < 240f) sin(ms / 240f * PI.toFloat()) * .09f else 0f // ancang-ancang
                val s = 1 + (end - 1) * p - crouch
                val tilt = -10f * sin(p * PI.toFloat())
                icon.translationX = x(p); icon.translationY = y(p); icon.scaleX = s; icon.scaleY = s; icon.rotation = tilt
                // kecepatan per 1/60 dtk (sama di layar 60 maupun 120 Hz), diubah ke koordinat lokal ikon
                val before = progress(ms - 16.7f)
                val vx = x(p) - x(before); val vy = y(p) - y(before)
                val a = -tilt * PI.toFloat() / 180f
                var bx = (vx * cos(a) - vy * sin(a)) / s; var by = (vx * sin(a) + vy * cos(a)) / s
                val long = hypot(bx, by); val max = icon.width / 5f // ruang kosong di sekeliling logo
                if (long > max) { bx *= max / long; by *= max / long }
                icon.setRenderEffect(when {
                    long < 2f -> null
                    Build.VERSION.SDK_INT >= 33 && shader != null -> motionBlur(shader, bx, by)
                    else -> RenderEffect.createBlurEffect(max(abs(bx) * .35f, .1f), max(abs(by) * .35f, .1f), Shader.TileMode.DECAL)
                })
                val fade = ((ms - 160f) / 420f).coerceIn(0f, 1f)
                view.background?.alpha = (255 * (1 - fade * fade * (3 - 2 * fade))).toInt()
            }
            var done = false
            fun finish() {
                if (done) return
                done = true
                icon.setRenderEffect(null); Splash.flying = false
                // tunggu 2 frame agar logo asli tergambar, lalu buang splash
                Handler(Looper.getMainLooper()).postDelayed({
                    icon.alpha = 0f
                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM); view.remove(); Splash.landed++
                }, 32)
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: Animator) = finish()
            })
            // pengaman: splash tidak boleh tertinggal di layar
            Handler(Looper.getMainLooper()).postDelayed({ finish() }, FLIGHT.toLong() + 600)
            start()
        }
    }
    view.post { begin() }
}

@androidx.annotation.RequiresApi(33)
private fun motionShader() = RuntimeShader("""
    uniform shader content;
    uniform float2 trail;
    half4 main(float2 p) {
        half4 sum = half4(0.0); float total = 0.0;
        for (int i = 0; i < 24; i++) {
            float k = float(i) / 23.0;
            float w = 1.0 - 0.8 * k;
            sum += content.eval(p + trail * k) * w; total += w;
        }
        return sum / total;
    }
""")

@androidx.annotation.RequiresApi(33)
private fun motionBlur(shader: RuntimeShader, x: Float, y: Float): RenderEffect {
    shader.setFloatUniform("trail", x, y)
    return RenderEffect.createRuntimeShaderEffect(shader, "content")
}
