package glim.toursport.app

data class Stats(val count: Int, val km: Double, val sec: Long,
    val runs: Int, val runKm: Double, val runPaceMs: Long, val runFallback: Int, val rolling: Long?, val fastest: Long?,
    val tours: Int, val tourKm: Double, val tourKmh: Int, val tourTop: Int?,
    val others: List<String> = emptyList())

/** days = 0 berarti semua; periode berjalan dihitung dari waktu selesai aktivitas. */
fun stats(all: List<Trip>, now: Long, days: Int): Stats {
    val t = if (days == 0) all else all.filter { it.date >= since(days, now) && it.date <= now }
    val run = t.filter { it.type == 1 || it.type == 5 }
    val tour = t.filter { it.type == 0 }
    val tourMs = tour.sumOf { if (it.moving > 0) it.moving else it.sec * 1000 }
    val runKm = run.sumOf { it.km }
    return Stats(t.size, t.sumOf { it.km }, t.sumOf { it.sec },
        run.size, runKm, if (runKm > 0) (run.sumOf { runMs(it) } / runKm).toLong() else 0, run.count { knownMoving(it) == null },
        run.mapNotNull { bestRolling(it.log) }.minOrNull(), run.flatMap { splits(it.log) }.minOrNull(),
        tour.size, tour.sumOf { it.km }, if (tourMs > 0) (tour.sumOf { it.km } * 3_600_000 / tourMs).toInt() else 0,
        tour.map { it.top }.filter { it > 0 }.maxOrNull(),
        t.filter { it.type in 2..4 }.groupBy { it.type }.map { (k, v) -> "%s · %d aktivitas · %.1f km".format(sport(k).label, v.size, v.sumOf { it.km }) })
}

/** Awal hari lokal; 7 hari = hari ini dan 6 hari sebelumnya. */
fun since(days: Int, now: Long, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()) =
    java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate().minusDays(days - 1L).atStartOfDay(zone).toInstant().toEpochMilli()

/** -1 semua, -2 olahraga, -3 motor, -4 mobil, lainnya Trip.type. */
fun matches(t: Trip, kind: Int, v: List<Vehicle>) = when (kind) { -1 -> true; -2 -> t.type != 0; -3 -> group(t, v) == 1; -4 -> group(t, v) == 2; else -> t.type == kind }

fun activeDays(t: List<Trip>, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()) =
    t.map { java.time.Instant.ofEpochMilli(it.date).atZone(zone).toLocalDate() }.distinct().size

fun sections(t: List<Trip>, v: List<Vehicle>): List<Pair<String, List<String>>> {
    fun km(l: List<Trip>) = "%.1f km".format(l.sumOf { it.km })
    fun speed(l: List<Trip>): String {
        val ms = l.sumOf { if (it.moving > 0) it.moving else it.sec * 1000 }
        val top = l.maxOfOrNull { it.top }?.takeIf { it > 0 }
        return "Rata-rata ${if (ms > 0) (l.sumOf { it.km } * 3_600_000 / ms).toInt() else 0} km/jam · maksimum ${top?.let { "$it km/jam" } ?: "--"}"
    }
    val out = mutableListOf<Pair<String, List<String>>>()
    val bike = t.filter { it.type == Sport.Sepeda.ordinal }
    if (bike.isNotEmpty()) out.add("Sepeda" to listOf("${bike.size} aktivitas · ${km(bike)}", speed(bike)))
    val walk = t.filter { it.type == Sport.Jalan.ordinal || it.type == Sport.Hiking.ordinal }
    if (walk.isNotEmpty()) out.add("Jalan & hiking" to listOf("${km(walk)} · ${clock(walk.sumOf { it.sec })}",
        "Tanjakan ${walk.mapNotNull { it.gain }.let { g -> if (g.isEmpty()) "--" else "${g.sum().toInt()} m" }}"))
    listOf(1 to "Motor", 2 to "Mobil").forEach { (g, name) ->
        val l = t.filter { group(it, v) == g }
        if (l.isNotEmpty()) out.add(name to listOf("${l.size} trip · ${km(l)}", speed(l)))
    }
    if (t.isNotEmpty()) out.add("Sebaran aktivitas" to t.groupBy { title(it, v) }.map { (name, l) -> "$name: ${l.size * 100 / t.size}% · ${km(l)}" })
    return out
}
