package glim.toursport.app

import org.osmdroid.util.GeoPoint
import kotlin.math.abs

// Logika impor murni, tanpa SDK Health Connect, supaya bisa dites.
data class RoutePoint(val time: Long, val lat: Double, val lon: Double, val alt: Double?)
data class Session(val id: String, val pkg: String, val label: String, val title: String, val start: Long, val end: Long,
    val meters: Double?, val hr: Int?, val gain: Double?, val route: List<RoutePoint>?, val routeState: String, val type: Int = 1)
data class Plan(val trips: List<Trip>, val added: Int, val duplicate: Int, val noDistance: Int)

/** Buang koordinat tidak sah, waktu ganda, dan lompatan > 12 m/s. Jarak sumber (km trip) tidak diubah. */
fun Trip.withRoute(route: List<RoutePoint>): Trip {
    val clean = route.filter { it.lat in -90.0..90.0 && it.lon in -180.0..180.0 && !(it.lat == 0.0 && it.lon == 0.0) && it.time > 0 }
        .sortedBy { it.time }.distinctBy { it.time }
    var meter = 0.0; var bad = 0
    val kept = mutableListOf<Pair<RoutePoint, Double>>()
    for (r in clean) {
        val prev = kept.lastOrNull()?.first
        if (prev != null) {
            val d = meters(prev.lat, prev.lon, r.lat, r.lon)
            if (d / ((r.time - prev.time) / 1000.0) > (if (type == Sport.Sepeda.ordinal) 25 else 12)) {
                if (++bad < 3) continue
                // titik lama yang salah atau ada celah: pindah jangkar tanpa menambah jarak
                if (kept.size == 1) kept.clear()
            } else meter += d
        }
        bad = 0; kept.add(r to meter / 1000)
    }
    if (kept.size < 2) return copy(pts = emptyList(), log = emptyList(), routeState = "kosong")
    val log = kept.map { (r, km) -> P(r.lat, r.lon, r.time, (r.time - begin).coerceAtLeast(0), km, r.alt) }
    return copy(pts = log.map { GeoPoint(it.lat, it.lon) }, log = log, routeState = if (meter < km * 900) "tidak lengkap" else "ada")
}

const val MI_FITNESS = "com.xiaomi.wearable"

/** 1 = rekaman GlimGo, 2 = Mi Fitness, 3 = aplikasi Health Connect lain. */
fun category(t: Trip) = if (!t.imported) 1 else if (t.sourcePackageName == MI_FITNESS) 2 else 3

/** Sumber sama: id atau waktu persis. Sumber lain: mulai DAN selesai berdekatan (2 menit). */
fun isDuplicate(s: Session, t: Trip): Boolean {
    if (t.sourceRecordId == s.id && (t.sourcePackageName.isEmpty() || t.sourcePackageName == s.pkg)) return true
    fun family(type: Int) = if (type == Sport.Trail.ordinal) Sport.Lari.ordinal else type
    if (family(t.type) != family(s.type)) return false
    val m = s.meters
    if (m != null && abs(t.km * 1000 - m) > m * 0.15) return false
    val window = if (t.imported && t.sourcePackageName == s.pkg) 5_000L else 120_000L
    return abs(t.begin - s.start) <= window && abs(t.date - s.end) <= window
}

fun plan(existing: List<Trip>, sessions: List<Session>): Plan {
    val all = existing.toMutableList()
    var added = 0; var dup = 0; var none = 0
    for (s in sessions) {
        val i = all.indexOfFirst { isDuplicate(s, it) }
        if (i >= 0) {
            dup++
            // lengkapi sumber untuk impor lama
            val old = all[i]
            if (old.sourceRecordId == s.id && old.sourcePackageName.isEmpty())
                all[i] = old.copy(sourcePackageName = s.pkg, sourceDisplayName = s.label)
            continue
        }
        val m = s.meters
        if (m == null || m <= 0) { none++; continue }
        var date = s.end
        while (all.any { it.date == date }) date++ // date dipakai sebagai kunci unik
        val t = Trip(date, m / 1000, (s.end - s.start) / 1000, 0, emptyList(), s.type, gain = s.gain, title = s.title,
            sourceRecordId = s.id, hr = s.hr, sourcePackageName = s.pkg, sourceDisplayName = s.label,
            importProvider = "health_connect", startMs = s.start, routeState = s.routeState)
        all.add(s.route?.let { t.withRoute(it) } ?: t); added++
    }
    return Plan(all.sortedByDescending { it.date }, added, dup, none)
}

fun sourceName(t: Trip) = t.sourceDisplayName.ifEmpty { t.sourcePackageName.ifEmpty { "sumber tidak diketahui" } }

/** Waktu bergerak kalau diketahui; null berarti hanya durasi yang ada. */
fun knownMoving(t: Trip): Long? = if (t.routeState == "tidak lengkap") null else movingMs(t.log).takeIf { it > 0 } ?: t.moving.takeIf { it > 0 }
