package glim.toursport.app

import android.content.Context
import android.content.SharedPreferences
import org.json.*

data class Vehicle(val id: String, val car: Boolean, val name: String, val brand: String = "", val model: String = "",
    val nick: String = "", val fuel: String = "", val tank: Double = 0.0, val kmpl: Double = 0.0, val price: Double = 0.0,
    val filledAt: Long = 0, val deleted: Boolean = false)

/** Hapus = tandai saja, supaya riwayat lama tetap terbaca. */
object Vehicles {
    private fun p(c: Context) = c.getSharedPreferences("vehicles", 0)
    fun migrateTrips(c: Context, old: SharedPreferences, trips: List<Trip>): List<Trip> {
        migrate(c, old)
        if (p(c).getBoolean("linked", false) || load(c).none { it.id == "legacy" && !it.deleted }) return trips
        val next = linkLegacy(trips)
        if (next != trips) {
            val ok = runCatching {
                val f = java.io.File(c.filesDir, "trips.json"); val bak = java.io.File(c.filesDir, "trips.pre-vehicle.bak")
                if (f.exists() && !bak.exists()) f.copyTo(bak)
            }.isSuccess && Store.save(c, next)
            if (!ok) return trips
        }
        p(c).edit().putBoolean("linked", true).apply()
        return next
    }
    fun export(c: Context) = JSONArray(p(c).getString("list", "[]"))
    fun restore(c: Context, a: JSONArray, profile: SharedPreferences) {
        parse(a).forEach { put(c, it) }
        p(c).edit().putString("seen", "${profile.getString("bike", "")}|${profile.number("tank")}|${profile.number("kmpl")}").apply()
    }
    fun load(c: Context): List<Vehicle> = runCatching { parse(export(c)) }.getOrDefault(emptyList())
    private fun parse(a: JSONArray): List<Vehicle> =
        List(a.length()) { a.getJSONObject(it).let { o -> Vehicle(o.getString("id"), o.getBoolean("car"), o.getString("name"),
            o.optString("brand"), o.optString("model"), o.optString("nick"), o.optString("fuel"), o.optDouble("tank", 0.0),
            o.optDouble("kmpl", 0.0), o.optDouble("price", 0.0), o.optLong("filled"), o.optBoolean("deleted")) } }
    fun put(c: Context, v: Vehicle) {
        val l = load(c)
        val next = if (l.any { it.id == v.id }) l.map { if (it.id == v.id) v else it } else l + v
        p(c).edit().putString("list", JSONArray(next.map { JSONObject().put("id", it.id).put("car", it.car).put("name", it.name)
            .put("brand", it.brand).put("model", it.model).put("nick", it.nick).put("fuel", it.fuel).put("tank", it.tank)
            .put("kmpl", it.kmpl).put("price", it.price).put("filled", it.filledAt).put("deleted", it.deleted) }).toString()).apply()
    }
    fun add(c: Context, name: String, car: Boolean) = Vehicle("v${System.currentTimeMillis()}", car, name.trim()).also { put(c, it) }
    fun default(c: Context) = load(c).filter { !it.deleted }.let { l -> l.find { it.id == p(c).getString("default", "") } ?: l.firstOrNull() }
    fun setDefault(c: Context, id: String) = p(c).edit().putString("default", id).apply()
    /** Profil motor lama jadi kendaraan "legacy"; disalin ulang hanya kalau profil lamanya berubah. */
    fun migrate(c: Context, old: SharedPreferences) {
        val bike = old.getString("bike", "")!!
        val seen = "$bike|${old.number("tank")}|${old.number("kmpl")}"
        if (bike.isBlank() || p(c).getString("seen", "") == seen) return
        val v = load(c).find { it.id == "legacy" } ?: Vehicle("legacy", false, bike)
        put(c, v.copy(name = bike, tank = old.number("tank"), kmpl = old.number("kmpl")))
        p(c).edit().putString("seen", seen).apply()
    }
}

/** Versi lama hanya punya satu motor. Impor dan trip yang sudah punya kendaraan tidak disentuh. */
fun linkLegacy(trips: List<Trip>) = trips.map { if (it.type == 0 && !it.imported && it.vehicleId.isEmpty()) it.copy(vehicleId = "legacy") else it }

/** Semua angka BBM adalah perkiraan, bukan catatan pembelian. */
fun litres(km: Double, v: Vehicle) = if (v.kmpl > 0) km / v.kmpl else null
fun remaining(v: Vehicle, trips: List<Trip>) = if (v.filledAt > 0 && v.tank * v.kmpl > 0)
    (v.tank * v.kmpl - trips.filter { it.type == 0 && it.vehicleId == v.id && it.begin >= v.filledAt }.sumOf { it.km }).coerceAtLeast(0.0) else null
fun fuelText(km: Double, v: Vehicle) = litres(km, v)?.let { l -> "%.2f L".format(l) + if (v.price > 0) " · Rp%,.0f".format(l * v.price) else "" }

/** 0 olahraga, 1 motor, 2 mobil. Touring tanpa kendaraan berasal dari versi khusus motor. */
fun group(t: Trip, v: List<Vehicle>) = if (t.type != 0) 0 else if (v.any { it.id == t.vehicleId && it.car }) 2 else 1
fun title(t: Trip, v: List<Vehicle>) = when (group(t, v)) { 0 -> sport(t.type).label; 1 -> "Touring motor"; else -> "Touring mobil" }
