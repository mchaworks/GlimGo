package glim.toursport.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.*
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import org.osmdroid.util.GeoPoint

private class MapColors(val land: Int, val water: Int, val green: Int, val block: Int, val road: Int, val edge: Int,
    val text: Int, val accent: Int, val soft: Int, val helmet: Int)

private class Scene(val map: MapLibreMap, val me: GeoJsonSource, val route: GeoJsonSource, val trail: GeoJsonSource, val icon: SymbolLayer)
private class Pose { var moved = false; var at: GeoPoint? = null; var angle = 0f }

/** Peta navigasi: kamera miring mengikuti arah jalan, garis rutenya ikut tema app. */
@Composable fun GlimMap(backdrop: Backdrop, line: List<GeoPoint>, route: List<GeoPoint>, here: GeoPoint?, type: Int, speed: Int,
    top: Int, bottom: Int, modifier: Modifier, hold: (GeoPoint) -> Unit) {
    val c = LocalContext.current
    val s = MaterialTheme.colorScheme
    // semua warna peta diturunkan dari tema app
    val colors = remember(s) {
        fun mix(a: Color, b: Color, t: Float) = lerp(a, b, t).toArgb()
        // urutan: darat, air, hijau, bangunan, jalan, tepi, teks, aksen, lembut, jejak
        MapColors(s.surfaceContainer.toArgb(), mix(s.surfaceContainer, s.secondary, .28f), mix(s.surfaceContainer, s.tertiary, .12f),
            s.surfaceContainerHighest.toArgb(), mix(s.surfaceContainer, s.onSurface, .30f), s.outlineVariant.toArgb(), s.onSurfaceVariant.toArgb(),
            s.primary.toArgb(), s.primaryContainer.toArgb(), s.tertiary.toArgb())
    }
    val onAccent = s.onPrimary.toArgb()
    val density = LocalDensity.current.density
    val size = with(LocalDensity.current) { 72.dp.roundToPx() }
    val onHold by rememberUpdatedState(hold)
    var scene by remember { mutableStateOf<Scene?>(null) }
    var follow by remember { mutableStateOf(true) }
    val pose = remember { Pose() }
    val view = remember {
        MapLibre.getInstance(c)
        MapView(c, MapLibreMapOptions.createFromAttributes(c))
    }

    DisposableEffect(view) {
        val life = (c as ComponentActivity).lifecycle
        val watch = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_CREATE -> view.onCreate(null)
                Lifecycle.Event.ON_START -> view.onStart()
                Lifecycle.Event.ON_RESUME -> view.onResume()
                Lifecycle.Event.ON_PAUSE -> view.onPause()
                Lifecycle.Event.ON_STOP -> view.onStop()
                else -> {}
            }
        }
        life.addObserver(watch)
        view.getMapAsync { map ->
            view.setMaximumFps(30)
            map.uiSettings.isLogoEnabled = false
            map.addOnCameraMoveStartedListener { if (it == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) follow = false }
            map.addOnMapLongClickListener { onHold(GeoPoint(it.latitude, it.longitude)); true }
        }
        onDispose {
            life.removeObserver(watch)
            if (life.currentState.isAtLeast(Lifecycle.State.RESUMED)) view.onPause()
            if (life.currentState.isAtLeast(Lifecycle.State.STARTED)) view.onStop()
            view.onDestroy()
        }
    }

    LaunchedEffect(colors, type) {
        scene = null
        view.getMapAsync { map ->
            map.setStyle(Style.Builder().fromUri("https://tiles.openfreemap.org/styles/positron")) { style ->
                tint(style, colors)
                val me = GeoJsonSource("me"); val way = GeoJsonSource("route"); val trail = GeoJsonSource("trail")
                listOf(me, way, trail).forEach { style.addSource(it) }
                fun stroke(id: String, source: String, color: Int, width: Float) = style.addLayer(LineLayer(id, source).withProperties(
                    PropertyFactory.lineColor(color), PropertyFactory.lineWidth(width),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND), PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)))
                stroke("route-edge", "route", colors.soft, 16f)
                stroke("route-line", "route", colors.accent, 10f)
                stroke("trail-line", "trail", colors.helmet, 5f)
                style.addImage("me", arrow(size, colors.accent, onAccent))
                map.uiSettings.setCompassImage(BitmapDrawable(c.resources, compass((48 * density).toInt(), colors.block, colors.accent, colors.text)))
                map.uiSettings.setAttributionTintColor(colors.accent)
                val icon = SymbolLayer("me-icon", "me").withProperties(PropertyFactory.iconImage("me"),
                    PropertyFactory.iconAllowOverlap(true), PropertyFactory.iconIgnorePlacement(true),
                    PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
                    PropertyFactory.iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_MAP))
                style.addLayer(icon)
                scene = Scene(map, me, way, trail, icon)
            }
        }
    }

    // data garis hanya dikirim saat berubah, bukan tiap frame
    LaunchedEffect(scene, route) { scene?.route?.draw(route) }
    LaunchedEffect(scene, line) { scene?.trail?.draw(line) }

    // gerak halus di antara dua titik GPS
    LaunchedEffect(scene, here, route, follow, top, bottom) {
        val now = scene ?: return@LaunchedEffect
        val target = here ?: return@LaunchedEffect
        val start = pose.at ?: target
        val angle = pose.angle
        if (start.distanceToAsDouble(target) > 3) pose.moved = true
        val heading = if (start.distanceToAsDouble(target) > 3) start.bearingTo(target).toFloat()
            else if (!pose.moved) routeHeading(route, target) ?: angle else angle
        val turn = ((heading - angle) % 360 + 540) % 360 - 180
        val zoom = if (sport(type).foot) 18.0 else 18.0 - (speed / 40.0).coerceIn(0.0, 2.2)
        val old = now.map.cameraPosition.zoom
        val from = if (old < 14) zoom else old
        val lead = ((view.height - top - bottom) * 0.35).coerceAtLeast(0.0)
        // kompas di bawah kolom cari, tidak menabrak status bar
        now.map.uiSettings.setCompassMargins(0, top + (8 * density).toInt(), (16 * density).toInt(), 0)
        now.map.uiSettings.setAttributionMargins(16, 0, 0, bottom + 8)
        Animatable(0f).animateTo(1f, tween(950, easing = LinearEasing)) {
            val p = GeoPoint(start.latitude + (target.latitude - start.latitude) * value,
                start.longitude + (target.longitude - start.longitude) * value)
            pose.at = p; pose.angle = angle + turn * value
            now.me.setGeoJson(Point.fromLngLat(p.longitude, p.latitude))
            if (turn != 0f) now.icon.setProperties(PropertyFactory.iconRotate(pose.angle))
            if (follow) now.map.moveCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder()
                .target(LatLng(p.latitude, p.longitude)).zoom(from + (zoom - from) * value).tilt(55.0)
                .bearing(pose.angle.toDouble()).padding(0.0, top + lead, 0.0, bottom.toDouble()).build()))
        }
    }

    Box(modifier) {
        AndroidView({ view }, Modifier.fillMaxSize().source(backdrop))
        if (!follow) FilledTonalIconButton(onClick = { follow = true },
            modifier = Modifier.align(Alignment.CenterEnd).padding(12.dp).size(56.dp)) { Icon(Icons.Rounded.MyLocation, "Ikuti posisi") }
    }
}

private fun GeoJsonSource.draw(points: List<GeoPoint>) {
    if (points.size < 2) setGeoJson(FeatureCollection.fromFeatures(arrayOf()))
    else setGeoJson(LineString.fromLngLats(points.map { Point.fromLngLat(it.longitude, it.latitude) }))
}

private fun tint(style: Style, c: MapColors) = style.layers.forEach { layer ->
    when (layer) {
        is BackgroundLayer -> layer.setProperties(PropertyFactory.backgroundColor(c.land))
        is FillLayer -> layer.setProperties(PropertyFactory.fillColor(when (layer.sourceLayer) {
            "water" -> c.water
            "park", "landcover" -> c.green
            "building" -> c.block
            else -> c.land
        }))
        is LineLayer -> layer.setProperties(PropertyFactory.lineColor(when {
            layer.sourceLayer == "waterway" -> c.water
            layer.id.contains("casing") || layer.sourceLayer == "boundary" -> c.edge
            else -> c.road
        }))
        is SymbolLayer -> layer.setProperties(PropertyFactory.textColor(c.text), PropertyFactory.textHaloColor(c.land))
    }
}

/** Arah ke titik rute sekitar 30 m di depan posisi terdekat. */
private fun routeHeading(route: List<GeoPoint>, at: GeoPoint): Float? {
    if (route.size < 2) return null
    val near = route.indices.minBy { route[it].distanceToAsDouble(at) }
    val next = route.drop(near + 1).firstOrNull { at.distanceToAsDouble(it) > 30 } ?: route.last()
    return at.bearingTo(next).toFloat()
}

/** Panah navigasi menghadap ke utara; diputar mengikuti arah jalan. */
private fun arrow(size: Int, fill: Int, mark: Int): Bitmap {
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap).apply { scale(size / 100f, size / 100f) }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = mark; canvas.drawCircle(50f, 50f, 46f, paint)
    paint.color = fill; canvas.drawCircle(50f, 50f, 39f, paint)
    paint.color = mark
    canvas.drawPath(android.graphics.Path().apply { moveTo(50f, 18f); lineTo(73f, 72f); lineTo(50f, 60f); lineTo(27f, 72f); close() }, paint)
    return bitmap
}

/** Kompas bulat sewarna tema: jarum utara pakai warna utama. */
private fun compass(size: Int, back: Int, north: Int, south: Int): Bitmap {
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap).apply { scale(size / 100f, size / 100f) }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = back; canvas.drawCircle(50f, 50f, 50f, paint)
    fun needle(tip: Float, color: Int) {
        paint.color = color
        canvas.drawPath(android.graphics.Path().apply { moveTo(50f, tip); lineTo(63f, 50f); lineTo(37f, 50f); close() }, paint)
    }
    needle(14f, north); needle(86f, south)
    return bitmap
}
