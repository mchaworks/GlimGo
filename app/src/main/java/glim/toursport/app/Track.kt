package glim.toursport.app

import java.io.File
import java.io.RandomAccessFile
import kotlin.math.*

// Kotlin murni (tanpa Android) supaya bisa dites di JVM biasa.

fun meters(la1: Double, lo1: Double, la2: Double, lo2: Double): Double {
    val a = sin(Math.toRadians(la2 - la1) / 2).pow(2) +
        cos(Math.toRadians(la1)) * cos(Math.toRadians(la2)) * sin(Math.toRadians(lo2 - lo1) / 2).pow(2)
    return 12_742_000 * asin(min(1.0, sqrt(a)))
}

/** Buang fix jelek, lompatan, dan drift saat diam; haluskan kecepatan. */
class GpsFilter(private val maxSpeed: Float = MAX_SPEED, private val still: Float = STILL, private val step: Double = 5.0) {
    data class Out(val kmh: Int, val addKm: Double, val newPoint: Boolean, val movedMs: Long = 0, val mps: Double = 0.0)
    private var has = false
    private var lat = 0.0
    private var lon = 0.0
    private var t = 0L
    private var anchorT = 0L
    private var rawLat = 0.0
    private var rawLon = 0.0
    private var last = 0.0
    private var jumps = 0
    private val recent = mutableListOf<Double>()

    fun reset() { has = false; jumps = 0; last = 0.0; recent.clear() }

    /** speed dalam m/s (null kalau GPS tidak memberi), tMs waktu monotonik. */
    fun add(la: Double, lo: Double, accuracy: Float, speed: Float?, tMs: Long): Out? {
        if (accuracy > MAX_ACCURACY) return null
        if (!has && accuracy > 20f) return null // jangkar awal/pemulihan harus cukup akurat
        if (!has) {
            anchor(la, lo, tMs); raw(la, lo, tMs); has = true
            val v = smooth(speed?.toDouble() ?: 0.0)
            return Out(kmh(v), 0.0, true, mps = v)
        }
        val dt = (tMs - t) / 1000.0
        if (dt <= 0) return null
        // lompatan diukur antar fix berurutan (dikurangi akurasi), bukan dari jangkar lama
        if ((meters(rawLat, rawLon, la, lo) - accuracy) / dt > maxSpeed || (speed ?: 0f) > maxSpeed) {
            // 3x berturut-turut berarti posisi lama yang salah: pindah jangkar, jarak tidak dihitung
            if (++jumps < 3) return null
            jumps = 0; last = 0.0; recent.clear(); anchor(la, lo, tMs); raw(la, lo, tMs)
            return Out(0, 0.0, true)
        }
        jumps = 0; raw(la, lo, tMs)
        val d = meters(lat, lon, la, lo)
        val moved = d >= step && if (speed == null) d >= accuracy else speed >= still || d >= max(20f, accuracy)
        val ms = if (moved) movedMs(tMs - anchorT, d, still) else 0L
        // tanpa sensor kecepatan, tahan angka terakhir selagi jarak masih terkumpul
        val v = when {
            speed != null -> smooth(speed.toDouble())
            moved -> smooth(d * 1000 / ms)
            tMs - anchorT < 8000 -> last
            else -> smooth(0.0)
        }
        if (!moved) return Out(kmh(v), 0.0, false, mps = v)
        anchor(la, lo, tMs)
        return Out(kmh(v), d / 1000, true, ms, v)
    }

    private fun anchor(la: Double, lo: Double, tMs: Long) { lat = la; lon = lo; anchorT = tMs }
    private fun raw(la: Double, lo: Double, tMs: Long) { rawLat = la; rawLon = lo; t = tMs }
    private fun kmh(v: Double) = (v * 3.6).roundToInt()

    // median 3 sampel: satu lonjakan tidak bisa jadi "kecepatan tertinggi"
    private fun smooth(v: Double): Double {
        recent.add(if (v < still) 0.0 else v)
        if (recent.size > 3) recent.removeAt(0)
        val m = if (recent.size < 3) recent.min() else recent.sorted()[1]
        last = m; return m
    }

    companion object {
        const val MAX_ACCURACY = 30f // meter
        const val MAX_SPEED = 60f    // m/s, sekitar 216 km/jam
        const val STILL = 0.8f       // m/s, di bawah ini dianggap diam
        const val RUN_STILL = 0.5f
    }
}

data class P(val lat: Double, val lon: Double, val time: Long, val ms: Long, val km: Double, val alt: Double?)

/** Tanjakan kumulatif; perubahan di bawah 5 m dianggap noise. */
class Climb(var gain: Double? = null) {
    private var ref: Double? = null
    fun reset() { ref = null }
    fun add(a: Double) {
        val r = ref
        if (r == null) { ref = a; if (gain == null) gain = 0.0 }
        else if (a - r >= 5) { gain = (gain ?: 0.0) + a - r; ref = a }
        else if (r - a >= 5) ref = a
    }
}

/** Waktu bergerak suatu ruas: tidak lebih lama dari menempuhnya pada kecepatan minimum. */
fun movedMs(dtMs: Long, m: Double, still: Float): Long = min(dtMs, (m / still * 1000).toLong()).coerceAtLeast(0)

fun movingMs(log: List<P>, still: Float = GpsFilter.RUN_STILL): Long {
    var km = 0.0; var ms = 0L; var sum = 0L
    for (p in log) { sum += movedMs(p.ms - ms, (p.km - km) * 1000, still); km = p.km; ms = p.ms }
    return sum
}

/** Waktu bergerak (ms) tiap kilometer penuh. */
fun splits(log: List<P>, still: Float = GpsFilter.RUN_STILL): List<Long> {
    val out = mutableListOf<Long>(); var km = 0.0; var ms = 0L; var moving = 0L; var mark = 0L
    for (p in log) {
        val step = movedMs(p.ms - ms, (p.km - km) * 1000, still)
        while (p.km >= out.size + 1) {
            val at = moving + (step * (out.size + 1 - km) / (p.km - km)).toLong()
            out.add(at - mark); mark = at
        }
        moving += step; km = p.km; ms = p.ms
    }
    return out
}

/** Waktu bergerak (ms) pada jarak x km; null kalau x di dalam celah sinyal > 100 m. */
private const val GAP_KM = 0.1 + 1e-6 // toleransi pembulatan: ruas tepat 100 m bukan celah

private fun timeAt(log: List<P>, cum: LongArray, x: Double): Double? {
    var lo = 0; var hi = log.lastIndex
    while (lo < hi) { val mid = (lo + hi) / 2; if (log[mid].km < x) lo = mid + 1 else hi = mid }
    val b = log[lo]; val a = log.getOrNull(lo - 1) ?: return cum[lo].toDouble()
    val d = b.km - a.km
    if (d > GAP_KM && x < b.km) return null
    return if (d <= 0) cum[lo].toDouble() else cum[lo - 1] + (cum[lo] - cum[lo - 1]) * (x - a.km) / d
}

private fun cumulative(log: List<P>, still: Float): LongArray {
    var km = 0.0; var ms = 0L; var sum = 0L
    return LongArray(log.size) { i -> val p = log[i]; sum += movedMs(p.ms - ms, (p.km - km) * 1000, still); km = p.km; ms = p.ms; sum }
}

/** Jendela 1 km tercepat di posisi mana pun; jendela yang memuat celah sinyal dibuang. */
fun bestRolling(log: List<P>, still: Float = GpsFilter.RUN_STILL): Long? {
    if (log.size < 2) return null
    val cum = cumulative(log, still); val end = log.last().km
    val gaps = log.zipWithNext().filter { (p, q) -> q.km - p.km > GAP_KM }
    fun inGap(a: Double, b: Double) = gaps.any { (p, q) -> p.km < b && q.km > a }
    return log.flatMap { listOf(it.km, it.km - 1) }.filter { it >= 0 && it + 1 <= end + 1e-9 }.sorted()
        .mapNotNull { s -> val a = timeAt(log, cum, s); val b = timeAt(log, cum, s + 1); if (a == null || b == null || b <= a) null else s to (b - a).toLong() }
        .sortedBy { it.second }.firstOrNull { !inGap(it.first, it.first + 1) }?.second
}

/** (km, ms per km) tiap potongan jarak; null = tidak ada data yang sah. */
fun paceSeries(log: List<P>, still: Float): List<Pair<Double, Double?>> {
    if (log.size < 2) return emptyList()
    val cum = cumulative(log, still); val end = log.last().km
    val step = max(0.1, end / 200)
    return (0 until (end / step).toInt()).map { i ->
        val a = timeAt(log, cum, i * step); val b = timeAt(log, cum, (i + 1) * step)
        (i + 1) * step to if (a == null || b == null || b <= a) null else (b - a) / step
    }
}

fun shareText(type: Int, km: Double, sec: Long, movingMs: Long): String {
    val ms = if (movingMs > 0) movingMs else sec * 1000
    val avg = if (sport(type).foot) "pace ${pace(ms, km)} /km" else "rata-rata ${if (ms > 0) (km * 3_600_000 / ms).toInt() else 0} km/jam"
    return "GlimGo %s %.1f km, %s".format(sport(type).label.lowercase(), km, avg) + if (movingMs > 0) "" else " (dari durasi)"
}

fun mmss(ms: Long): String = "%d:%02d".format(ms / 60_000, ms / 1000 % 60)

fun pace(ms: Long, km: Double): String {
    if (km < 0.01 || ms <= 0) return "--:--"
    val perKm = (ms / km).toLong()
    return if (perKm >= 3_600_000) "--:--" else mmss(perKm)
}

/** Jurnal trip aktif. Baris lama (5 kolom) tetap terbaca. */
class Journal(private val f: File) {
    data class Saved(val km: Double, val top: Int, val ms: Long, val type: Int, val moving: Long, val gain: Double?, val pts: List<P>, val running: Boolean)
    fun append(km: Double, top: Int, ms: Long, type: Int, moving: Long, gain: Double?, p: P?, running: Boolean) {
        runCatching { f.appendText("$km;$top;$ms;${p?.lat ?: ""};${p?.lon ?: ""};$type;$moving;${gain ?: ""};${p?.time ?: ""};${p?.alt ?: ""};${if (running) 1 else 0}\n") }
    }
    fun read(): Saved? {
        if (!f.exists()) return null
        val text = f.readText()
        val whole = text.substring(0, text.lastIndexOf('\n') + 1)
        if (whole.length != text.length) RandomAccessFile(f, "rw").use { it.setLength(whole.toByteArray().size.toLong()) }
        var last: Saved? = null
        val pts = mutableListOf<P>()
        for (line in whole.split('\n')) {
            val c = line.split(';')
            if (c.size < 5) continue
            val km = c[0].toDoubleOrNull() ?: continue
            val ms = c[2].toLongOrNull() ?: continue
            val la = c[3].toDoubleOrNull(); val lo = c[4].toDoubleOrNull()
            if (la != null && lo != null) pts.add(P(la, lo, c.getOrNull(8)?.toLongOrNull() ?: 0, ms, km, c.getOrNull(9)?.toDoubleOrNull()))
            last = Saved(km, c[1].toIntOrNull() ?: 0, ms, c.getOrNull(5)?.toIntOrNull() ?: 0,
                c.getOrNull(6)?.toLongOrNull() ?: 0, c.getOrNull(7)?.toDoubleOrNull(), pts, c.getOrNull(10) == "1")
        }
        return last
    }
    fun clear() { f.delete() }
}
