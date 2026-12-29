package id.touring.app

import android.graphics.Bitmap
import android.graphics.Canvas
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
private class Pose { var at: GeoPoint? = null; var angle = 0f }

/** Peta navigasi: kamera miring mengikuti arah jalan, warnanya ikut tema app. */
@Composable fun GlimMap(backdrop: Backdrop, line: List<GeoPoint>, route: List<GeoPoint>, here: GeoPoint?, type: Int, speed: Int,
    top: Int, bottom: Int, modifier: Modifier, hold: (GeoPoint) -> Unit) {
    val c = LocalContext.current
    val s = MaterialTheme.colorScheme
    val colors = remember(s) { MapColors(s.surfaceContainer.toArgb(), s.secondaryContainer.toArgb(), s.tertiaryContainer.toArgb(),
        s.surfaceContainerHighest.toArgb(), s.surfaceContainerLowest.toArgb(), s.outlineVariant.toArgb(),
        s.onSurface.toArgb(), s.primary.toArgb(), s.primaryContainer.toArgb(), s.tertiary.toArgb()) }
    val size = with(LocalDensity.current) { 72.dp.roundToPx() }
    val onHold by rememberUpdatedState(hold)
    var scene by remember { mutableStateOf<Scene?>(null) }
    var follow by remember { mutableStateOf(true) }
    val pose = remember { Pose() }
    val view = remember {
        MapLibre.getInstance(c)
        // textureMode supaya blur kaca bisa membaca isi peta
        MapView(c, MapLibreMapOptions.createFromAttributes(c).textureMode(true))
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
            view.setMaximumFps(120)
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
                style.addImage("me", rider(type, size, colors))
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
    LaunchedEffect(scene, here, follow, top, bottom) {
        val now = scene ?: return@LaunchedEffect
        val target = here ?: return@LaunchedEffect
        val start = pose.at ?: target
        val angle = pose.angle
        val heading = if (start.distanceToAsDouble(target) > 3) start.bearingTo(target).toFloat() else angle
        val turn = ((heading - angle) % 360 + 540) % 360 - 180
        val zoom = if (sport(type).foot) 18.0 else 18.0 - (speed / 40.0).coerceIn(0.0, 2.2)
        val old = now.map.cameraPosition.zoom
        val from = if (old < 14) zoom else old
        val lead = ((view.height - top - bottom) * 0.35).coerceAtLeast(0.0)
        now.map.uiSettings.setAttributionMargins(16, 0, 0, bottom + 8)
        Animatable(0f).animateTo(1f, tween(950, easing = LinearEasing)) {
            val p = GeoPoint(start.latitude + (target.latitude - start.latitude) * value,
                start.longitude + (target.longitude - start.longitude) * value)
            pose.at = p; pose.angle = angle + turn * value
            now.me.setGeoJson(Point.fromLngLat(p.longitude, p.latitude))
            now.icon.setProperties(PropertyFactory.iconRotate(pose.angle))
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

/** Karakter dilihat dari atas, menghadap ke utara: motor, sepeda, atau pelari. */
private fun rider(type: Int, size: Int, c: MapColors): Bitmap {
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap).apply { scale(size / 100f, size / 100f) }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    fun box(l: Float, t: Float, r: Float, b: Float, color: Int) { paint.color = color; canvas.drawRoundRect(l, t, r, b, 9f, 9f, paint) }
    fun dot(y: Float, radius: Float, color: Int) { paint.color = color; canvas.drawCircle(50f, y, radius, paint) }
    dot(50f, 48f, c.soft)
    if (!sport(type).foot) {
        val wide = if (sport(type) == Sport.Sepeda) 4f else 8f
        box(50 - wide, 8f, 50 + wide, 32f, c.text)
        box(50 - wide, 68f, 50 + wide, 92f, c.text)
        box(50 - wide - 5, 30f, 50 + wide + 5, 74f, c.accent)
        box(24f, 30f, 76f, 37f, c.text)
    }
    box(31f, 46f, 69f, 66f, c.accent)
    dot(50f, 17f, c.road)
    dot(50f, 14f, c.helmet)
    return bitmap
}
