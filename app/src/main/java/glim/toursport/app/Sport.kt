package glim.toursport.app

/** Urutan = nilai Trip.type yang tersimpan; tambah hanya di akhir. */
enum class Sport(val label: String, val foot: Boolean, val gpx: String) {
    Touring("Touring", false, "motorcycling"), Lari("Lari", true, "running"), Jalan("Jalan kaki", true, "walking"),
    Hiking("Hiking", true, "hiking"), Sepeda("Sepeda", false, "cycling"), Trail("Lari trail", true, "running")
}
fun sport(type: Int) = Sport.entries.getOrElse(type) { Sport.Touring }
