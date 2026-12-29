package id.touring.app

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.*

/** Sudut lengkung kontinu (soft squircle). radius dibatasi otomatis untuk elemen yang kecil. */
class Squircle(private val radius: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width; val h = size.height
        val r = minOf(with(density) { radius.toPx() }, size.minDimension / 2 / 1.52866f)
        val k = floatArrayOf(1.08849f, 0f, .86841f, 0f, .63149f, .07491f, .37282f, .16906f, .16906f, .37282f,
            .07491f, .63149f, 0f, .86841f, 0f, 1.08849f, 0f, 1.52866f)
        val path = Path()
        // (cx,cy) titik sudut; (ux,uy) arah sisi datang; (vx,vy) arah sisi pergi
        fun corner(cx: Float, cy: Float, ux: Int, uy: Int, vx: Int, vy: Int) {
            fun x(i: Int) = cx + (ux * k[i] + vx * k[i + 1]) * r
            fun y(i: Int) = cy + (uy * k[i] + vy * k[i + 1]) * r
            val sx = cx + ux * 1.52866f * r; val sy = cy + uy * 1.52866f * r
            if (path.isEmpty) path.moveTo(sx, sy) else path.lineTo(sx, sy)
            for (i in k.indices step 6) path.cubicTo(x(i), y(i), x(i + 2), y(i + 2), x(i + 4), y(i + 4))
        }
        corner(w, 0f, -1, 0, 0, 1); corner(w, h, 0, -1, -1, 0)
        corner(0f, h, 1, 0, 0, -1); corner(0f, 0f, 0, 1, 1, 0)
        path.close()
        return Outline.Generic(path)
    }
}

// Hanya dua radius di seluruh aplikasi
val ControlShape = Squircle(14.dp)   // tombol, kontrol peta, kartu dalam
val PanelShape = Squircle(20.dp)     // bar pencarian, panel bawah
