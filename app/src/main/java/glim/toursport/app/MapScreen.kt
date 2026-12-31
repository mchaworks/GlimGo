package glim.toursport.app

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color as Tint
import android.annotation.SuppressLint
import android.graphics.*
import android.location.*
import android.os.Bundle
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.*
import org.osmdroid.views.*
import org.osmdroid.views.overlay.*
import org.osmdroid.views.overlay.gestures.RotationGestureOverlay
import kotlin.math.hypot

/** Garis rute dengan tepian supaya tetap kebaca di atas jalan apa pun. Titik GPS tidak diubah. */
private class Trail(d: Float) {
    val edge = Polyline(); val core = Polyline()
    init {
        listOf(edge to 9f, core to 5f).forEach { (l, w) ->
            l.outlinePaint.apply { strokeWidth = w * d; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; isAntiAlias = true }
            l.infoWindow = null
        }
    }
    fun points(p: List<GeoPoint>) { edge.setPoints(p); core.setPoints(p) }
    fun colors(main: Int, around: Int) { core.outlinePaint.color = main; edge.outlinePaint.color = around }
}

private class Me(private val d: Float) : Overlay() {
    var at: GeoPoint? = null
    var fix: Location? = null
    var color = 0
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun draw(canvas: Canvas, map: MapView, shadow: Boolean) {
        val p = at ?: return
        if (shadow) return
        val s = map.projection.toPixels(p, Point())
        val x = s.x.toFloat(); val y = s.y.toFloat()
        // akurasi & arah cuma dipakai kalau fix-nya cocok dengan posisi yang ditampilkan
        val f = fix?.takeIf { GeoPoint(it.latitude, it.longitude).distanceToAsDouble(p) < 40 }
        if (f != null && f.hasAccuracy() && f.accuracy < 200) {
            val e = map.projection.toPixels(p.destinationPoint(f.accuracy.toDouble(), 0.0), Point())
            paint.color = color; paint.alpha = 32
            canvas.drawCircle(x, y, hypot(e.x - x, e.y - y), paint)
        }
        if (f != null && f.hasBearing() && f.speed > 1f) {
            canvas.save(); canvas.rotate(f.bearing, x, y)
            paint.color = color
            canvas.drawPath(Path().apply { moveTo(x, y - 22 * d); lineTo(x + 8 * d, y - 9 * d); lineTo(x - 8 * d, y - 9 * d); close() }, paint)
            canvas.restore()
        }
        paint.color = Color.WHITE; paint.setShadowLayer(4 * d, 0f, d, 0x55000000)
        canvas.drawCircle(x, y, 11 * d, paint); paint.clearShadowLayer()
        paint.color = color; canvas.drawCircle(x, y, 8 * d, paint)
        paint.color = 0xFFFFD95A.toInt(); canvas.drawCircle(x, y, 3 * d, paint)
    }
}

@SuppressLint("MissingPermission", "ClickableViewAccessibility")
@Composable fun Map(line: List<GeoPoint>, modifier: Modifier, route: List<GeoPoint> = emptyList(), here: GeoPoint? = null,
                    fit: List<GeoPoint> = emptyList(), controls: Boolean = false, top: Int = 0, bottom: Int = 0,
                    hold: (GeoPoint) -> Unit = {}, backdrop: Backdrop = rememberBackdrop()) {
    val c = LocalContext.current
    val d = LocalDensity.current.density
    val uri = LocalUriHandler.current
    val dark = isSystemInDarkTheme()
    val scheme = MaterialTheme.colorScheme
    val onHold by rememberUpdatedState(hold)
    var follow by remember { mutableStateOf(true) }
    var centered by remember { mutableStateOf(false) }
    var angle by remember { mutableFloatStateOf(0f) }
    var fix by remember { mutableStateOf<Location?>(null) }
    val planned = remember { Trail(d) }
    val track = remember { Trail(d) }
    val me = remember { Me(d) }
    val map = remember {
        MapView(c).apply {
            setTileSource(TileSourceFactory.MAPNIK); setMultiTouchControls(true)
            isTilesScaledToDpi = true; setMinZoomLevel(4.0); setMaxZoomLevel(19.0); controller.setZoom(16.0)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            overlays.add(MapEventsOverlay(object : MapEventsReceiver {
                override fun singleTapConfirmedHelper(p: GeoPoint) = false
                override fun longPressHelper(p: GeoPoint): Boolean { onHold(p); return true }
            }))
            if (controls) overlays.add(RotationGestureOverlay(this).also { it.isEnabled = true })
            listOf(planned.edge, planned.core, track.edge, track.core, me).forEach { overlays.add(it) }
        }
    }
    DisposableEffect(map) {
        var x = 0f; var y = 0f
        val slop = ViewConfiguration.get(c).scaledTouchSlop
        map.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { x = e.x; y = e.y }
                MotionEvent.ACTION_MOVE -> if (e.pointerCount == 1 && hypot(e.x - x, e.y - y) > slop) follow = false
                MotionEvent.ACTION_UP -> angle = map.mapOrientation
            }
            false
        }
        map.onResume()
        onDispose { map.onPause(); map.onDetach() }
    }
    // pasif: ikut membaca fix dari perekam tanpa mengubah logika GPS
    val gps = c.hasGps()
    DisposableEffect(gps) {
        val lm = c.getSystemService(LocationManager::class.java)
        val listener = object : LocationListener {
            override fun onLocationChanged(l: Location) { fix = l }
            override fun onProviderEnabled(p: String) {}
            override fun onProviderDisabled(p: String) {}
            @Deprecated("") override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
        }
        if (gps) lm.requestLocationUpdates(LocationManager.PASSIVE_PROVIDER, 1000L, 0f, listener)
        onDispose { lm.removeUpdates(listener) }
    }
    fun frame(pts: List<GeoPoint>) {
        fun go() {
            val most = minOf(map.width, map.height) / 2 - (24 * d).toInt()
            val pad = ((top + bottom) / 2 + (24 * d).toInt()).coerceAtMost(most).coerceAtLeast((16 * d).toInt())
            map.zoomToBoundingBox(BoundingBox.fromGeoPoints(pts), map.width > 0 && centered, pad)
            centered = true
        }
        if (map.width > 0) go() else map.addOnFirstLayoutListener { _, _, _, _, _ -> go() }
    }
    LaunchedEffect(dark, scheme) {
        val matrix = ColorMatrix().apply { setSaturation(if (dark) .25f else .6f) }
        matrix.postConcat(ColorMatrix(if (dark) floatArrayOf(-.8f,0f,0f,0f,230f, 0f,-.8f,0f,0f,234f, 0f,0f,-.8f,0f,244f, 0f,0f,0f,1f,0f)
            else floatArrayOf(.94f,0f,0f,0f,14f, 0f,.94f,0f,0f,14f, 0f,0f,.94f,0f,13f, 0f,0f,0f,1f,0f)))
        map.overlayManager.tilesOverlay.apply {
            setColorFilter(ColorMatrixColorFilter(matrix))
            loadingBackgroundColor = scheme.surfaceContainer.toArgb(); loadingLineColor = scheme.surfaceContainer.toArgb()
        }
        val around = if (dark) 0xFF15131C.toInt() else Color.WHITE
        planned.colors(if (dark) 0xCC7FB4FF.toInt() else 0xCC2F6FD6.toInt(), around)
        track.colors(scheme.primary.toArgb(), around)
        me.color = scheme.primary.toArgb()
        map.invalidate()
    }
    // titik awal & akhir rute
    DisposableEffect(fit, scheme) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val ends = object : org.osmdroid.views.overlay.Overlay() {
            override fun draw(canvas: android.graphics.Canvas, projection: org.osmdroid.views.Projection) {
                if (fit.size < 2) return
                listOf(fit.first() to scheme.tertiaryContainer, fit.last() to scheme.primary).forEach { (p, color) ->
                    val at = projection.toPixels(p, null)
                    paint.color = scheme.surface.toArgb(); canvas.drawCircle(at.x.toFloat(), at.y.toFloat(), 10 * d, paint)
                    paint.color = color.toArgb(); canvas.drawCircle(at.x.toFloat(), at.y.toFloat(), 7 * d, paint)
                }
            }
        }
        map.overlays.add(ends); map.invalidate()
        onDispose { map.overlays?.remove(ends) }
    }
    LaunchedEffect(line) { track.points(line); map.invalidate() }
    LaunchedEffect(route) { planned.points(route); map.invalidate() }
    LaunchedEffect(here, fix) { me.at = here; me.fix = fix; map.invalidate() }
    LaunchedEffect(fit, top > 0, bottom > 0) { if (fit.size > 1) { follow = false; frame(fit) } else follow = true }
    LaunchedEffect(here, follow) {
        val p = here ?: return@LaunchedEffect
        if (follow && fit.size < 2) { if (centered) map.controller.animateTo(p) else map.controller.setCenter(p); centered = true }
    }

    BoxWithConstraints(modifier.clipToBounds()) {
        val head = (top / d).dp; val foot = (bottom / d).dp
        val height = maxHeight
        AndroidView(factory = { map }, modifier = Modifier.fillMaxSize().source(backdrop), update = { it.setMapCenterOffset(0, (top - bottom) / 2) })
        if (controls) Column(Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = foot + 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val roomy = height - head - foot > (if (route.size > 1 || line.size > 1) 280 else 230).dp
            if (angle != 0f) Control(backdrop, Icons.Rounded.Navigation, "Hadap utara", turn = angle) { map.mapOrientation = 0f; angle = 0f }
            if (route.size > 1 || line.size > 1) Control(backdrop, Icons.Rounded.ZoomOutMap, "Lihat seluruh rute") { follow = false; frame(route + line) }
            if (roomy) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Control(backdrop, Icons.Rounded.Add, "Perbesar", shape = RoundedCornerShape(24.dp, 24.dp, 6.dp, 6.dp)) { map.controller.zoomIn() }
                    Control(backdrop, Icons.Rounded.Remove, "Perkecil", shape = RoundedCornerShape(6.dp, 6.dp, 24.dp, 24.dp)) { map.controller.zoomOut() }
                }
            }
            Control(backdrop, Icons.Rounded.MyLocation, "Posisiku", active = follow) { follow = true; here?.let { map.controller.animateTo(it) } }
        }
        Text("© OpenStreetMap contributors", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant,
            modifier = Modifier.align(if (controls) Alignment.BottomStart else Alignment.BottomEnd).padding(horizontal = 12.dp).padding(bottom = foot + 6.dp).glass(backdrop, CircleShape)
                .clickable { runCatching { uri.openUri("https://www.openstreetmap.org/copyright") } }
                .padding(horizontal = 8.dp, vertical = 3.dp))
    }
}

@Composable private fun Control(back: Backdrop, icon: ImageVector, label: String, turn: Float = 0f, active: Boolean = false, shape: androidx.compose.ui.graphics.Shape = CircleShape, onClick: () -> Unit) =
    Surface(onClick = onClick, modifier = Modifier.size(48.dp).glass(back, shape), shape = shape,
        color = if (active) MaterialTheme.colorScheme.primaryContainer else Tint.Transparent,
        contentColor = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, label, Modifier.size(22.dp).rotate(turn)) }
    }
