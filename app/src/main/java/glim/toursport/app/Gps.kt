package glim.toursport.app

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
    var mps by mutableDoubleStateOf(0.0)
    var type by mutableIntStateOf(0) // 0 touring, 1 lari
    var moving = 0L
    val log = mutableListOf<P>()
    val climb = Climb()
    var vehicleId by mutableStateOf("")
    var car by mutableStateOf(false)
    var ask by mutableStateOf(false)
    private var seen = 0L
    fun gps() = now() - seen < 5000
    var here by mutableStateOf<GeoPoint?>(null)
    val pts = mutableStateListOf<GeoPoint>()
    private var acc = 0L
    private var since = 0L
    private var fixAt = 0L
    private var savedAt = 0L
    private var filter = GpsFilter()
    private var journal: Journal? = null
    private fun now() = SystemClock.elapsedRealtime()
    private fun millis() = acc + if (state == 1) now() - since else 0L
    fun seconds() = millis() / 1000

    /** Pulihkan trip yang terputus karena proses mati; muncul dalam keadaan jeda. */
    fun init(c: Context) {
        if (journal != null) return
        val j = Journal(File(c.filesDir, "ride.log")); journal = j
        c.getSharedPreferences("ride", 0).let { vehicleId = it.getString("id", "")!!; car = it.getBoolean("car", false) }
        val s = runCatching { j.read() }.getOrNull() ?: return
        km = s.km; top = s.top; acc = s.ms
        type = s.type; moving = s.moving; climb.gain = s.gain; log.addAll(s.pts)
        pts.addAll(s.pts.map { GeoPoint(it.lat, it.lon) })
        interrupted = s.running; state = 2
    }
    private fun checkpoint(p: P? = null) {
        savedAt = now()
        journal?.append(km, top, millis(), type, moving, climb.gain, p, state == 1)
    }
    fun start() { if (state == 0) reset(); since = now(); climb.reset()
        filter = if (sport(type).foot) GpsFilter(12f, GpsFilter.RUN_STILL, 3.0) else GpsFilter(); state = 1; checkpoint() }
    private var interrupted = false
    /** Lanjutkan rekaman yang terputus saat servis dihidupkan ulang oleh sistem. */
    fun resume(): Boolean {
        if (state == 1) return true
        if (!interrupted || state != 2) return false
        interrupted = false; start(); return true
    }
    fun pause() { if (state != 1) return; acc = millis(); speed = 0; mps = 0.0; state = 2; checkpoint() }
    fun reset() { state = 0; km = 0.0; speed = 0; mps = 0.0; top = 0; acc = 0; pts.clear(); log.clear(); moving = 0; climb.gain = null; journal?.clear() }
    /** Sinyal hilang: jangan biarkan angka kecepatan lama nyangkut. */
    fun stale() { if (state == 1 && now() - fixAt > 4000) { speed = 0; mps = 0.0 } }
    fun on(l: Location) {
        val p = GeoPoint(l.latitude, l.longitude); here = p
        if (l.hasAccuracy() && l.accuracy <= GpsFilter.MAX_ACCURACY) seen = now()
        if (state != 1) return
        val o = filter.add(l.latitude, l.longitude, if (l.hasAccuracy()) l.accuracy else Float.MAX_VALUE,
            if (l.hasSpeed()) l.speed else null, l.elapsedRealtimeNanos / 1_000_000) ?: return
        fixAt = now(); speed = o.kmh; top = maxOf(top, speed); km += o.addKm; mps = o.mps; moving += o.movedMs
        if (o.newPoint) {
            val alt = if (l.hasAltitude() && (!l.hasVerticalAccuracy() || l.verticalAccuracyMeters <= 20)) l.altitude else null
            alt?.let { climb.add(it) }
            val q = P(p.latitude, p.longitude, l.time, millis(), km, alt)
            pts.add(p); log.add(q); checkpoint(q)
        }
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
        val n = Notification.Builder(this, "ride").setSmallIcon(R.drawable.ic).setContentTitle("Aktivitas sedang direkam").setContentIntent(open).build()
        val started = runCatching {
            if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION) else startForeground(1, n)
        }.isSuccess
        // i == null: dihidupkan ulang sistem. Kalau ditolak, trip tetap dipulihkan dalam keadaan jeda.
        if (!started || (i == null && run { Ride.init(this); !hasGps() || !Ride.resume() })) { stopSelf(); return START_NOT_STICKY }
        val lm = getSystemService(LocationManager::class.java)
        lm.removeUpdates(listener)
        lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener)
        return START_STICKY
    }
    override fun onDestroy() { getSystemService(LocationManager::class.java).removeUpdates(listener) }
}

data class Trip(val date: Long, val km: Double, val sec: Long, val top: Int, val pts: List<GeoPoint>,
    val type: Int = 0, val moving: Long = -1, val gain: Double? = null, val log: List<P> = emptyList(),
    val title: String = "", val desc: String = "", val isPublic: Boolean = false,
    val sourceRecordId: String = "", val hr: Int? = null,
    val sourcePackageName: String = "", val sourceDisplayName: String = "", val importProvider: String = "",
    val startMs: Long = 0, val routeState: String = "", val vehicleId: String = "") {
    val imported get() = importProvider.isNotEmpty()
    val begin get() = if (startMs > 0) startMs else log.firstOrNull()?.time?.takeIf { it > 0 } ?: (date - sec * 1000)
}

object Store {
    private fun file(c: Context) = File(c.filesDir, "trips.json")
    fun load(c: Context): List<Trip> = if (!file(c).exists()) emptyList() else runCatching {
        decode(file(c).readText())
    }.getOrElse {
        // jangan sampai save berikutnya menimpa riwayat yang gagal dibaca
        file(c).renameTo(File(c.filesDir, "trips.rusak-${System.currentTimeMillis()}.json"))
        emptyList()
    }
    fun decode(text: String): List<Trip> {
        val a = JSONArray(text)
        return  List(a.length()) { i ->
            val o = a.getJSONObject(i); val p = o.getJSONArray("p")
            Trip(o.getLong("d"), o.getDouble("k"), o.getLong("s"), o.getInt("t"),
                List(p.length()) { j -> p.getJSONArray(j).let { GeoPoint(it.getDouble(0), it.getDouble(1)) } },
                o.optInt("a", 0), o.optLong("m", -1), if (o.has("g")) o.getDouble("g") else null,
                (0 until p.length()).map { p.getJSONArray(it) }.filter { it.length() >= 5 }.map {
                    P(it.getDouble(0), it.getDouble(1), it.getLong(2), it.getLong(3), it.getDouble(4), if (it.length() > 5) it.getDouble(5) else null) }, o.optString("n"), o.optString("x"), o.optBoolean("v"), o.optString("h"), if (o.has("hr")) o.getInt("hr") else null,
                o.optString("sp"), o.optString("sn"), o.optString("ip", if (o.optString("h").isNotEmpty()) "health_connect" else ""), o.optLong("st"), o.optString("rs"), o.optString("vi"))
        }
    }
    fun encode(list: List<Trip>): String {
        val a = JSONArray()
        list.forEach { t ->
            a.put(JSONObject().put("d", t.date).put("k", t.km).put("s", t.sec).put("t", t.top)
                .put("a", t.type).put("m", t.moving).putOpt("g", t.gain).put("n", t.title).put("x", t.desc).put("v", t.isPublic).put("h", t.sourceRecordId).putOpt("hr", t.hr).put("sp", t.sourcePackageName).put("sn", t.sourceDisplayName).put("ip", t.importProvider).put("st", t.startMs).put("rs", t.routeState).put("vi", t.vehicleId)
                .put("p", JSONArray(if (t.log.size == t.pts.size) t.log.map { JSONArray().put(it.lat).put(it.lon).put(it.time).put(it.ms).put(it.km).apply { it.alt?.let { v -> put(v) } } }
                    else t.pts.map { JSONArray().put(it.latitude).put(it.longitude) })))
        }
        return a.toString()
    }
    fun save(c: Context, list: List<Trip>): Boolean = runCatching {
        val bak = File(c.filesDir, "trips.v1.bak")
        if (file(c).exists() && !bak.exists()) file(c).copyTo(bak)
        val tmp = File(c.filesDir, "trips.tmp")
        FileOutputStream(tmp).use { it.write(encode(list).toByteArray()); it.fd.sync() }
        check(tmp.renameTo(file(c)))
    }.isSuccess
}

class Place(val name: String, val area: String, val point: GeoPoint)

/** Titik dari teks bagikan/link Google Maps, atau koordinat "-0.95, 100.35". */
fun fromGoogle(q: String): Place? {
    val link = Regex("""https://(maps\.app\.goo\.gl|goo\.gl/maps|(www\.|maps\.)?google\.[a-z.]+/maps)\S*""").find(q)?.value
    val pairs = listOf("""!3d(-?\d+\.\d+)!4d(-?\d+\.\d+)""", """[?&](?:q|query|destination)=(-?\d+\.\d+)(?:,|%2C)\+?(-?\d+\.\d+)""",
        """/(?:search|place|dir)/(-?\d+\.\d+),\+?(-?\d+\.\d+)""", """@(-?\d+\.\d+),(-?\d+\.\d+)""").map { Regex(it) }
    fun point(text: String) = pairs.firstNotNullOfOrNull { it.find(text) }?.let { GeoPoint(it.groupValues[1].toDouble(), it.groupValues[2].toDouble()) }
    val plain = Regex("""^\s*(-?\d{1,2}\.\d+)\s*,\s*(-?\d{1,3}\.\d+)\s*$""").find(q)
    val found = if (plain != null) GeoPoint(plain.groupValues[1].toDouble(), plain.groupValues[2].toDouble())
    else if (link != null) point(link) ?: runCatching {
        // link pendek: ikuti pengalihannya, lalu cari koordinat di alamat atau isi halaman
        val c = URL(link).openConnection()
        c.connectTimeout = 8000; c.readTimeout = 8000
        val body = c.getInputStream().bufferedReader().readText()
        point(c.url.toString()) ?: point(body)
    }.getOrNull()
    else null
    if (found == null) return null
    val name = q.substringBefore("https://").trim().lineSequence().firstOrNull().orEmpty()
    return Place(if (plain == null && name.isNotEmpty()) name else "Titik dari Google Maps", "Google Maps", found)
}

/** Teks yang dibagikan dari aplikasi lain, menunggu dipakai di kolom cari. */
object Incoming { var text by androidx.compose.runtime.mutableStateOf<String?>(null) }

/** Pencarian tempat OpenStreetMap (Photon), diutamakan yang dekat. */
fun places(q: String, near: GeoPoint?): List<Place> {
    fromGoogle(q)?.let { return listOf(it) }
    val bias = near?.let { "&lat=${it.latitude}&lon=${it.longitude}" } ?: ""
    val c = URL("https://photon.komoot.io/api/?limit=6&q=" + URLEncoder.encode(q, "UTF-8") + bias).openConnection()
    c.setRequestProperty("User-Agent", "GlimGo/0.3"); c.connectTimeout = 8000; c.readTimeout = 8000
    val a = JSONObject(c.getInputStream().bufferedReader().readText()).getJSONArray("features")
    return List(a.length()) { i ->
        val f = a.getJSONObject(i); val p = f.getJSONObject("properties"); val g = f.getJSONObject("geometry").getJSONArray("coordinates")
        Place(p.optString("name", p.optString("street", q)),
            listOf("city", "county", "state").map { p.optString(it) }.filter { it.isNotEmpty() }.distinct().joinToString(", "),
            GeoPoint(g.getDouble(1), g.getDouble(0)))
    }
}

/** Rute dari server publik Valhalla (FOSSGIS), sesuai jenis olahraga. */
fun fetchRoute(a: GeoPoint, b: GeoPoint, type: Int): Route {
    val mode = if (sport(type).foot) "pedestrian" else if (sport(type) == Sport.Sepeda) "bicycle" else if (Ride.car) "auto" else "motorcycle"
    val options = if (mode == "motorcycle") ""","costing_options":{"motorcycle":{"use_highways":0,"use_tolls":0}}""" else ""
    val q = """{"locations":[{"lat":${a.latitude},"lon":${a.longitude}},{"lat":${b.latitude},"lon":${b.longitude}}],"costing":"$mode"$options}"""
    val c = URL("https://valhalla1.openstreetmap.de/route?json=" + URLEncoder.encode(q, "UTF-8")).openConnection()
    c.setRequestProperty("User-Agent", "GlimGo/0.3"); c.connectTimeout = 10000; c.readTimeout = 20000
    val leg = JSONObject(c.getInputStream().bufferedReader().readText()).getJSONObject("trip").getJSONArray("legs").getJSONObject(0)
    val s = leg.getString("shape")
    val m = leg.getJSONArray("maneuvers")
    // manuver pertama hanya "mulai jalan", jadi dilewati
    val steps = (1 until m.length()).map { k ->
        val x = m.getJSONObject(k)
        Step(x.getInt("type"), x.optJSONArray("street_names")?.optString(0).orEmpty(), x.getInt("begin_shape_index"))
    }
    var i = 0
    fun next(): Int {
        var shift = 0; var r = 0; var v: Int
        do { v = s[i++].code - 63; r = r or ((v and 31) shl shift); shift += 5 } while (v >= 32)
        return if (r and 1 == 1) (r shr 1).inv() else r shr 1
    }
    var lat = 0; var lon = 0
    val out = mutableListOf<GeoPoint>()
    while (i < s.length) { lat += next(); lon += next(); out.add(GeoPoint(lat / 1e6, lon / 1e6)) }
    return Route(out, steps)
}

fun gpx(t: Trip): String = buildString {
    append("<?xml version=\"1.0\" encoding=\"UTF-8\"?><gpx version=\"1.1\" creator=\"GlimGo\" xmlns=\"http://www.topografix.com/GPX/1/1\"><trk><name>${xml(t.title)}</name><desc>${xml(t.desc)}</desc><type>")
    append(sport(t.type).gpx); append("</type><trkseg>")
    if (t.log.size == t.pts.size) t.log.forEach { p ->
        append("<trkpt lat=\"${p.lat}\" lon=\"${p.lon}\">")
        p.alt?.let { append("<ele>$it</ele>") }
        if (p.time > 0) append("<time>${java.time.Instant.ofEpochMilli(p.time)}</time>")
        append("</trkpt>")
    } else t.pts.forEach { append("<trkpt lat=\"${it.latitude}\" lon=\"${it.longitude}\"/>") }
    append("</trkseg></trk></gpx>")
}

private fun xml(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
/** Waktu untuk pace lari; dihitung dari titik rekaman, fallback untuk trip lama. */
fun runMs(t: Trip) = knownMoving(t) ?: (t.sec * 1000)

fun gpxName(t: Trip) = "GlimGo-${sport(t.type).label.lowercase().replace(' ', '-')}-${t.date}.gpx"
