package id.touring.app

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
class GpsFilter {
    data class Out(val kmh: Int, val addKm: Double, val newPoint: Boolean)
    private var has = false
    private var lat = 0.0
    private var lon = 0.0
    private var t = 0L
    private var jumps = 0
    private val recent = mutableListOf<Double>()

    fun reset() { has = false; jumps = 0; recent.clear() }

    /** speed dalam m/s (null kalau GPS tidak memberi), tMs waktu monotonik. */
    fun add(la: Double, lo: Double, accuracy: Float, speed: Float?, tMs: Long): Out? {
        if (accuracy > MAX_ACCURACY) return null
        if (!has) { anchor(la, lo); has = true; t = tMs; return Out(smooth(speed?.toDouble() ?: 0.0), 0.0, true) }
        val dt = (tMs - t) / 1000.0
        if (dt <= 0) return null
        val d = meters(lat, lon, la, lo)
        if (d / dt > MAX_SPEED || (speed ?: 0f) > MAX_SPEED) {
            // 3x berturut-turut berarti posisi lama yang salah: pindah jangkar, jarak tidak dihitung
            if (++jumps < 3) return null
            jumps = 0; recent.clear(); anchor(la, lo); t = tMs
            return Out(0, 0.0, true)
        }
        jumps = 0; t = tMs
        val moved = d >= 5 && if (speed == null) d >= accuracy else speed >= STILL || d >= max(20f, accuracy)
        val kmh = smooth(speed?.toDouble() ?: if (moved) d / dt else 0.0)
        if (!moved) return Out(kmh, 0.0, false)
        anchor(la, lo)
        return Out(kmh, d / 1000, true)
    }

    private fun anchor(la: Double, lo: Double) { lat = la; lon = lo }

    // median 3 sampel: satu lonjakan tidak bisa jadi "kecepatan tertinggi"
    private fun smooth(v: Double): Int {
        recent.add(if (v < STILL) 0.0 else v)
        if (recent.size > 3) recent.removeAt(0)
        val m = if (recent.size < 3) recent.min() else recent.sorted()[1]
        return (m * 3.6).roundToInt()
    }

    companion object {
        const val MAX_ACCURACY = 30f // meter
        const val MAX_SPEED = 60f    // m/s, sekitar 216 km/jam
        const val STILL = 0.8f       // m/s, di bawah ini dianggap diam
    }
}

/** Catatan trip yang sedang jalan, satu baris per checkpoint. Selamat kalau proses mati. */
class Journal(private val f: File) {
    data class Saved(val km: Double, val top: Int, val ms: Long, val pts: List<Pair<Double, Double>>)

    fun append(km: Double, top: Int, ms: Long, point: Pair<Double, Double>?) {
        runCatching { f.appendText("$km;$top;$ms;${point?.first ?: ""};${point?.second ?: ""}\n") }
    }

    fun read(): Saved? {
        if (!f.exists()) return null
        val text = f.readText()
        val whole = text.substring(0, text.lastIndexOf('\n') + 1)
        // buang baris yang terpotong supaya append berikutnya tidak nempel di situ
        if (whole.length != text.length) RandomAccessFile(f, "rw").use { it.setLength(whole.toByteArray().size.toLong()) }
        var km = 0.0
        var top = 0
        var ms = 0L
        var seen = false
        val pts = mutableListOf<Pair<Double, Double>>()
        for (line in whole.split('\n')) {
            val p = line.split(';')
            if (p.size != 5) continue
            km = p[0].toDoubleOrNull() ?: continue
            top = p[1].toIntOrNull() ?: continue
            ms = p[2].toLongOrNull() ?: continue
            seen = true
            val la = p[3].toDoubleOrNull()
            val lo = p[4].toDoubleOrNull()
            if (la != null && lo != null) pts.add(la to lo)
        }
        return if (seen) Saved(km, top, ms, pts) else null
    }

    fun clear() { f.delete() }
}
