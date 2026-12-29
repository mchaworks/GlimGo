package glim.toursport.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import org.maplibre.android.MapLibre
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.Style
import org.maplibre.android.snapshotter.MapSnapshotter
import org.osmdroid.util.GeoPoint

private val shots = LruCache<String, Bitmap>(12)

/** Foto peta asli dengan garis rute. Selama belum jadi (atau offline) tampil garis saja. */
@Composable fun RouteMap(pts: List<GeoPoint>, modifier: Modifier, wide: Dp = 220.dp,
    land: Color = MaterialTheme.colorScheme.surfaceContainerHighest, ink: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    val c = LocalContext.current
    val s = MaterialTheme.colorScheme
    val landArgb = land.toArgb(); val inkArgb = ink.toArgb(); val line = s.primary.toArgb()
    val density = LocalDensity.current.density
    var size by remember { mutableStateOf(IntSize.Zero) }
    // ukuran dikunci pada ukuran terbesar, karena kartu carousel berubah lebar saat digeser
    val width = with(LocalDensity.current) { wide.roundToPx() }
    val key = "${pts.firstOrNull()}${pts.lastOrNull()}${pts.size}$landArgb$inkArgb$line$width"
    var shot by remember(key) { mutableStateOf(shots.get(key)) }
    DisposableEffect(key, size.height) {
        var job: MapSnapshotter? = null
        val lats = pts.map { it.latitude }; val lons = pts.map { it.longitude }
        if (shot == null && size.height > 0 && pts.size > 1) runCatching {
            MapLibre.getInstance(c)
            val padLat = maxOf((lats.max() - lats.min()) * .25, .001); val padLon = maxOf((lons.max() - lons.min()) * .25, .001)
            val area = LatLngBounds.from(lats.max() + padLat, lons.max() + padLon, lats.min() - padLat, lons.min() - padLon)
            job = MapSnapshotter(c, MapSnapshotter.Options(width, size.height)
                .withStyleBuilder(Style.Builder().fromUri("https://tiles.openfreemap.org/styles/positron"))
                .withRegion(area).withLogo(false)
                // pratinjau kecil tanpa teks kredit; kredit tetap ada di peta penuh
                .withAttribution(false))
            job?.start({ snap ->
                val out = themed(snap.bitmap, landArgb, inkArgb)
                // koordinat piksel dari snapshot mengikuti ukuran bitmapnya
                val path = android.graphics.Path()
                pts.forEachIndexed { i, p ->
                    val at = snap.pixelForLatLng(LatLng(p.latitude, p.longitude))
                    if (i == 0) path.moveTo(at.x, at.y) else path.lineTo(at.x, at.y)
                }
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
                Canvas(out).apply {
                    paint.color = landArgb; paint.strokeWidth = 7 * density; drawPath(path, paint)
                    paint.color = line; paint.strokeWidth = 4 * density; drawPath(path, paint)
                }
                shots.put(key, out); shot = out
            }, {})
        }
        onDispose { job?.cancel() }
    }
    Box(modifier.onSizeChanged { if (size.height == 0) size = it }) {
        val image = shot
        if (image != null) Image(image.asImageBitmap(), "Peta rute", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Trace(pts, Modifier.fillMaxSize().padding(16.dp))
    }
}

/** Warnai ulang peta terang mengikuti tema: daratan jadi warna kartu, air dan detail condong ke warna teks. */
private fun themed(source: Bitmap, land: Int, ink: Int): Bitmap {
    val k = 2.5f
    val m = FloatArray(20)
    listOf(16, 8, 0).forEachIndexed { row, shift ->
        val a = (land shr shift and 255).toFloat(); val d = (ink shr shift and 255) - a
        m[row * 5] = -k * d / 255 * .213f; m[row * 5 + 1] = -k * d / 255 * .715f; m[row * 5 + 2] = -k * d / 255 * .072f
        m[row * 5 + 4] = a + .95f * k * d
    }
    m[18] = 1f
    val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
    Canvas(out).drawBitmap(source, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix(m)) })
    return out
}
