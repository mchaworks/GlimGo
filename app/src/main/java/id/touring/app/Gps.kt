package id.touring.app

import android.annotation.SuppressLint
import android.app.*
import android.content.*
import android.location.*
import android.os.*
import androidx.compose.runtime.*
import org.json.*
import org.osmdroid.util.GeoPoint
import java.io.File
import java.io.FileOutputStream
import java.net.*

object Ride {
    var state by mutableIntStateOf(0) // 0 siap, 1 jalan, 2 jeda
    var km by mutableDoubleStateOf(0.0)
    var speed by mutableIntStateOf(0)
    var top = 0
    var here by mutableStateOf<GeoPoint?>(null)
    val pts = mutableStateListOf<GeoPoint>()
    private var acc = 0L
    private var since = 0L
    private var fixAt = 0L
    private var savedAt = 0L
    private val filter = GpsFilter()
    private var journal: Journal? = null
    private fun now() = SystemClock.elapsedRealtime()
    private fun millis() = acc + if (state == 1) now() - since else 0L
    fun seconds() = millis() / 1000

    /** Pulihkan trip yang terputus karena proses mati; muncul dalam keadaan jeda. */
    fun init(c: Context) {
        if (journal != null) return
        val j = Journal(File(c.filesDir, "ride.log")); journal = j
        val s = runCatching { j.read() }.getOrNull() ?: return
        km = s.km; top = s.top; acc = s.ms
        pts.addAll(s.pts.map { GeoPoint(it.first, it.second) })
        state = 2
    }
    private fun checkpoint(p: GeoPoint? = null) {
        savedAt = now()
        journal?.append(km, top, millis(), p?.let { it.latitude to it.longitude })
    }
    fun start() { if (state == 0) reset(); since = now(); filter.reset(); state = 1; checkpoint() }
    fun pause() { if (state != 1) return; acc = millis(); speed = 0; state = 2; checkpoint() }
    fun reset() { state = 0; km = 0.0; speed = 0; top = 0; acc = 0; pts.clear(); journal?.clear() }
    /** Sinyal hilang: jangan biarkan angka kecepatan lama nyangkut. */
    fun stale() { if (state == 1 && now() - fixAt > 4000) speed = 0 }
    fun on(l: Location) {
        val p = GeoPoint(l.latitude, l.longitude); here = p
        if (state != 1) return
        val o = filter.add(l.latitude, l.longitude, if (l.hasAccuracy()) l.accuracy else Float.MAX_VALUE,
            if (l.hasSpeed()) l.speed else null, l.elapsedRealtimeNanos / 1_000_000) ?: return
        fixAt = now(); speed = o.kmh; top = maxOf(top, speed); km += o.addKm
        if (o.newPoint) { pts.add(p); checkpoint(p) }
        else if (now() - savedAt > 5000) checkpoint()
    }
}

class GpsService : Service() {
    private val listener = object : LocationListener {
        override fun onLocationChanged(l: Location) = Ride.on(l)
        override fun onProviderEnabled(p: String) {}
        override fun onProviderDisabled(p: String) {}
        @Deprecated("") override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
    }
    override fun onBind(i: Intent?): IBinder? = null
    @SuppressLint("MissingPermission")
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("ride", "Trip", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, "ride").setSmallIcon(R.drawable.ic).setContentTitle("Trip sedang direkam").setContentIntent(open).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION) else startForeground(1, n)
        val lm = getSystemService(LocationManager::class.java)
        lm.removeUpdates(listener)
        lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener)
        return START_NOT_STICKY
    }
    override fun onDestroy() { getSystemService(LocationManager::class.java).removeUpdates(listener) }
}

data class Trip(val date: Long, val km: Double, val sec: Long, val top: Int, val pts: List<GeoPoint>)

object Store {
    private fun file(c: Context) = File(c.filesDir, "trips.json")
    fun load(c: Context): List<Trip> = if (!file(c).exists()) emptyList() else runCatching {
        val a = JSONArray(file(c).readText())
        List(a.length()) { i ->
            val o = a.getJSONObject(i); val p = o.getJSONArray("p")
            Trip(o.getLong("d"), o.getDouble("k"), o.getLong("s"), o.getInt("t"),
                List(p.length()) { j -> p.getJSONArray(j).let { GeoPoint(it.getDouble(0), it.getDouble(1)) } })
        }
    }.getOrElse {
        // jangan sampai save berikutnya menimpa riwayat yang gagal dibaca
        file(c).renameTo(File(c.filesDir, "trips.rusak-${System.currentTimeMillis()}.json"))
        emptyList()
    }
    fun save(c: Context, list: List<Trip>): Boolean = runCatching {
        val a = JSONArray()
        list.forEach { t ->
            a.put(JSONObject().put("d", t.date).put("k", t.km).put("s", t.sec).put("t", t.top)
                .put("p", JSONArray(t.pts.map { JSONArray().put(it.latitude).put(it.longitude) })))
        }
        val tmp = File(c.filesDir, "trips.tmp")
        FileOutputStream(tmp).use { it.write(a.toString().toByteArray()); it.fd.sync() }
        check(tmp.renameTo(file(c)))
    }.isSuccess
}

/** Rute motor dari server publik Valhalla (FOSSGIS). */
fun fetchRoute(a: GeoPoint, b: GeoPoint): List<GeoPoint> {
    val q = """{"locations":[{"lat":${a.latitude},"lon":${a.longitude}},{"lat":${b.latitude},"lon":${b.longitude}}],"costing":"motorcycle","costing_options":{"motorcycle":{"use_highways":0,"use_tolls":0}}}"""
    val c = URL("https://valhalla1.openstreetmap.de/route?json=" + URLEncoder.encode(q, "UTF-8")).openConnection()
    c.setRequestProperty("User-Agent", "Glimtour/0.3"); c.connectTimeout = 10000; c.readTimeout = 20000
    val s = JSONObject(c.getInputStream().bufferedReader().readText()).getJSONObject("trip").getJSONArray("legs").getJSONObject(0).getString("shape")
    var i = 0
    fun next(): Int {
        var shift = 0; var r = 0; var v: Int
        do { v = s[i++].code - 63; r = r or ((v and 31) shl shift); shift += 5 } while (v >= 32)
        return if (r and 1 == 1) (r shr 1).inv() else r shr 1
    }
    var lat = 0; var lon = 0
    val out = mutableListOf<GeoPoint>()
    while (i < s.length) { lat += next(); lon += next(); out.add(GeoPoint(lat / 1e6, lon / 1e6)) }
    return out
}
