package glim.toursport.app

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import org.osmdroid.util.GeoPoint

/** Ukuran dalam satuan desain; PNG = ukuran x scale. */
private enum class Design(val label: String, val w: Int, val h: Int, val scale: Int) {
    Jejak("Jejak pelari", 360, 640, 3), Patok("Patok kilometer", 360, 640, 3), Tiket("Tiket perjalanan", 360, 640, 3),
    Raksasa("Angka raksasa", 360, 640, 3), Puncak("Puncak tanjakan", 360, 640, 3),
    Pil("Pil", 250, 72, 4), Cap("Cap cookie", 168, 168, 4), Chip("Chip tumpuk", 352, 154, 4),
    Mini("Patok mini", 130, 154, 4), PilRute("Pil rute", 372, 60, 4)
}

/** Teks kosong = data disembunyikan. */
private data class Info(val km: String, val time: String, val rate: String, val sport: String, val start: String, val end: String,
    val climb: String, val pts: List<GeoPoint>, val profile: List<Pair<Double, Double>>)

private const val MARK = "M20 84L52 64L36 54L62 40L72 45L54 55L80 65L52 89Z"
private const val WHITE = -1
private const val CREAM = 0xFFFFFDF7.toInt()

private fun <T> List<T>.thin(max: Int = 600): List<T> =
    if (size <= max) this else (size / max + 1).let { step -> filterIndexed { i, _ -> i % step == 0 || i == lastIndex } }

private fun info(t: Trip, showKm: Boolean, showTime: Boolean, showRate: Boolean, showRoute: Boolean): Info {
    val foot = sport(t.type).foot
    val ms = if (t.moving > 0) t.moving else t.sec * 1000
    val rate = if (foot) "${pace(runMs(t), t.km)} /km" else "${if (ms > 0) (t.km * 3_600_000 / ms).toInt() else 0} km/j"
    val hour = SimpleDateFormat("HH:mm", Locale.getDefault())
    return Info(
        km = if (!showKm) "" else (if (t.km < 100) "%.2f" else "%.1f").format(t.km),
        time = if (!showTime) "" else if (t.sec < 3600) mmss(t.sec * 1000) else clock(t.sec),
        rate = if (showRate) rate else "",
        sport = sport(t.type).label,
        start = if (showTime) hour.format(Date(t.begin)) else "",
        end = if (showTime) hour.format(Date(t.begin + t.sec * 1000)) else "",
        climb = t.gain?.let { "+${it.toInt()} m" } ?: "",
        pts = if (showRoute) t.pts.thin() else emptyList(),
        profile = t.log.mapNotNull { p -> p.alt?.let { p.km to it } }.thin(),
    )
}

private class Pen(private val cv: Canvas, private val font: Typeface, val d: Int, val l: Int, val a: Int, val line: Int) {
    private fun paint(color: Int, stroke: Float = 0f) = Paint(Paint.ANTI_ALIAS_FLAG).also {
        it.color = color
        if (stroke > 0) { it.style = Paint.Style.STROKE; it.strokeWidth = stroke; it.strokeCap = Paint.Cap.ROUND; it.strokeJoin = Paint.Join.ROUND }
    }

    /** Mengembalikan lebar teks; dikecilkan kalau melebihi [max]. */
    fun text(s: String, x: Float, y: Float, size: Float, color: Int = WHITE, weight: Int = 700,
             align: Paint.Align = Paint.Align.LEFT, max: Float = 10_000f): Float {
        if (s.isEmpty()) return 0f
        val p = paint(color)
        p.typeface = font; p.fontVariationSettings = "'wght' $weight"; p.textSize = size
        val w = p.measureText(s)
        if (w > max) p.textSize = size * max / w
        p.textAlign = align
        cv.drawText(s, x, y, p)
        return min(w, max)
    }
    fun mid(s: String, x: Float, y: Float, size: Float, color: Int = WHITE, weight: Int = 700, max: Float = 10_000f) =
        text(s, x, y, size, color, weight, Paint.Align.CENTER, max)
    fun end(s: String, x: Float, y: Float, size: Float, color: Int = WHITE, weight: Int = 700) =
        text(s, x, y, size, color, weight, Paint.Align.RIGHT)

    fun path(data: String, color: Int, stroke: Float = 0f) =
        cv.drawPath(PathParser().parsePathString(data).toPath().asAndroidPath(), paint(color, stroke))
    fun rect(x: Float, y: Float, w: Float, h: Float, color: Int, r: Float = h / 2) = cv.drawRoundRect(x, y, x + w, y + h, r, r, paint(color))
    fun circle(x: Float, y: Float, r: Float, color: Int, stroke: Float = 0f) = cv.drawCircle(x, y, r, paint(color, stroke))
    fun dashes(x1: Float, x2: Float, y: Float) =
        cv.drawLine(x1, y, x2, y, paint(d, 3f).also { it.pathEffect = DashPathEffect(floatArrayOf(2f, 10f), 0f) })

    fun mark(x: Float, y: Float, s: Float, color: Int) {
        cv.save(); cv.translate(x, y); cv.scale(s / 80, s / 80); cv.translate(-14f, -14f)
        path(MARK, color); path(MARK, color, 7f); circle(77f, 27f, 11f, color)
        cv.restore()
    }
    fun brand(x: Float, y: Float, color: Int = WHITE) {
        mark(x, y, 34f, if (color == WHITE) l else color)
        text("GlimGo", x + 40, y + 27, 28f, color)
    }
    fun cookie(x: Float, y: Float, r: Float, color: Int) {
        val p = android.graphics.Path()
        for (i in 0 until 180) {
            val t = i * Math.PI / 90
            val q = r + r * .08 * cos(9 * t)
            val px = (x + q * cos(t)).toFloat(); val py = (y + q * sin(t)).toFloat()
            if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
        }
        p.close(); cv.drawPath(p, paint(color))
    }

    /** Rute dipaskan ke kotak tanpa mengubah perbandingannya. */
    fun route(pts: List<GeoPoint>, left: Float, top: Float, right: Float, bottom: Float, width: Float, color: Int = a) {
        if (pts.size < 2) return
        val k = cos(Math.toRadians(pts.sumOf { it.latitude } / pts.size))
        val xs = pts.map { it.longitude * k }; val ys = pts.map { -it.latitude }
        val x0 = xs.min(); val y0 = ys.min()
        val dx = (xs.max() - x0).coerceAtLeast(1e-7); val dy = (ys.max() - y0).coerceAtLeast(1e-7)
        val s = min((right - left) / dx, (bottom - top) / dy)
        val ox = left + ((right - left) - dx * s) / 2; val oy = top + ((bottom - top) - dy * s) / 2
        fun x(i: Int) = (ox + (xs[i] - x0) * s).toFloat()
        fun y(i: Int) = (oy + (ys[i] - y0) * s).toFloat()
        val p = android.graphics.Path().apply { moveTo(x(0), y(0)); for (i in 1 until pts.size) lineTo(x(i), y(i)) }
        cv.drawPath(p, paint(color, width))
        circle(x(0), y(0), width * .7f, WHITE)
        circle(x(pts.lastIndex), y(pts.lastIndex), width * 1.5f, color)
        circle(x(pts.lastIndex), y(pts.lastIndex), width * 1.5f, WHITE, 3f)
    }

    fun profile(data: List<Pair<Double, Double>>, climb: String) {
        if (data.size < 2) return
        val lo = data.minOf { it.second }; val range = (data.maxOf { it.second } - lo).coerceAtLeast(20.0)
        val end = data.last().first.coerceAtLeast(.01)
        fun x(km: Double) = (km / end * 360).toFloat()
        fun y(alt: Double) = (540 - (alt - lo) / range * 140).toFloat()
        val top = android.graphics.Path().apply {
            moveTo(0f, y(data.first().second)); data.forEach { lineTo(x(it.first), y(it.second)) }
        }
        val area = android.graphics.Path(top).apply { lineTo(360f, 640f); lineTo(0f, 640f); close() }
        cv.drawPath(area, paint(d).also { it.alpha = 230 })
        cv.drawPath(top, paint(a, 7f))
        val peak = data.maxBy { it.second }
        circle(x(peak.first), y(peak.second), 13f, WHITE)
        mid(climb, x(peak.first).coerceIn(60f, 300f), y(peak.second) - 28, 34f)
    }
}

private fun Pen.draw(design: Design, i: Info) {
    val unit = if (i.km.isEmpty()) "" else "km"
    val kmText = if (i.km.isEmpty()) "" else "${i.km} km"
    val stats = listOf(i.time, i.rate).filter { it.isNotEmpty() }.joinToString(", ")
    when (design) {
        Design.Jejak -> {
            brand(24f, 28f)
            route(i.pts, 46f, 100f, 324f, 360f, 11f)
            val w = text(i.km, 24f, 500f, 100f, max = 270f)
            text(unit, 36f + w, 500f, 32f)
            val used = text(i.rate, 24f, 546f, 30f)
            text(i.time, if (used > 0) 48f + used else 24f, 546f, 30f)
            text(i.sport, 24f, 578f, 20f, l, 500)
        }
        Design.Patok -> {
            mid(i.sport, 180f, 45f, 28f, weight = 600)
            brand(112f, 56f)
            path("M74 600V250Q74 140 180 140T286 250V600Z", CREAM)
            path("M74 270V250Q74 140 180 140T286 250V270Z", d)
            mark(150f, 170f, 60f, l)
            mid(i.km, 180f, 370f, 100f, d, max = 190f)
            mid(if (i.km.isEmpty()) "" else "kilometer", 180f, 410f, 28f, d, 600)
            route(i.pts, 130f, 430f, 230f, 530f, 5f, line)
            mid(stats, 180f, 576f, 24f, d, 600, max = 196f)
        }
        Design.Tiket -> {
            path("M24 250H336V410A18 18 0 0 0 336 446V600H24V446A18 18 0 0 0 24 410Z", l)
            dashes(52f, 308f, 428f)
            brand(44f, 268f, d)
            end(i.sport, 316f, 295f, 20f, d, 600)
            if (i.start.isNotEmpty()) {
                text(i.start, 44f, 366f, 44f, d); end(i.end, 316f, 366f, 44f, d)
                text("berangkat", 44f, 392f, 16f, d, 500); end("sampai", 316f, 392f, 16f, d, 500)
                path("M168 350H198M188 340L198 350L188 360", d, 4f)
            }
            text(i.km, 44f, 520f, 64f, d, max = 170f)
            text(unit, 46f, 548f, 22f, d, 600)
            route(i.pts, 228f, 458f, 310f, 540f, 5f, line)
            text(if (i.rate.isEmpty()) "" else "${i.rate} rata-rata", 44f, 582f, 20f, d, 600)
        }
        Design.Raksasa -> {
            brand(112f, 28f)
            mid(i.km, 180f, 300f, 176f, max = 320f)
            mid(if (i.km.isEmpty()) "" else "kilometer, ${i.sport.lowercase()}", 180f, 340f, 24f, l, 600)
            route(i.pts, 56f, 366f, 304f, 544f, 10f)
            text(i.time, 28f, 605f, 32f)
            end(i.rate, 332f, 605f, 32f)
        }
        Design.Puncak -> {
            brand(24f, 28f)
            text(kmText, 24f, 140f, 72f, max = 312f)
            text(listOf(i.sport, i.time).filter { it.isNotEmpty() }.joinToString(", "), 24f, 180f, 24f, l, 600)
            profile(i.profile, i.climb)
            mid(if (i.climb.isEmpty()) "" else "tanjakan hari ini", 180f, 610f, 22f, l, 600)
        }
        Design.Pil -> {
            rect(0f, 0f, 250f, 72f, d)
            circle(36f, 36f, 28f, l)
            mark(16f, 16f, 40f, d)
            if (kmText.isEmpty()) text("GlimGo", 80f, 46f, 28f, l)
            else { text(kmText, 80f, 37f, 30f, max = 156f); text("GlimGo", 80f, 61f, 18f, l) }
        }
        Design.Cap -> {
            cookie(84f, 84f, 76f, l)
            mark(66f, 18f, 36f, d)
            mid(i.km, 84f, 94f, 44f, d, max = 120f)
            mid(if (i.km.isEmpty()) "" else "km ${i.sport.lowercase()}", 84f, 117f, 17f, d, 600, max = 116f)
            mid("GlimGo", 84f, 144f, 20f, d)
        }
        Design.Chip -> {
            var n = 0
            fun chip(s: String, w: Float, fill: Int, ink: Int) {
                if (s.isEmpty()) return
                val x = n * 14f; val y = n * 54f
                rect(x, y, w, 46f, fill); mid(s, x + w / 2, y + 32, 26f, ink, max = w - 20)
                n++
            }
            chip(kmText, 150f, l, d); chip(i.rate, 190f, d, WHITE); chip(i.time, 140f, a, d)
            brand(220f, 60f)
        }
        Design.Mini -> {
            path("M0 154V46Q0 0 65 0T130 46V154Z", CREAM)
            path("M0 58V46Q0 0 65 0T130 46V58Z", d)
            mark(21f, 18f, 24f, l)
            text("GlimGo", 51f, 38f, 22f, l)
            mid(i.km, 65f, 114f, 52f, d, max = 116f)
            mid(if (i.km.isEmpty()) "" else "km ${i.sport.lowercase()}", 65f, 140f, 16f, d, 600, max = 116f)
        }
        Design.PilRute -> {
            rect(0f, 0f, 372f, 60f, l)
            route(i.pts, 16f, 10f, 62f, 50f, 4f, line)
            text(kmText, 88f, 30f, 26f, d, max = 148f)
            text(i.time, 88f, 52f, 18f, d, 600)
            mark(244f, 16f, 28f, d)
            text("GlimGo", 276f, 38f, 24f, d)
        }
    }
}

/** Latar bitmap dibiarkan kosong, jadi PNG-nya transparan. */
private fun render(c: Context, design: Design, info: Info, scale: Int = design.scale): Bitmap {
    val bmp = Bitmap.createBitmap(design.w * scale, design.h * scale, Bitmap.Config.ARGB_8888)
    val cv = Canvas(bmp)
    cv.scale(scale.toFloat(), scale.toFloat())
    Pen(cv, c.resources.getFont(R.font.fredoka), c.getColor(R.color.share_dark), c.getColor(R.color.share_light),
        c.getColor(R.color.share_accent), c.getColor(R.color.share_route)).draw(design, info)
    return bmp
}

/** Android 10+: langsung ke galeri, tanpa izin penyimpanan. */
private fun saveToGallery(c: Context, bmp: Bitmap, name: String) = runCatching {
    val r = c.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, name)
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/GlimGo")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val uri = r.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
    try {
        r.openOutputStream(uri)!!.use { check(bmp.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        r.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
    } catch (e: Exception) {
        r.delete(uri, null, null); throw e
    }
}.isSuccess

private fun Modifier.checker() = drawBehind {
    drawRect(Color(0xFF2E2E31))
    val s = 18.dp.toPx()
    for (x in 0..(size.width / s).toInt()) for (y in 0..(size.height / s).toInt())
        if ((x + y) % 2 == 1) drawRect(Color(0xFF3A3A3E), Offset(x * s, y * s), Size(s, s))
}

@Composable fun ShareScreen(t: Trip, close: () -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var km by rememberSaveable { mutableStateOf(true) }
    var time by rememberSaveable { mutableStateOf(true) }
    var rate by rememberSaveable { mutableStateOf(true) }
    var route by rememberSaveable { mutableStateOf(true) }
    val data = remember(t, km, time, rate, route) { info(t, km, time, rate, route) }
    // Puncak butuh data ketinggian
    val designs = remember(t) { Design.entries.filter { d -> d != Design.Puncak || t.log.count { it.alt != null } >= 2 } }
    val pager = rememberPagerState { designs.size }
    val name = { "GlimGo-${designs[pager.currentPage].name.lowercase()}-${System.currentTimeMillis()}.png" }
    fun done(ok: Boolean) = Toast.makeText(c, if (ok) "PNG tersimpan" else "Gagal menyimpan PNG", Toast.LENGTH_SHORT).show()
    // Android 8 dan 9: pilih lokasi simpan lewat pemilih file
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        if (uri != null) done(runCatching {
            c.contentResolver.openOutputStream(uri)!!.use { check(render(c, designs[pager.currentPage], data).compress(Bitmap.CompressFormat.PNG, 100, it)) }
        }.isSuccess)
    }
    BackHandler(onBack = close)

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).statusBarsPadding().navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = close) { Icon(Icons.Rounded.Close, "Tutup") }
            Text("Bagikan aktivitas", Modifier.weight(1f), style = MaterialTheme.typography.titleLargeEmphasized, textAlign = TextAlign.Center)
            Spacer(Modifier.size(48.dp))
        }
        HorizontalPager(pager, Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 40.dp), pageSpacing = 16.dp) { page ->
            val design = designs[page]
            val image by produceState(null as androidx.compose.ui.graphics.ImageBitmap?, design, data) { value = withContext(Dispatchers.Default) { render(c, design, data, if (design.scale > 3) 3 else 2).asImageBitmap() } }
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(28.dp)).checker()) {
                image?.let { Image(it, design.label, Modifier.fillMaxSize().padding(20.dp), contentScale = ContentScale.Fit) }
                Text(design.label, Modifier.align(Alignment.TopStart).padding(16.dp), color = Color.White, style = MaterialTheme.typography.labelMedium)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(designs.size) { n ->
                Box(Modifier.size(if (n == pager.currentPage) 20.dp else 7.dp, 7.dp).clip(CircleShape)
                    .background(if (n == pager.currentPage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant))
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(km, { km = !km }, { Text("Jarak") })
            FilterChip(time, { time = !time }, { Text("Waktu") })
            FilterChip(rate, { rate = !rate }, { Text(if (sport(t.type).foot) "Pace" else "Kecepatan") })
            FilterChip(route, { route = !route }, { Text("Rute") })
        }
        Button(
            onClick = {
                if (Build.VERSION.SDK_INT >= 29) {
                    val design = designs[pager.currentPage]; val snapshot = data; val file = name()
                    scope.launch { done(withContext(Dispatchers.IO) { saveToGallery(c, render(c, design, snapshot), file) }) }
                } else create.launch(name())
            },
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 16.dp).heightIn(56.dp),
        ) {
            Icon(Icons.Rounded.Download, null)
            Spacer(Modifier.size(8.dp))
            Text("Simpan PNG")
        }
    }
}
