package glim.toursport.app

import androidx.compose.material3.LoadingIndicator
import android.content.Intent
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** Pil kecil di atas peta: GPS mati, mencari, hilang, lemah, atau siap. */
@Composable fun GpsPill(modifier: Modifier = Modifier) {
    val c = LocalContext.current
    val manager = remember { c.getSystemService(LocationManager::class.java) }
    val allowed = c.hasGps()
    var fixAt by remember { mutableLongStateOf(0L) }
    var accuracy by remember { mutableFloatStateOf(0f) }
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var on by remember { mutableStateOf(true) }
    DisposableEffect(allowed) {
        val listener = object : LocationListener {
            override fun onLocationChanged(l: Location) { fixAt = SystemClock.elapsedRealtime(); accuracy = if (l.hasAccuracy()) l.accuracy else 999f }
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
            @Deprecated("Android lama") override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        }
        if (allowed) try { manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener) } catch (e: Exception) {}
        onDispose { manager.removeUpdates(listener) }
    }
    LaunchedEffect(Unit) {
        while (true) {
            now = SystemClock.elapsedRealtime()
            on = runCatching { manager.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)
            kotlinx.coroutines.delay(1000)
        }
    }
    val s = MaterialTheme.colorScheme
    val searching = allowed && on && fixAt == 0L
    val lost = fixAt != 0L && now - fixAt > 6000
    val (text, dot) = when {
        !allowed -> "Izin lokasi belum ada" to s.error
        !on -> "GPS mati · ketuk untuk nyalakan" to s.error
        searching -> "Mencari GPS…" to s.tertiary
        lost -> "Sinyal GPS hilang" to s.error
        accuracy > 30f -> "Sinyal lemah · ±${accuracy.toInt()} m" to s.tertiary
        else -> "GPS siap · ±${accuracy.toInt()} m" to s.primary
    }
    val pulse by rememberInfiniteTransition(label = "gps").animateFloat(1f, .25f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "dot")
    Surface(onClick = { if (!allowed || !on) c.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) },
        modifier = modifier, shape = CircleShape, color = s.surfaceContainerHigh) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (searching) LoadingIndicator(Modifier.size(24.dp), color = dot)
            else Box(Modifier.size(10.dp).graphicsLayer { alpha = if (searching || lost) pulse else 1f }.background(dot, CircleShape))
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
    }
}
